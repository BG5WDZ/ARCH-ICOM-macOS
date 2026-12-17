package uk.hamdigital.core

/** The last dial used on a mode page. Kept outside DataStore so AutoTune can read it synchronously. */
object ModeMemory {
    private const val PREFS = "arch705_mode_memory"

    fun savedDialHz(mode: Mode): Long =
        PrefsStore.get(PREFS).getLong("dial_${mode.name}", 0L).takeIf { it > 0L } ?: 0L

    fun rememberDial(mode: Mode, hz: Long) {
        if (hz <= 0L) return
        PrefsStore.get(PREFS).edit().putLong("dial_${mode.name}", hz).apply()
    }
}
