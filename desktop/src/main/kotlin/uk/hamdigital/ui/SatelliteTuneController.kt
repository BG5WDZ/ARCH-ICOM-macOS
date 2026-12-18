// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import kotlin.math.abs

internal enum class SatelliteTuneAction {
    NONE,
    SETUP,
    INCREMENTAL,
}

/**
 * Decides when satellite tracking needs a full receiver/VFO/mode setup and when a lightweight
 * frequency-only update is enough. Full setup disrupts the received audio and spectrum, so it
 * must only run on start, recovery, or when the user has changed VFO/receiver target.
 */
internal class SatelliteTuneController(
    private val minimumStepHz: Long = 10L,
    private val requiresSetup: (fullDuplex: Boolean, transmit: Boolean) -> Boolean,
) {
    private var lastAppliedHz = 0L
    private var setupPending = true
    private var wasConnected = false

    @Synchronized fun reset() {
        lastAppliedHz = 0L
        setupPending = true
        wasConnected = false
    }

    @Synchronized fun noteDisconnected() {
        wasConnected = false
        setupPending = true
    }

    @Synchronized fun nextAction(connected: Boolean, fullDuplex: Boolean, transmit: Boolean, targetHz: Long): SatelliteTuneAction {
        if (!connected || targetHz <= 0L) {
            if (!connected) noteDisconnected()
            return SatelliteTuneAction.NONE
        }
        val reconnected = !wasConnected
        wasConnected = true
        if (setupPending || reconnected || requiresSetup(fullDuplex, transmit)) {
            setupPending = true
            return SatelliteTuneAction.SETUP
        }
        if (lastAppliedHz <= 0L || abs(targetHz - lastAppliedHz) >= minimumStepHz) {
            return SatelliteTuneAction.INCREMENTAL
        }
        return SatelliteTuneAction.NONE
    }

    @Synchronized fun markApplied(action: SatelliteTuneAction, hz: Long) {
        if (action == SatelliteTuneAction.NONE) return
        lastAppliedHz = hz
        if (action == SatelliteTuneAction.SETUP) setupPending = false
    }
}
