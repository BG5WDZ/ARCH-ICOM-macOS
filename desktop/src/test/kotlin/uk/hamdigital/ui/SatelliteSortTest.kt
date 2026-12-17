// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import uk.hamdigital.core.SatelliteInfo

class SatelliteSortTest {
    private fun sat(id: String) = SatelliteInfo("SAT $id", id, "1", "2", 0L, 0L)

    @Test
    fun remainingSortPutsInPassFirstThenUpcomingByDelay() {
        val catalog = listOf(sat("A"), sat("B"), sat("C"), sat("D"), sat("E"), sat("F"))
        val now = 1_000_000L
        val minute = 60_000L
        val passInfo = mapOf(
            "A" to SatPassWindow(now + 10 * minute, now + 15 * minute, 30.0), // upcoming in 10 min
            "B" to SatPassWindow(now - 2 * minute, now + 5 * minute, 40.0),   // in pass, 5 min left
            "C" to SatPassWindow(now - 8 * minute, now + 1 * minute, 20.0),   // in pass, 1 min left
            "D" to null,                                                       // no pass data
            "E" to SatPassWindow(now + 2 * minute, now + 8 * minute, 50.0),   // upcoming in 2 min
            "F" to SatPassWindow(now + 60 * minute, now + 66 * minute, 35.0), // upcoming in 60 min
        )
        val ordered = orderSatellitesForPicker(catalog, SatelliteSort.REMAINING, passInfo, now).map { it.catalogNumber }
        assertEquals(listOf("C", "B", "E", "A", "F", "D"), ordered)
    }

    @Test
    fun defaultSortKeepsCatalogOrder() {
        val catalog = listOf(sat("A"), sat("B"), sat("C"))
        val ordered = orderSatellitesForPicker(catalog, SatelliteSort.DEFAULT, emptyMap(), 1_000_000L).map { it.catalogNumber }
        assertEquals(listOf("A", "B", "C"), ordered)
    }

    @Test
    fun expiredPassIsRankedAfterUpcomingOnes() {
        val catalog = listOf(sat("A"), sat("B"), sat("C"))
        val now = 1_000_000L
        val passInfo = mapOf(
            "A" to SatPassWindow(now - 10_000L, now - 1_000L, 30.0), // already ended
            "B" to SatPassWindow(now + 60_000L, now + 120_000L, 25.0),
            "C" to null,
        )
        val ordered = orderSatellitesForPicker(catalog, SatelliteSort.REMAINING, passInfo, now).map { it.catalogNumber }
        assertEquals(listOf("B", "A", "C"), ordered)
    }
}
