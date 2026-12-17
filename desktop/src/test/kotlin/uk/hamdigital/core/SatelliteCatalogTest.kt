// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.file.Files

class SatelliteCatalogTest {
    @Test
    fun savesTleAndUpdatesKnownSatellites() {
        val dir = Files.createTempDirectory("archicom-satellite-test").toFile()
        try {
            AppEnv.init(dir)
            val raw = """
                TEST SAT
                1 25544U 98067A   26351.12345678  .00005736  00000+0  10958-3 0  9994
                2 25544  51.6312 189.4115 0007380  86.5380 273.6453 15.49681516597778
                UOSAT 2 (UO-11)
                1 14781U 84021B   26350.49364337  .00000723  00000+0  78406-4 0  9991
                2 14781  97.8329 314.3537 0006332 309.6794  50.3866 14.91220904284294
            """.trimIndent()
            assertEquals(2, SatelliteCatalog.save(raw))
            val catalog = SatelliteCatalog.load()
            assertEquals("25544", catalog.first().catalogNumber)
            val iss = catalog.first { it.catalogNumber == "25544" }
            assertEquals("TEST SAT", iss.name)
            assertTrue(iss.line1.contains("26351.12345678"))
            assertTrue(iss.hasFrequencies)
            val extra = catalog.first { it.catalogNumber == "14781" }
            assertEquals("UOSAT 2 (UO-11)", extra.name)
            assertFalse(extra.hasFrequencies)
            assertEquals(0L, extra.downlinkHz)
            assertEquals(0L, extra.uplinkHz)
        } finally {
            dir.deleteRecursively()
        }
    }

    /** Opt-in live check: ARCH_ICOM_NETWORK_TEST=1 ./gradlew :desktop:test --tests ...SatelliteCatalogTest */
    @Test
    fun liveRefreshFetchesCelesTrakTle() = runBlocking {
        assumeTrue(System.getenv("ARCH_ICOM_NETWORK_TEST") == "1")
        val dir = Files.createTempDirectory("archicom-celestrak-test").toFile()
        try {
            AppEnv.init(dir)
            val count = SatelliteCatalog.refresh()
            assertTrue("expected a full amateur satellite list, got $count", count >= 20)
            assertTrue(SatelliteCatalog.lastUpdated() > 0L)
            assertTrue("refreshed list should contain all fetched satellites", SatelliteCatalog.load().size >= count)
            val iss = SatelliteCatalog.load().first { it.catalogNumber == "25544" }
            assertTrue(iss.line1.startsWith("1 25544U"))
            assertTrue(iss.line2.startsWith("2 25544"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
