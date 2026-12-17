// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.engine

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exercises both bundled arm64 JNI libraries without touching audio devices or a radio. */
class NativeDecodersSmokeTest {
    @Test
    fun loadsDecodersAndRunsCoreOperations() {
        // FT8 encode -> slot decode round trip
        val ft8 = Ft8Native.encode("CQ BG5WDZ FN20", 0, 1500f, 0.3f)
        assertNotNull(ft8)
        assertTrue(ft8!!.isNotEmpty())
        val slot = ShortArray(180_000)
        System.arraycopy(ft8, 0, slot, 6000, minOf(ft8.size, slot.size - 6000))
        val decoded = Ft8Native.decode(slot, slot.size, 0)
        assertTrue(decoded.any { it.contains("CQ BG5WDZ FN20") })

        // WSPR transmit synthesis
        val wspr = WsprNative.encode("BG5WDZ FN20 37", 1500f, 0.3f)
        assertNotNull(wspr)
        assertTrue(wspr!!.size > 1_000_000)

        // JS8 packing and synthesis
        val frames = Js8Native.build(1, "BG5WDZ", "FN20", "", 0, "", "")
        assertTrue(frames.isNotEmpty())
        val parts = frames.first().split('\t')
        val js8 = Js8Native.audio(parts[0], parts[1].toInt(), 1500.0, 0.3)
        assertNotNull(js8)
        assertTrue(js8!!.isNotEmpty())

        // JTTY packing and synthesis
        val packed = JttyNative.pack("CQ BG5WDZ CQ", JttyNative.RTTY)
        assertTrue((packed.substringBefore('\t').toIntOrNull() ?: -1) >= 1)
        val jtty = JttyNative.encode("CQ BG5WDZ CQ", JttyNative.RTTY, 1500f, 0.3f)
        assertTrue(jtty != null && jtty.isNotEmpty())

        // CW state machine
        CwNative.reset()
        CwNative.process(ShortArray(1600), 1600)
        assertTrue(CwNative.state().size >= 24)
        assertNotNull(CwNative.text())

        // fldigi keyboard modem state and RTTY synthesis
        val rtty = KbNative.encode(KbNative.RTTY, "CQ BG5WDZ", 1500.0, 170.0, 45.45, 0.3)
        assertTrue(rtty.isNotEmpty())
        assertTrue(KbNative.state(KbNative.RTTY).size == 5)

        // Dire Wolf APRS/AX.25 synthesis
        val aprs = AprsNative.encode("BG5WDZ>APZHDM:>hello", 1200, 12000, 0.3)
        assertTrue(aprs != null && aprs.isNotEmpty())

        // codec2 FreeDV and FreeDATA
        val dv = FreeDvNative.open(FreeDvNative.MODE_1600)
        assertTrue(dv != 0L)
        assertTrue(FreeDvNative.sizes(dv).isNotEmpty())
        FreeDvNative.close(dv)
        val fd = FreeDataNative.encode(FreeDataNative.DATAC13, ByteArray(14))
        assertTrue(fd != null && fd.isNotEmpty())
        assertTrue(FreeDataNative.stats().size == 2)

        // RADE V1 + Opus neural vocoder library
        val rade = RadeNative.open()
        assertTrue(rade != 0L)
        assertTrue(RadeNative.sizes(rade).isNotEmpty())
        RadeNative.close(rade)

        // fldigi WEFAX receiver
        WefaxNative.process(ShortArray(11025), 11025)
        assertTrue(WefaxNative.state().size == 6)
    }
}
