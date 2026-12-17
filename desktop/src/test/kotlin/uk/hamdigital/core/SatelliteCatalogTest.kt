// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
            """.trimIndent()
            assertEquals(1, SatelliteCatalog.save(raw))
            val iss = SatelliteCatalog.load().first { it.catalogNumber == "25544" }
            assertEquals("TEST SAT", iss.name)
            assertTrue(iss.line1.contains("26351.12345678"))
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
            assertTrue("expected at least 5 known amateur satellites, got $count", count >= 5)
            assertTrue(SatelliteCatalog.lastUpdated() > 0L)
            val iss = SatelliteCatalog.load().first { it.catalogNumber == "25544" }
            assertTrue(iss.line1.startsWith("1 25544U"))
            assertTrue(iss.line2.startsWith("2 25544"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
