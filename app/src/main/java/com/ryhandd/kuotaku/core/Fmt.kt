package com.ryhandd.kuotaku.core

import java.util.Calendar
import java.util.Locale

object Fmt {
    const val DAY = 24L * 3600 * 1000
    private val MONTHS = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

    /** 11h 04:12:03 */
    fun countdown(ms: Long): String {
        if (ms <= 0) return "Habis"
        val s = ms / 1000
        val d = s / 86400
        val h = (s % 86400) / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        val hms = String.format(Locale.US, "%02d:%02d:%02d", h, m, sec)
        return if (d > 0) "${d}h $hms" else hms
    }

    /** 28 Des 2026, 23:59 */
    fun dateTime(t: Long): String {
        if (t <= 0) return "–"
        val c = Calendar.getInstance().apply { timeInMillis = t }
        return String.format(
            Locale.US, "%d %s %d, %02d:%02d",
            c.get(Calendar.DAY_OF_MONTH), MONTHS[c.get(Calendar.MONTH)], c.get(Calendar.YEAR),
            c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)
        )
    }

    /** "02:14" untuk hari ini, "16 Des 02:14" untuk hari lain. */
    fun short(t: Long): String {
        if (t <= 0) return "belum pernah"
        val c = Calendar.getInstance().apply { timeInMillis = t }
        val now = Calendar.getInstance()
        val hm = String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
        val sameDay = c.get(Calendar.YEAR) == now.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) hm else "${c.get(Calendar.DAY_OF_MONTH)} ${MONTHS[c.get(Calendar.MONTH)]} $hm"
    }
}
