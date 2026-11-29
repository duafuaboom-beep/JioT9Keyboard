package com.jiot9.keyboard

import android.content.Context
import android.view.KeyEvent

object Prefs {
    const val CASE_AUTO = 0   // Abc: capital at start of sentence
    const val CASE_LOWER = 1  // abc
    const val CASE_UPPER = 2  // ABC

    const val ACT_NONE = 0
    const val ACT_DEL = 1
    const val ACT_ENTER = 2
    const val ACT_CASE = 3
    const val ACT_SYMBOL = 4

    const val DEFAULT_SYMBOLS = ".,?!@-_':;/()&#"

    val DEFAULTS = mapOf(
        1 to "ABC", 2 to "DEF", 3 to "GHI", 4 to "JKL", 5 to "MNO",
        6 to "PQRS", 7 to "TUV", 8 to "WXYZ", 9 to "123", 0 to " "
    )

    private fun sp(c: Context) = c.getSharedPreferences("jio_t9", Context.MODE_PRIVATE)

    fun mapping(c: Context, digit: Int): String =
        sp(c).getString("map_$digit", DEFAULTS[digit]) ?: ""

    fun setMapping(c: Context, digit: Int, value: String) =
        sp(c).edit().putString("map_$digit", value).apply()

    fun resetMappings(c: Context) {
        val e = sp(c).edit()
        for (d in 0..9) e.remove("map_$d")
        e.apply()
    }

    fun symbols(c: Context): String = sp(c).getString("symbols", DEFAULT_SYMBOLS) ?: ""
    fun setSymbols(c: Context, v: String) = sp(c).edit().putString("symbols", v).apply()
    fun resetSymbols(c: Context) = sp(c).edit().remove("symbols").apply()

    fun delay(c: Context): Int = sp(c).getInt("delay", 800)
    fun setDelay(c: Context, ms: Int) = sp(c).edit().putInt("delay", ms).apply()

    fun enabled(c: Context): Boolean = sp(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    fun caseMode(c: Context): Int = sp(c).getInt("case", CASE_AUTO)
    fun setCaseMode(c: Context, v: Int) = sp(c).edit().putInt("case", v).apply()

    // ---- remote action keys (Backspace / Enter / Case / Symbols) ----

    private fun defaultKey(act: Int): Int = when (act) {
        ACT_DEL -> KeyEvent.KEYCODE_PROG_RED
        ACT_ENTER -> KeyEvent.KEYCODE_PROG_GREEN
        ACT_SYMBOL -> KeyEvent.KEYCODE_PROG_YELLOW
        else -> KeyEvent.KEYCODE_PROG_BLUE
    }

    fun actionKey(c: Context, act: Int): Int = sp(c).getInt("act_$act", defaultKey(act))

    fun setActionKey(c: Context, act: Int, keyCode: Int) =
        sp(c).edit().putInt("act_$act", keyCode).apply()

    fun actionFor(c: Context, keyCode: Int): Int {
        for (a in listOf(ACT_DEL, ACT_ENTER, ACT_CASE, ACT_SYMBOL)) {
            if (actionKey(c, a) == keyCode) return a
        }
        return ACT_NONE
    }

    fun resetActionKeys(c: Context) {
        val e = sp(c).edit()
        for (a in 1..4) e.remove("act_$a")
        e.apply()
    }
}
