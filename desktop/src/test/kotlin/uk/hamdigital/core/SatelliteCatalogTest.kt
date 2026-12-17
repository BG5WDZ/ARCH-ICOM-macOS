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
    fun ao123HasAuthoritativeFmTransponderFrequencies() {
        val ao123 = SatelliteCatalog.defaults.first { it.catalogNumber == "61781" }
        assertEquals("ASRTU-1 (AO-123)", ao123.name)
        assertEquals(435_400_000L, ao123.downlinkHz)
        assertEquals(145_850_000L, ao123.uplinkHz)
        assertEquals(670, ao123.uplinkToneTenths)
        assertFalse(ao123.linearTransponder)
        assertTrue(ao123.hasFrequencies)
    }

    @Test
    fun bundledFrequencyIndexProvidesAo73WithoutNetwork() {
        val dir = Files.createTempDirectory("archicom-bundled-freq-test").toFile()
        try {
            AppEnv.init(dir)
            val raw = """
                FUNCUBE-1 (AO-73)
                1 39444U 13066AE  26350.00000000  .00000000  00000+0  00000+0 0  9990
                2 39444  97.8509 214.0532 0010000  57.7339 302.3333 15.11771468000000
            """.trimIndent()
            SatelliteCatalog.save(raw)
            val ao73 = SatelliteCatalog.load().first { it.catalogNumber == "39444" }
            assertTrue(ao73.hasFrequencies)
            assertEquals(145_950_000L, ao73.downlinkHz)
            assertEquals(435_130_000L, ao73.uplinkHz)
            assertTrue(ao73.linearTransponder)
            assertEquals("USB", ao73.transponderMode)
        } finally {
            dir.deleteRecursively()
        }
    }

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
            val catalog = SatelliteCatalog.load()
            assertTrue("refreshed list should contain all fetched satellites", catalog.size >= count)
            assertTrue("bundled frequency index should expose at least 30 usable satellites", catalog.count { it.hasFrequencies } >= 30)
            val iss = SatelliteCatalog.load().first { it.catalogNumber == "25544" }
            assertTrue(iss.line1.startsWith("1 25544U"))
            assertTrue(iss.line2.startsWith("2 25544"))
        } finally {
            dir.deleteRecursively()
        }
    }

    /** Opt-in live check for online SatNOGS frequency lookup on a satellite not bundled with frequencies. */
    @Test
    fun liveLookupFetchesSatNogsFrequencyForAo73() = runBlocking {
        assumeTrue(System.getenv("ARCH_ICOM_NETWORK_TEST") == "1")
        val dir = Files.createTempDirectory("archicom-satnogs-test").toFile()
        try {
            AppEnv.init(dir)
            val raw = """
                FUNCUBE-1 (AO-73)
                1 39444U 13066AE  26350.00000000  .00000000  00000+0  00000+0 0  9990
                2 39444  97.8509 214.0532 0010000  57.7339 302.3333 15.11771468000000
            """.trimIndent()
            assertEquals(1, SatelliteCatalog.save(raw))
            assertTrue(SatelliteCatalog.lookupFrequency("39444", force = true))
            val ao73 = SatelliteCatalog.load().first { it.catalogNumber == "39444" }
            assertTrue(ao73.hasFrequencies)
            assertEquals(145_950_000L, ao73.downlinkHz)
            assertEquals(435_130_000L, ao73.uplinkHz)
            assertTrue(ao73.linearTransponder)
        } finally {
            dir.deleteRecursively()
        }
    }
}
