// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.hamdigital.rig.RigState
import uk.hamdigital.rig.satelliteNeedsFullTuning

class SatelliteTuneCadenceTest {
    @Test
    fun steadyTrackingAfterSetupUsesIncrementalOnlyAtStepBoundary() {
        val controller = SatelliteTuneController(minimumStepHz = 10L) { _, _ -> false }

        assertEquals(SatelliteTuneAction.SETUP, controller.nextAction(true, false, false, 435_407_250L))
        controller.markApplied(SatelliteTuneAction.SETUP, 435_407_250L)

        assertEquals(SatelliteTuneAction.NONE, controller.nextAction(true, false, false, 435_407_258L))
        assertEquals(SatelliteTuneAction.INCREMENTAL, controller.nextAction(true, false, false, 435_407_260L))
        controller.markApplied(SatelliteTuneAction.INCREMENTAL, 435_407_260L)
        assertEquals(SatelliteTuneAction.NONE, controller.nextAction(true, false, false, 435_407_263L))
    }

    @Test
    fun changedReceiverSelectionForcesSetupAgain() {
        var receiverMismatch = false
        val controller = SatelliteTuneController(minimumStepHz = 10L) { _, _ -> receiverMismatch }
        controller.markApplied(SatelliteTuneAction.SETUP, 145_850_000L)

        receiverMismatch = true
        assertEquals(SatelliteTuneAction.SETUP, controller.nextAction(true, true, true, 145_850_003L))
        controller.markApplied(SatelliteTuneAction.SETUP, 145_850_003L)
        receiverMismatch = false
        assertEquals(SatelliteTuneAction.NONE, controller.nextAction(true, true, true, 145_850_006L))
    }

    @Test
    fun disconnectAndResetRequireFreshSetup() {
        val controller = SatelliteTuneController(minimumStepHz = 10L) { _, _ -> false }
        controller.markApplied(SatelliteTuneAction.SETUP, 435_400_000L)
        controller.noteDisconnected()

        assertEquals(SatelliteTuneAction.SETUP, controller.nextAction(true, false, false, 435_400_001L))
        controller.markApplied(SatelliteTuneAction.SETUP, 435_400_001L)
        controller.reset()
        assertEquals(SatelliteTuneAction.SETUP, controller.nextAction(true, false, false, 435_400_001L))
    }

    @Test
    fun incrementalUpdateIsUnsafeWhenVfoOrReceiverMustChange() {
        val steadySimplex = RigState(selectedVfo = 0, mainSub = 0, vfoSwitching = false)
        assertFalse(satelliteNeedsFullTuning(steadySimplex, fullDuplex = false, transmit = false))
        assertFalse(satelliteNeedsFullTuning(steadySimplex, fullDuplex = true, transmit = false))

        assertTrue(satelliteNeedsFullTuning(RigState(selectedVfo = 1, mainSub = 0), fullDuplex = false, transmit = false))
        assertTrue(satelliteNeedsFullTuning(RigState(selectedVfo = 0, mainSub = 0), fullDuplex = true, transmit = true))
        assertTrue(satelliteNeedsFullTuning(RigState(selectedVfo = 0, mainSub = 0, vfoSwitching = true), fullDuplex = false, transmit = false))
    }
}
