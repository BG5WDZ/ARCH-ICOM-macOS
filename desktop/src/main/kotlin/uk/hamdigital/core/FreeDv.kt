// FreeDV digital voice: modes 700D, 700E and 1600 with codec2's FreeDV API (David Rowe and others, LGPL 2.1), and RADE V1
// (the FreeDV project's neural "radio autoencoder", rade_c BSD-2 with Opus's FARGAN vocoder, BSD-3). Both are driven the
// same way (Engine). Receive: the radio's audio (8 kHz) goes to the modem a frame at a time; the speech it decodes plays
// on the phone - its speaker, or headphones / Bluetooth if connected, never the radio's USB sound card. "Radio audio"
// plays the radio's audio itself instead (to tune, or hear SSB); the squelch keeps it quiet without a FreeDV signal.
// Transmit: while the talk button is held, the phone's microphone is coded a frame at a time and the modem audio
// streamed to the radio (Transmitter.startStream). codec2's modes repeat the text set (your call) in their text channel;
// RADE sends your callsign once, in the end-of-over frame that closes each over (as freedv-gui does).
package uk.hamdigital.core

import kotlinx.coroutines.flow.MutableStateFlow
import uk.hamdigital.audio.AudioOut
import uk.hamdigital.audio.DesktopAudio
import uk.hamdigital.audio.Transmitter
import uk.hamdigital.engine.FreeDvNative
import uk.hamdigital.engine.RadeNative
import javax.sound.sampled.TargetDataLine

object FreeDv {
    const val RATE = 8000                             // the modem's rate (every mode): the radio's audio comes in at this

    /** One mode's engine: codec2's FreeDV API or RADE - the same calls (see FreeDvNative). */
    interface Engine {
        fun open(): Long; fun close(h: Long); fun sizes(h: Long): IntArray
        fun rx(h: Long, modem: ShortArray): ShortArray; fun tx(h: Long, speech: ShortArray): ShortArray
        fun txEnd(h: Long): ShortArray                // the last audio of an over (RADE: the end-of-over frame)
        fun stats(h: Long): FloatArray; fun text(h: Long): String; fun setText(h: Long, t: String)
        fun squelch(h: Long, on: Boolean, db: Float)
    }
    private class Codec2(val code: Int) : Engine {    // 700D / 700E / 1600
        override fun open() = FreeDvNative.open(code); override fun close(h: Long) = FreeDvNative.close(h)
        override fun sizes(h: Long) = FreeDvNative.sizes(h); override fun rx(h: Long, modem: ShortArray) = FreeDvNative.rx(h, modem)
        override fun tx(h: Long, speech: ShortArray) = FreeDvNative.tx(h, speech); override fun txEnd(h: Long) = ShortArray(0)
        override fun stats(h: Long) = FreeDvNative.stats(h); override fun text(h: Long) = FreeDvNative.text(h)
        override fun setText(h: Long, t: String) = FreeDvNative.setText(h, t)
        override fun squelch(h: Long, on: Boolean, db: Float) = FreeDvNative.squelch(h, on, db)
    }
    private object Rade : Engine {                    // RADE V1 (speech at 16 kHz; quiet without a signal anyway)
        override fun open() = RadeNative.open(); override fun close(h: Long) = RadeNative.close(h)
        override fun sizes(h: Long) = RadeNative.sizes(h); override fun rx(h: Long, modem: ShortArray) = RadeNative.rx(h, modem)
        override fun tx(h: Long, speech: ShortArray) = RadeNative.tx(h, speech); override fun txEnd(h: Long) = RadeNative.txEnd(h)
        override fun stats(h: Long) = RadeNative.stats(h); override fun text(h: Long) = RadeNative.text(h)
        override fun setText(h: Long, t: String) = RadeNative.setText(h, t); override fun squelch(h: Long, on: Boolean, db: Float) {}
    }

    enum class FdMode(val label: String, val code: Int) {
        RADE("RADE", -1), M700D("700D", FreeDvNative.MODE_700D), M700E("700E", FreeDvNative.MODE_700E), M1600("1600", FreeDvNative.MODE_1600);
        val engine: Engine get() = if (this == RADE) Rade else Codec2(code) // its engine
        val speechRate get() = if (this == RADE) 16000 else 8000           // its speech's sample rate
    }
    enum class Listen(val label: String) { SPEECH("FreeDV speech"), RADIO("Radio audio"), OFF("Off") }

    val mode = MutableStateFlow(FdMode.RADE)          // the mode (RADE: what most FreeDV stations use now)
    val listen = MutableStateFlow(Listen.SPEECH)      // what the phone plays
    val squelch = MutableStateFlow(true)              // quiet without a signal
    val sync = MutableStateFlow(false)                // the modem has a FreeDV signal
    val snr = MutableStateFlow(0f)                    // its SNR estimate (dB)
    val text = MutableStateFlow("")                   // the text channel received (newest at the end)
    val talking = MutableStateFlow(false)             // transmitting
    val txError = MutableStateFlow("")                // why transmitting did not start / stopped

    @Volatile private var rx = 0L                     // the receive session
    private var rxEngine: Engine = Rade               // ... and its engine
    private val lock = Any()
    private var buf = ShortArray(RATE); private var have = 0 // audio waiting for the modem
    private val playerOwner = Any()
    private var playerOpen = false
    @Volatile var txText = ""                         // what codec2's text channel sends
    @Volatile var level = 0.3f                        // transmit level (Settings), 0..1

    /** Open (or re-open, after a mode change) the receive session. */
    fun open() = synchronized(lock) {
        if (rx != 0L) rxEngine.close(rx)
        rxEngine = mode.value.engine; rx = rxEngine.open(); have = 0
        if (rx != 0L) rxEngine.squelch(rx, squelch.value, if (mode.value == FdMode.M1600) 2f else -2f) // (FreeDV GUI's own thresholds)
        if (!playerOpen) { AudioOut.open(playerOwner); playerOpen = true }
        sync.value = false
    }

    fun setMode(m: FdMode) { mode.value = m; open() }
    fun setSquelch(on: Boolean) { squelch.value = on; synchronized(lock) { if (rx != 0L) rxEngine.squelch(rx, on, if (mode.value == FdMode.M1600) 2f else -2f) } }

    /** Close everything (the page closes). */
    fun close() = synchronized(lock) {
        stopTalk()
        if (rx != 0L) rxEngine.close(rx); rx = 0
        if (playerOpen) { AudioOut.close(playerOwner); playerOpen = false }
        sync.value = false
    }

    /** Audio in (the capture thread): 8 kHz mono from the radio. */
    fun feed(b: ShortArray, n: Int) = synchronized(lock) {
        if (rx == 0L) return
        val now = System.currentTimeMillis()
        if (Transmitter.sentDuring(now - 600, now)) { have = 0; return } // (our own signal while we talk)
        if (listen.value == Listen.RADIO) AudioOut.writePcm(b, n, RATE) // the radio's own audio
        if (have + n > buf.size) buf = buf.copyOf(have + n + RATE)
        System.arraycopy(b, 0, buf, have, n); have += n
        while (true) {                                // as many modem frames as there is audio for
            val nin = rxEngine.sizes(rx)[0]
            if (have < nin) break
            val speech = rxEngine.rx(rx, buf.copyOf(nin))
            System.arraycopy(buf, nin, buf, 0, have - nin); have -= nin
            if (listen.value == Listen.SPEECH && speech.isNotEmpty()) AudioOut.writePcm(speech, speech.size, mode.value.speechRate)
        }
        val st = rxEngine.stats(rx); sync.value = st[0] > 0.5f; snr.value = st[1]
        val t = rxEngine.text(rx); if (t.isNotEmpty()) text.value = (text.value + t.filter { it >= ' ' || it == '\r' }.replace('\r', '\n')).takeLast(600)
    }

    // ---- Talking ----
    @Volatile private var talkThread: Thread? = null
    @Volatile private var capture: TargetDataLine? = null

    /** Start transmitting the phone's microphone (the talk button pressed). False (txError) if it cannot. */
    fun startTalk(myCall: String): Boolean {
        if (talking.value) return true
        val m = mode.value; val eng = m.engine
        val tx = eng.open()
        if (tx == 0L) { txError.value = "FreeDV ${m.label} 编解码器无法打开"; return false }
        eng.setText(tx, if (m == FdMode.RADE) myCall.trim().uppercase() else txText.ifBlank { myCall }) // (RADE: the callsign alone)
        val sz = eng.sizes(tx); val nSpeech = sz[1]; val rate = m.speechRate
        val opened = try { DesktopAudio.openInput(rate, DesktopAudio.selectedInputMixer()) } catch (e: Exception) {
            eng.close(tx); txError.value = "麦克风无法打开：${e.message ?: "未知错误"}"; return false
        }
        val rec = opened.line; val actualRate = opened.rate
        capture = rec
        if (!Transmitter.startStream(myCall, RATE, Mode.FREEDV.name)) { runCatching { rec.close() }; capture = null; eng.close(tx); txError.value = Transmitter.lastError.value; return false }
        txError.value = ""; talking.value = true
        val g = level.coerceIn(0f, 1f) * 2f           // (the modem's audio peaks near half full scale: level 50 % = full)
        fun send(mod: ShortArray) { for (i in mod.indices) mod[i] = (mod[i] * g).toInt().coerceIn(-32768, 32767).toShort(); Transmitter.streamWrite(mod) }
        talkThread = Thread({
            try {
                while (talking.value && Transmitter.streaming) {
                    val wanted = if (actualRate == rate) nSpeech else (nSpeech.toLong() * actualRate / rate).toInt() + 8
                    val inBuf = ShortArray(wanted)
                    val got = DesktopAudio.readShorts(rec, inBuf, wanted)
                    if (got <= 0) { if (!talking.value) break else continue }
                    val converted = DesktopAudio.resampleLinear(inBuf, got, actualRate, rate)
                    if (converted.size < nSpeech) continue
                    val speech = if (converted.size == nSpeech) converted else converted.copyOf(nSpeech)
                    send(eng.tx(tx, speech))
                }
                if (Transmitter.streaming) { send(eng.txEnd(tx)); Transmitter.drainStream() } // the over's last audio (RADE: the callsign), sent before PTT goes off
            } catch (e: Exception) { txError.value = "发射已停止：${e.message ?: "未知错误"}" }
            finally {
                runCatching { rec.stop() }; runCatching { rec.close() }; capture = null; eng.close(tx)
                Transmitter.stopStream(); talking.value = false
                if (txError.value.isEmpty() && Transmitter.lastError.value.isNotEmpty()) txError.value = Transmitter.lastError.value
            }
        }, "freedv-tx").apply { priority = Thread.MAX_PRIORITY; start() }
        return true
    }

    /** Stop transmitting (the talk button released). */
    fun stopTalk() { talking.value = false; capture?.let { runCatching { it.stop() }; runCatching { it.close() } } }
}
