// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.hamdigital.core.SstvTx
import uk.hamdigital.map.WorldData

/** Verifies the bundled world map and the AWT compatibility layer used by the SSTV encoder. */
class DesktopSstvResourcesTest {
    @Test
    fun worldMapAssetLoads() {
        val world = WorldData.load()
        assertTrue(world.land.isNotEmpty())
        assertTrue(world.borders.isNotEmpty())
    }

    @Test
    fun sstvEncoderComposesAndSynthesizesOnMacos() {
        val modes = SstvTx.modes
        assertTrue(modes.size >= 15)
        val robot36 = modes.first { it.name == "Robot 36" }
        assertEquals(320, robot36.w)
        assertEquals(240, robot36.h)

        val source = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(640 * 480) { i ->
            val x = i % 640
            val y = i / 640
            0xFF000000.toInt() or ((x * 255 / 639) shl 16) or ((y * 255 / 479) shl 8) or (((x xor y) and 0xFF))
        }
        source.setPixels(pixels, 0, 640, 0, 0, 640, 480)

        val composed = SstvTx.compose(source, robot36, "BG5WDZ", "MACOS")
        assertEquals(320, composed.width)
        assertEquals(240, composed.height)
        val audio = SstvTx.encode(composed, robot36, 0.25f)
        assertTrue(audio.size > 400_000)
        assertTrue(audio.any { it.toInt() != 0 })
    }
}
