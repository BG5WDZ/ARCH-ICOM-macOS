// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import uk.hamdigital.core.SatelliteCatalog

class SatelliteTrackerTest {
    private val iss = SatelliteCatalog.defaults.first { it.catalogNumber == "25544" }

    @Before
    fun reset() = SatelliteTracker.stop()

    @After
    fun cleanup() = SatelliteTracker.stop()

    @Test
    fun leavingViewerForControlKeepsSelectedSatelliteAndTracking() {
        SatelliteTracker.setViewerActive(true)
        SatelliteTracker.configure(iss, 31.23, 121.47, fullDuplex = false, supportsUv = true)
        SatelliteTracker.setTracking(true)
        assertTrue(SatelliteTracker.tracking.value)
        assertEquals("25544", SatelliteTracker.selectedId.value)

        SatelliteTracker.setViewerActive(false)
        assertTrue(SatelliteTracker.tracking.value)
        assertEquals("25544", SatelliteTracker.selectedId.value)

        SatelliteTracker.setViewerActive(true)
        assertTrue(SatelliteTracker.tracking.value)
        assertEquals("25544", SatelliteTracker.selectedId.value)
    }

    @Test
    fun explicitlyStoppingTrackingStaysStoppedAfterReentry() {
        SatelliteTracker.setViewerActive(true)
        SatelliteTracker.configure(iss, 31.23, 121.47, fullDuplex = false, supportsUv = true)
        SatelliteTracker.setTracking(true)
        SatelliteTracker.setTracking(false)
        SatelliteTracker.setViewerActive(false)
        SatelliteTracker.setViewerActive(true)

        assertFalse(SatelliteTracker.tracking.value)
        assertEquals("25544", SatelliteTracker.selectedId.value)
    }
}
