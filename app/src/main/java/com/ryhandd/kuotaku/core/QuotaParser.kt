package com.ryhandd.kuotaku.core

import java.util.Calendar
import java.util.Locale

/**
 * Parser generik untuk teks balasan USSD / SMS operator Indonesia.
 *
 * Tidak memakai kelas Android sama sekali supaya bisa diuji di JVM biasa.
 * Alur:
 *  1. buang baris menu (`1.Next`, `0.Buy Package`, `1. 5GB 6jam 5rb`, ...)
 *  2. gabungkan semua halaman jadi satu kalimat panjang
 *  3. pecah per segmen (koma + spasi, titik akhir kalimat, titik koma)
 *  4. segmen pertama yang berisi tanggal = paket + masa aktif
 *  5. segmen lain yang berisi ukuran data / "Sepuasnya" / menit = baris kuota
 */
object QuotaParser {

    private val MENU_LINE = Regex("""^\s*\d{1,2}\s*[.)](?!\d)\s*(.*)$""")
    private val MENU_WORDS = Regex(
        """(?i)\b(next|back|buy|beli|menu|kembali|lanjut\w*|selanjutnya|daftar|promo|batal|cancel|bantuan|help|info|paket\s+lain|more)\b|\d+\s*rb\b|\brp\.?\s*\d"""
    )

    private val SEGMENT_SPLIT = Regex("""\s*[;|]\s*|\s*[!?]+\s+|\s*,\s+|\s+,\s*|(?<=[\p{L}\d)]{2})\.\s+(?=[A-Z])|\s+-\s+""")

    private const val NUM = """(\d+(?:[.,]\d+)?)"""
    private val AMOUNT = Regex("""(?i)$NUM\s*(GB|MB|KB|GiB|MiB)\b""")
    private val BARE_VALUE = Regex("""^(.*?)\s*[:=]\s*$NUM\s*$""")
    private val UNLIMITED = Regex("""(?i)\b(sepuasnya|unlimited|unlimted|tanpa\s+batas|tak\s+terbatas)\b""")
    private val MINUTES = Regex("""(?i)(\d+)\s*(menit|mnt|min|sms)\b""")

    private val DATE_NUM = Regex(
        """(\d{1,2})[/.-](\d{1,2})[/.-](\d{4}|\d{2})(?!\d)(?:\s*(?:pk\.?|pukul|jam)?\s*(\d{1,2})[:.](\d{2})(?:[:.](\d{2}))?)?"""
    )
    private val DATE_TEXT = Regex(
        """(?i)(\d{1,2})\s+(jan|feb|mar|apr|mei|may|jun|jul|agu|agt|aug|sep|okt|oct|nov|des|dec)[a-z]*\.?\s+(\d{4})(?:\s*(?:pk\.?|pukul|jam)?\s*(\d{1,2})[:.](\d{2})(?:[:.](\d{2}))?)?"""
    )
    private val EXPIRY_TAIL = Regex(
        """(?i)(?:[\s:,]*(?:expired\s*date|exp\.?\s*date|expired|exp\.?|masa\s*aktif|berlaku|aktif|valid(?:\s+until)?|hingga|sampai|s\.?\s*/?\s*d\.?|sd|until|tgl|tanggal|:))+[\s:]*$"""
    )
    private val DATA_LABEL = Regex("""(?i)kuota|data|internet|4g|5g|sisa|utama|harian|akumulatif|reguler|nasional""")

    fun parse(texts: List<String>, now: Long = System.currentTimeMillis()): ParseResult {
        val joined = texts.joinToString(" ") { cleanText(it) }
            .replace(Regex("""\s+"""), " ").trim()
        if (joined.isEmpty()) return ParseResult()

        var packageName: String? = null
        var packageTotal = -1L
        var expiry = -1L
        val items = ArrayList<QuotaItem>()

        for (raw in joined.split(SEGMENT_SPLIT)) {
            val seg = raw.trim().trimEnd('.', '!').trim()
            if (seg.isEmpty()) continue

            val date = findDate(seg, now)
            if (date != null) {
                if (expiry < 0) {
                    expiry = date.first
                    val before = seg.substring(0, date.second).replace(EXPIRY_TAIL, "").trim()
                    if (before.isNotEmpty() && packageName == null) {
                        packageName = normalizeLabel(before)
                        AMOUNT.find(before)?.let { packageTotal = toBytes(it) }
                    }
                }
                continue
            }

            parseItem(seg)?.let { items += it }
        }

        // Paket punya total (mis. "15GB") dan cuma ada satu kuota utama -> pakai sebagai total.
        val mains = items.withIndex().filter { it.value.kind == Kind.MAIN && !it.value.unlimited }
        if (packageTotal > 0 && mains.size == 1 && mains[0].value.total < 0) {
            val (i, it) = mains[0]
            items[i] = it.copy(total = maxOf(packageTotal, it.remaining))
        }
        val hasData = items.any { it.kind != Kind.VOICE && (it.hasRemaining || it.unlimited) }
        if (!hasData && packageTotal > 0) {
            items.add(0, QuotaItem("Kuota paket", Kind.MAIN, total = packageTotal))
        }
        if (packageName?.contains("nonstop", ignoreCase = true) == true &&
            items.none { it.kind == Kind.APP && it.unlimited }
        ) {
            items += QuotaItem("Nonstop (chat & aplikasi ringan)", Kind.APP, unlimited = true, valueText = "Unlimited")
        }
        return ParseResult(packageName, packageTotal, expiry, items)
    }

    /** Buang baris menu, sisakan isi informatif. */
    internal fun cleanText(text: String): String = text.replace("\r", "").lines().mapNotNull { line ->
        val m = MENU_LINE.matchEntire(line) ?: return@mapNotNull line
        val body = m.groupValues[1].trim()
        val words = body.split(Regex("""\s+""")).count { it.isNotBlank() }
        if (MENU_WORDS.containsMatchIn(body) || words <= 2) null else body
    }.joinToString(" ")

    private fun parseItem(seg: String): QuotaItem? {
        // "2,5GB/10GB", "2.5 GB dari 10 GB", "Kuota Utama 3GB"
        val amounts = AMOUNT.findAll(seg).toList()
        if (amounts.isNotEmpty()) {
            val label = labelFrom(seg.substring(0, amounts[0].range.first))
                .ifEmpty { labelFrom(seg.substring(amounts.last().range.last + 1)) }
                .ifEmpty { "Kuota" }
            val remaining = toBytes(amounts[0])
            val total = if (amounts.size >= 2) toBytes(amounts[1]) else -1L
            return QuotaItem(label, classify(label, true), remaining, if (total >= remaining) total else -1)
        }

        UNLIMITED.find(seg)?.let { m ->
            val label = labelFrom(seg.substring(0, m.range.first)).ifEmpty { return null }
            val word = m.value.trim().lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
            return QuotaItem(label, classify(label, false), unlimited = true, valueText = word)
        }

        BARE_VALUE.matchEntire(seg)?.let { m ->
            val label = labelFrom(m.groupValues[1])
            if (label.isNotEmpty() && DATA_LABEL.containsMatchIn(label)) {
                // Operator sering menulis sisa kuota tanpa satuan (Smartfren: "0.00"), satuannya GB.
                val gb = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
                return QuotaItem(label, classify(label, true), (gb * Bytes.GB).toLong())
            }
        }

        MINUTES.find(seg)?.let { m ->
            val label = labelFrom(seg.substring(0, m.range.first)).ifEmpty { "Telepon" }
            return QuotaItem(label, Kind.VOICE, valueText = m.value.trim())
        }
        return null
    }

    private fun labelFrom(s: String): String = normalizeLabel(
        s.replace(Regex("""(?i)\b(sisa|tersisa|anda|kamu|adalah|sebesar)\b"""), " ")
            .replace(Regex("""[:=/]"""), " ")
    )

    internal fun normalizeLabel(s: String): String = s
        .replace(Regex("""(?i)4G\W{0,2}5G"""), "4G/5G")
        .replace(Regex("""\s+"""), " ")
        .trim(' ', '-', ',', '.', '+')
        .trim()

    internal fun classify(label: String, isData: Boolean): Kind {
        val l = label.lowercase(Locale.ROOT)
        return when {
            Regex("""nelp|telp|telepon|call|menit|\bsms\b|panggilan""").containsMatchIn(l) -> Kind.VOICE
            Regex("""harian|daily|per hari|hari ini""").containsMatchIn(l) -> Kind.DAILY
            Regex("""whatsapp|\bwa\b|aplikasi|\bapps?\b|sosmed|youtube|tiktok|instagram|\big\b|spotify|game|chat|lokal|malam|midnight|nonstop|streaming|netflix|zoom|edukasi|conference|musik|video""").containsMatchIn(l) -> Kind.APP
            Regex("""kuota|data|internet|utama|akumulatif|4g|5g|reguler|nasional|flash|aon""").containsMatchIn(l) -> Kind.MAIN
            isData -> Kind.MAIN
            else -> Kind.OTHER
        }
    }

    internal fun toBytes(m: MatchResult): Long {
        val v = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return -1
        val mult = when (m.groupValues[2].uppercase(Locale.ROOT)) {
            "GB", "GIB" -> Bytes.GB
            "MB", "MIB" -> Bytes.MB
            else -> Bytes.KB
        }
        return (v * mult).toLong()
    }

    /** @return (epoch millis, index awal tanggal di segmen) */
    internal fun findDate(seg: String, now: Long): Pair<Long, Int>? {
        DATE_NUM.find(seg)?.let { m ->
            val g = m.groupValues
            val d = g[1].toInt(); val mo = g[2].toInt()
            var y = g[3].toInt(); if (y < 100) y += 2000
            if (d in 1..31 && mo in 1..12) return toMillis(y, mo, d, g[4], g[5], g[6]) to m.range.first
        }
        DATE_TEXT.find(seg)?.let { m ->
            val g = m.groupValues
            val mo = monthOf(g[2]) ?: return null
            return toMillis(g[3].toInt(), mo, g[1].toInt(), g[4], g[5], g[6]) to m.range.first
        }
        return null
    }

    private fun monthOf(s: String): Int? = when (s.lowercase(Locale.ROOT).take(3)) {
        "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "mei", "may" -> 5; "jun" -> 6
        "jul" -> 7; "agu", "agt", "aug" -> 8; "sep" -> 9; "okt", "oct" -> 10; "nov" -> 11
        "des", "dec" -> 12; else -> null
    }

    private fun toMillis(y: Int, mo: Int, d: Int, h: String, mi: String, s: String): Long {
        val c = Calendar.getInstance()
        c.clear()
        if (h.isEmpty()) c.set(y, mo - 1, d, 23, 59, 59)
        else c.set(y, mo - 1, d, h.toInt(), mi.toInt(), if (s.isEmpty()) 0 else s.toInt())
        return c.timeInMillis
    }
}
