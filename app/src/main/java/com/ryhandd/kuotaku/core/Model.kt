package com.ryhandd.kuotaku.core

import org.json.JSONArray
import org.json.JSONObject

/** Jenis kuota, dipakai untuk mengurutkan dan memfilter baris di widget. */
enum class Kind(val label: String) {
    MAIN("Kuota utama"),
    DAILY("Kuota harian"),
    APP("Kuota aplikasi"),
    VOICE("Telepon & SMS"),
    OTHER("Lainnya");

    companion object {
        fun of(name: String?): Kind = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

/**
 * Satu baris kuota.
 * [remaining] dan [total] dalam byte; -1 kalau tidak diketahui.
 */
data class QuotaItem(
    val label: String,
    val kind: Kind,
    val remaining: Long = -1,
    val total: Long = -1,
    val unlimited: Boolean = false,
    /** Teks nilai asli bila bukan ukuran data (mis. "Sepuasnya", "120 menit"). */
    val valueText: String? = null,
    /** true kalau sisa dihitung dari pemakaian, bukan dari operator. */
    val estimated: Boolean = false,
) {
    val hasRemaining get() = remaining >= 0
    val fraction: Float
        get() = if (remaining >= 0 && total > 0) (remaining.toFloat() / total).coerceIn(0f, 1f) else -1f

    fun displayValue(): String = when {
        unlimited -> valueText ?: "Unlimited"
        remaining >= 0 -> (if (estimated) "≈ " else "") + Bytes.format(remaining)
        valueText != null -> valueText
        total > 0 -> "? / " + Bytes.format(total)
        else -> "–"
    }

    fun toJson(): JSONObject = JSONObject()
        .put("l", label).put("k", kind.name).put("r", remaining).put("t", total)
        .put("u", unlimited).put("v", valueText ?: JSONObject.NULL).put("e", estimated)

    companion object {
        fun fromJson(o: JSONObject) = QuotaItem(
            label = o.optString("l"),
            kind = Kind.of(o.optString("k")),
            remaining = o.optLong("r", -1),
            total = o.optLong("t", -1),
            unlimited = o.optBoolean("u"),
            valueText = if (o.isNull("v")) null else o.optString("v"),
            estimated = o.optBoolean("e"),
        )
    }
}

/** Hasil parsing satu atau beberapa teks (halaman USSD dan/atau SMS). */
data class ParseResult(
    val packageName: String? = null,
    val packageTotal: Long = -1,
    /** Epoch millis waktu habis (zona waktu perangkat), -1 kalau tidak ada. */
    val expiry: Long = -1,
    val items: List<QuotaItem> = emptyList(),
) {
    val isEmpty get() = packageName == null && expiry < 0 && items.isEmpty()
}

object Bytes {
    const val KB = 1024L
    const val MB = 1024L * 1024
    const val GB = 1024L * 1024 * 1024

    fun format(b: Long): String {
        if (b < 0) return "–"
        return when {
            b >= GB -> trim(b.toDouble() / GB) + " GB"
            b >= MB -> trim(b.toDouble() / MB, if (b >= 100 * MB) 0 else 1) + " MB"
            b >= KB -> trim(b.toDouble() / KB, 0) + " KB"
            b == 0L -> "0 GB"
            else -> "$b B"
        }
    }

    private fun trim(v: Double, decimals: Int = 2): String {
        val s = String.format(java.util.Locale.US, "%.${decimals}f", v)
        val t = if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
        return t.replace('.', ',')
    }
}

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
