package com.jiot9.keyboard

import android.content.Context

object Prefs {
    const val CASE_AUTO = 0   // Abc: capital at start of sentence
    const val CASE_LOWER = 1  // abc
    const val CASE_UPPER = 2  // ABC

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

    fun delay(c: Context): Int = sp(c).getInt("delay", 800)
    fun setDelay(c: Context, ms: Int) = sp(c).edit().putInt("delay", ms).apply()

    fun enabled(c: Context): Boolean = sp(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    fun caseMode(c: Context): Int = sp(c).getInt("case", CASE_AUTO)
    fun setCaseMode(c: Context, v: Int) = sp(c).edit().putInt("case", v).apply()
}
