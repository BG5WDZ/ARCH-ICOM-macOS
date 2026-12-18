// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.hamdigital.audio.VoiceTx
import uk.hamdigital.core.SatelliteInfo
import uk.hamdigital.rig.Ic705
import uk.hamdigital.rig.RigState
import uk.hamdigital.rig.SatellitePttGuard
import uk.hamdigital.rig.satelliteNeedsFullTuning
import uk.me.g4dpz.satellite.GroundStationPosition
import uk.me.g4dpz.satellite.PassPredictor
import uk.me.g4dpz.satellite.TLE
import java.util.Date

internal data class SatLive(
    val az: Double,
    val el: Double,
    val range: Double,
    val rate: Double,
    val down: Long,
    val up: Long,
    val lat: Double,
    val lon: Double,
)

/**
 * Persistent satellite tracker. Doppler tracking keeps running when the user switches from Satellite
 * to Control (so the control console spectrum follows the satellite downlink), and returning to the
 * satellite page resumes the same selection/tracking state instead of cancelling it.
 */
internal object SatelliteTracker {
    val tracking = MutableStateFlow(false)
    val selectedId = MutableStateFlow("")
    val live = MutableStateFlow<SatLive?>(null)

    @Volatile private var selected: SatelliteInfo? = null
    @Volatile private var lat: Double? = null
    @Volatile private var lon: Double? = null
    @Volatile private var fullDuplex: Boolean = false
    @Volatile private var supportsUv: Boolean = false
    @Volatile private var viewerActive: Boolean = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var guardInstalled = false
    private val tuneController = SatelliteTuneController(minimumStepHz = 10L) { fullDuplex, transmit ->
        satelliteNeedsFullTuning(Ic705.state.value, fullDuplex, transmit)
    }

    @Synchronized fun setViewerActive(active: Boolean) {
        viewerActive = active
        if (!active && !tracking.value) {
            live.value = null
            stopJob()
        } else {
            updateLoop()
        }
    }

    @Synchronized fun configure(satellite: SatelliteInfo?, lat: Double?, lon: Double?, fullDuplex: Boolean, supportsUv: Boolean) {
        val changed = selected != satellite ||
            this.lat != lat || this.lon != lon || this.fullDuplex != fullDuplex || this.supportsUv != supportsUv
        selected = satellite
        this.lat = lat
        this.lon = lon
        this.fullDuplex = fullDuplex
        this.supportsUv = supportsUv
        if (satellite != null && selectedId.value != satellite.catalogNumber) selectedId.value = satellite.catalogNumber
        if (changed) {
            live.value = null
            tuneController.reset()
        }
        if (satellite == null || lat == null || lon == null || !supportsUv || !satellite.hasFrequencies) {
            if (tracking.value) setTracking(false)
            else { live.value = null; stopJob() }
            return
        }
        if (tracking.value) {
            installGuard()
            if (changed || job?.isActive != true) restartJob()
        } else if (changed || job?.isActive != true) {
            updateLoop()
        }
    }

    @Synchronized fun setTracking(on: Boolean) {
        if (on) {
            val sat = selected
            if (sat == null || !sat.hasFrequencies || lat == null || lon == null || !supportsUv) return
            tracking.value = true
            tuneController.reset()
            installGuard()
            if (Ic705.model.value.hasSatelliteMode) Ic705.setSatelliteMode(true)
            restartJob()
        } else {
            tracking.value = false
            tuneController.reset()
            clearGuard()
            if (Ic705.model.value.hasSatelliteMode) Ic705.setSatelliteMode(false)
            if (viewerActive) updateLoop() else {
                live.value = null
                stopJob()
            }
        }
    }

    @Synchronized fun stop() {
        tracking.value = false
        viewerActive = false
        clearGuard()
        if (Ic705.model.value.hasSatelliteMode) Ic705.setSatelliteMode(false)
        selected = null
        lat = null
        lon = null
        fullDuplex = false
        supportsUv = false
        tuneController.reset()
        live.value = null
        stopJob()
    }

    private fun updateLoop() {
        if ((viewerActive || tracking.value) && selected != null && lat != null && lon != null) {
            if (job?.isActive != true) restartJob()
        } else stopJob()
    }

    private fun stopJob() {
        job?.cancel()
        job = null
    }

    private fun restartJob() {
        stopJob()
        if (!(viewerActive || tracking.value)) return
        job = scope.launch { trackLoop() }
    }

    private suspend fun CoroutineScope.trackLoop() {
        while (isActive && (viewerActive || tracking.value)) {
            val sat = selected ?: break
            val latitude = lat ?: break
            val longitude = lon ?: break
            if (!sat.hasFrequencies) break
            val now = Date()
            val computed = withContext(Dispatchers.IO) {
                runCatching {
                    val predictor = PassPredictor(TLE(arrayOf(sat.name, sat.line1, sat.line2)), GroundStationPosition(latitude, longitude, 0.0))
                    val p = predictor.getPositions(now, 1, 0, 1).first()
                    val down = if (sat.downlinkHz > 0L) predictor.getDownlinkFreq(sat.downlinkHz, now) else 0L
                    val up = if (sat.uplinkHz > 0L) predictor.getUplinkFreq(sat.uplinkHz, now) else 0L
                    SatLive(
                        Math.toDegrees(p.azimuth), Math.toDegrees(p.elevation), p.range, p.rangeRate,
                        down, up, Math.toDegrees(p.latitude), Math.toDegrees(p.longitude),
                    )
                }.getOrNull()
            }
            if (!isActive) break
            live.value = computed
            val activeSat = selected
            val connected = Ic705.state.value.link == RigState.Link.CONNECTED
            if (tracking.value && supportsUv && activeSat?.catalogNumber == sat.catalogNumber && computed != null &&
                computed.down > 0L && computed.up > 0L
            ) {
                if (!connected) {
                    tuneController.noteDisconnected()
                } else {
                    val mode = if (sat.linearTransponder) 0x01 else 0x05
                    val transmitting = VoiceTx.active.value
                    if (transmitting || !busyTransmitting()) {
                        val targetHz = if (transmitting) computed.up else computed.down
                        when (tuneController.nextAction(true, fullDuplex, transmitting, targetHz)) {
                            SatelliteTuneAction.SETUP -> {
                                val applied = withContext(Dispatchers.IO) {
                                    Ic705.setFrequencyForSatelliteAndAwait(fullDuplex, transmitting, targetHz, mode)
                                }
                                if (applied) tuneController.markApplied(SatelliteTuneAction.SETUP, targetHz)
                            }
                            SatelliteTuneAction.INCREMENTAL -> {
                                if (Ic705.setFrequency(targetHz)) {
                                    tuneController.markApplied(SatelliteTuneAction.INCREMENTAL, targetHz)
                                }
                            }
                            SatelliteTuneAction.NONE -> Unit
                        }
                    }
                }
            }
            delay(if (VoiceTx.active.value) 250 else 1000)
        }
    }

    private fun installGuard() {
        if (guardInstalled) return
        SatellitePttGuard.install(::prepareForTx, ::restoreReceive)
        guardInstalled = true
    }

    private fun clearGuard() {
        if (guardInstalled) {
            SatellitePttGuard.clear()
            guardInstalled = false
        }
    }

    private fun prepareForTx(): Boolean {
        val sat = selected ?: return false
        if (!tracking.value || !supportsUv || !sat.hasFrequencies) return false
        val l = live.value ?: return false
        if (l.up <= 0L) return false
        val mode = if (sat.linearTransponder) 0x01 else 0x05
        repeat(2) {
            if (Ic705.setFrequencyForSatelliteAndAwait(fullDuplex, transmit = true, hz = l.up, mode = mode)) {
                if (sat.uplinkToneTenths > 0) {
                    Ic705.setToneFrequency(sat.uplinkToneTenths)
                    Ic705.setToneMode(1)
                }
                return true
            }
            try { Thread.sleep(100L) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); return false }
        }
        return false
    }

    private fun restoreReceive() {
        val sat = selected ?: return
        if (!tracking.value || !sat.hasFrequencies) return
        val l = live.value ?: return
        if (l.down <= 0L) return
        val mode = if (sat.linearTransponder) 0x01 else 0x05
        Ic705.setFrequencyForSatelliteAndAwait(fullDuplex, transmit = false, hz = l.down, mode = mode)
        if (sat.uplinkToneTenths > 0) Ic705.setToneMode(0)
    }
}
