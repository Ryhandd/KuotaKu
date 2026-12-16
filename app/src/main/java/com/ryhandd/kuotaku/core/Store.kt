package com.ryhandd.kuotaku.core

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Teks mentah yang pernah diterima (untuk debug di layar Detail). */
data class RawText(val time: Long, val source: String, val text: String)

/** Satu entri riwayat cek. */
data class HistoryEntry(val time: Long, val ok: Boolean, val summary: String)

data class SimState(
    val subId: Int,
    val packageName: String? = null,
    val packageTotal: Long = -1,
    val expiry: Long = -1,
    val items: List<QuotaItem> = emptyList(),
    val raw: List<RawText> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val lastCheck: Long = 0,
    val lastError: String? = null,
    /** Byte data seluler yang terpakai di SIM ini sejak [baselineAt]. */
    val usage: Long = 0,
    val baselineAt: Long = 0,
    /** Sisa kuota yang diisi manual (mis. dari aplikasi operator), -1 kalau tidak ada. */
    val manualRemaining: Long = -1,
) {
    val hasData get() = packageName != null || expiry > 0 || items.isNotEmpty()

    /** Item siap tampil: sisa kuota utama dikurangi pemakaian sejak cek terakhir. */
    fun displayItems(): List<QuotaItem> {
        var applied = false
        return items.map { it ->
            if (applied || it.kind != Kind.MAIN || it.unlimited) return@map it
            when {
                manualRemaining >= 0 -> {
                    applied = true
                    it.copy(remaining = (manualRemaining - usage).coerceAtLeast(0), estimated = true)
                }
                it.hasRemaining && usage > 0 -> {
                    applied = true
                    it.copy(remaining = (it.remaining - usage).coerceAtLeast(0), estimated = true)
                }
                else -> it
            }
        }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("sub", subId).put("pn", packageName ?: JSONObject.NULL).put("pt", packageTotal)
        .put("ex", expiry).put("lc", lastCheck).put("le", lastError ?: JSONObject.NULL)
        .put("us", usage).put("ba", baselineAt).put("mr", manualRemaining)
        .put("it", JSONArray(items.map { it.toJson() }))
        .put("raw", JSONArray(raw.map { JSONObject().put("t", it.time).put("s", it.source).put("x", it.text) }))
        .put("hi", JSONArray(history.map { JSONObject().put("t", it.time).put("o", it.ok).put("m", it.summary) }))

    companion object {
        fun fromJson(o: JSONObject) = SimState(
            subId = o.optInt("sub"),
            packageName = if (o.isNull("pn")) null else o.optString("pn"),
            packageTotal = o.optLong("pt", -1),
            expiry = o.optLong("ex", -1),
            lastCheck = o.optLong("lc"),
            lastError = if (o.isNull("le")) null else o.optString("le"),
            usage = o.optLong("us"),
            baselineAt = o.optLong("ba"),
            manualRemaining = o.optLong("mr", -1),
            items = o.optJSONArray("it")?.objects()?.map { QuotaItem.fromJson(it) }.orEmpty(),
            raw = o.optJSONArray("raw")?.objects()?.map { RawText(it.optLong("t"), it.optString("s"), it.optString("x")) }.orEmpty(),
            history = o.optJSONArray("hi")?.objects()?.map { HistoryEntry(it.optLong("t"), it.optBoolean("o"), it.optString("m")) }.orEmpty(),
        )
    }
}

/** Pengaturan cek per SIM. */
data class SimConfig(
    val provider: Provider,
    val code: String,
    val steps: List<String>,
    val numberOverride: String? = null,
    val nameOverride: String? = null,
    val enabled: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("p", provider.name).put("c", code).put("s", JSONArray(steps))
        .put("n", numberOverride ?: JSONObject.NULL).put("nm", nameOverride ?: JSONObject.NULL)
        .put("e", enabled)

    companion object {
        fun preset(p: Provider) = SimConfig(p, p.code, p.steps)
        fun fromJson(o: JSONObject): SimConfig {
            val p = Provider.of(o.optString("p")) ?: Provider.CUSTOM
            val steps = o.optJSONArray("s")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            return SimConfig(
                p, o.optString("c", p.code), steps,
                if (o.isNull("n")) null else o.optString("n").ifBlank { null },
                if (o.isNull("nm")) null else o.optString("nm").ifBlank { null },
                o.optBoolean("e", true),
            )
        }

        /** "1, 2" -> ["1","2"] */
        fun parseSteps(s: String) = s.split(',', '>', ' ').map { it.trim() }.filter { it.isNotEmpty() }
    }
}

/** Pengaturan tiap widget (susunan bisa diatur pengguna). */
data class WidgetConfig(
    /** "auto" | "sim1" | "sim2" | "both" */
    val mode: String = "auto",
    val swap: Boolean = false,
    /** Urutan jenis kuota yang ditampilkan; jenis yang tidak ada di daftar disembunyikan. */
    val kinds: List<Kind> = listOf(Kind.MAIN, Kind.DAILY, Kind.APP, Kind.VOICE, Kind.OTHER),
    val maxRows: Int = 3,
    val showCountdown: Boolean = true,
    val showDate: Boolean = true,
    val showUpdated: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("m", mode).put("sw", swap).put("k", JSONArray(kinds.map { it.name }))
        .put("r", maxRows).put("cd", showCountdown).put("dt", showDate).put("up", showUpdated)

    companion object {
        fun fromJson(o: JSONObject) = WidgetConfig(
            mode = o.optString("m", "auto"),
            swap = o.optBoolean("sw"),
            kinds = o.optJSONArray("k")?.let { a -> (0 until a.length()).map { Kind.of(a.getString(it)) } }
                ?: WidgetConfig().kinds,
            maxRows = o.optInt("r", 3),
            showCountdown = o.optBoolean("cd", true),
            showDate = o.optBoolean("dt", true),
            showUpdated = o.optBoolean("up", true),
        )
    }
}

object Store {
    private const val MAX_RAW = 12
    private const val MAX_HISTORY = 20

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("kuotaku", Context.MODE_PRIVATE)

    private val listeners = mutableSetOf<() -> Unit>()
    fun addListener(l: () -> Unit) { synchronized(listeners) { listeners += l } }
    fun removeListener(l: () -> Unit) { synchronized(listeners) { listeners -= l } }
    private fun notifyChanged() {
        val copy = synchronized(listeners) { listeners.toList() }
        copy.forEach { it() }
    }

    // ---------- state ----------
    fun state(ctx: Context, subId: Int): SimState =
        prefs(ctx).getString("state_$subId", null)?.let {
            try { SimState.fromJson(JSONObject(it)) } catch (_: Exception) { null }
        } ?: SimState(subId)

    @Synchronized
    fun saveState(ctx: Context, s: SimState) {
        prefs(ctx).edit().putString("state_${s.subId}", s.toJson().toString()).apply()
        notifyChanged()
    }

    /**
     * Gabungkan hasil parsing baru.
     * [complete] = semua halaman menu berhasil dibaca, jadi daftar kuota boleh diganti total.
     */
    @Synchronized
    fun applyResult(ctx: Context, subId: Int, texts: List<String>, source: String, complete: Boolean): SimState {
        val now = System.currentTimeMillis()
        val old = state(ctx, subId)
        val r = QuotaParser.parse(texts, now)
        val raw = (texts.filter { it.isNotBlank() }.map { RawText(now, source, it) } + old.raw).take(MAX_RAW)

        if (r.isEmpty) {
            val hist = HistoryEntry(now, false, "$source: balasan tidak berisi info kuota")
            val s = old.copy(raw = raw, history = (listOf(hist) + old.history).take(MAX_HISTORY))
            saveState(ctx, s)
            return s
        }

        val items: List<QuotaItem> = if (complete && r.items.isNotEmpty()) r.items else mergeItems(old.items, r.items)
        val freshMain = r.items.any { it.kind == Kind.MAIN && it.hasRemaining }
        val summary = buildString {
            append(source).append(": ")
            append(r.items.filter { it.kind != Kind.VOICE }.take(3).joinToString(", ") { "${it.label} ${it.displayValue()}" }
                .ifEmpty { r.packageName ?: "masa aktif diperbarui" })
        }
        val s = old.copy(
            packageName = r.packageName ?: old.packageName,
            packageTotal = if (r.packageTotal > 0) r.packageTotal else old.packageTotal,
            expiry = if (r.expiry > 0) r.expiry else old.expiry,
            items = items,
            raw = raw,
            history = (listOf(HistoryEntry(now, true, summary)) + old.history).take(MAX_HISTORY),
            lastCheck = now,
            lastError = null,
            usage = if (freshMain) 0 else old.usage,
            baselineAt = if (freshMain) now else old.baselineAt,
            manualRemaining = if (freshMain) -1 else old.manualRemaining,
        )
        saveState(ctx, s)
        return s
    }

    private fun mergeItems(old: List<QuotaItem>, new: List<QuotaItem>): List<QuotaItem> {
        val out = old.toMutableList()
        for (n in new) {
            val i = out.indexOfFirst { it.label.equals(n.label, true) }
            when {
                i < 0 -> {
                    // Item placeholder paket tidak perlu ditambah kalau sudah ada kuota utama bernilai.
                    if (!(n.label == "Kuota paket" && out.any { it.kind == Kind.MAIN && it.hasRemaining })) out += n
                }
                n.hasRemaining || n.unlimited || n.valueText != null -> out[i] = n.copy(total = if (n.total > 0) n.total else out[i].total)
            }
        }
        if (out.any { it.kind == Kind.MAIN && it.hasRemaining && it.label != "Kuota paket" }) {
            out.removeAll { it.label == "Kuota paket" && !it.hasRemaining }
        }
        return out
    }

    fun setError(ctx: Context, subId: Int, msg: String) {
        val old = state(ctx, subId)
        val now = System.currentTimeMillis()
        saveState(ctx, old.copy(lastError = msg, history = (listOf(HistoryEntry(now, false, msg)) + old.history).take(MAX_HISTORY)))
    }

    fun setManualRemaining(ctx: Context, subId: Int, bytes: Long) {
        val old = state(ctx, subId)
        if (bytes < 0) { saveState(ctx, old.copy(manualRemaining = -1)); return }
        saveState(ctx, old.copy(manualRemaining = bytes, usage = 0, baselineAt = System.currentTimeMillis()))
    }

    fun addUsage(ctx: Context, subId: Int, bytes: Long) {
        if (bytes <= 0) return
        val old = state(ctx, subId)
        if (!old.hasData) return
        saveState(ctx, old.copy(usage = old.usage + bytes))
    }

    // ---------- config ----------
    fun config(ctx: Context, sim: SimInfo): SimConfig =
        prefs(ctx).getString("cfg_${sim.subId}", null)?.let {
            try { SimConfig.fromJson(JSONObject(it)) } catch (_: Exception) { null }
        } ?: SimConfig.preset(Provider.detect(sim.mccMnc, sim.carrier))

    fun saveConfig(ctx: Context, subId: Int, c: SimConfig) {
        prefs(ctx).edit().putString("cfg_$subId", c.toJson().toString()).apply()
        notifyChanged()
    }

    // ---------- widget ----------
    fun widget(ctx: Context, id: Int, default: WidgetConfig = WidgetConfig()): WidgetConfig =
        prefs(ctx).getString("widget_$id", null)?.let {
            try { WidgetConfig.fromJson(JSONObject(it)) } catch (_: Exception) { null }
        } ?: default

    fun hasWidget(ctx: Context, id: Int) = prefs(ctx).contains("widget_$id")

    fun saveWidget(ctx: Context, id: Int, c: WidgetConfig) {
        prefs(ctx).edit().putString("widget_$id", c.toJson().toString()).apply()
    }

    fun deleteWidget(ctx: Context, id: Int) {
        prefs(ctx).edit().remove("widget_$id").apply()
    }

    // ---------- settings ----------
    /** Interval cek otomatis dalam jam, 0 = manual. */
    fun intervalHours(ctx: Context) = prefs(ctx).getInt("interval_h", 1)
    fun setIntervalHours(ctx: Context, h: Int) = prefs(ctx).edit().putInt("interval_h", h).apply()

    fun getLong(ctx: Context, key: String, def: Long) = prefs(ctx).getLong(key, def)
    fun putLong(ctx: Context, key: String, v: Long) = prefs(ctx).edit().putLong(key, v).apply()
    fun getBool(ctx: Context, key: String, def: Boolean) = prefs(ctx).getBoolean(key, def)
    fun putBool(ctx: Context, key: String, v: Boolean) = prefs(ctx).edit().putBoolean(key, v).apply()

    /** SIM yang sedang menunggu SMS balasan sampai waktu tertentu. */
    fun awaitSms(ctx: Context, subId: Int, until: Long) = putLong(ctx, "await_$subId", until)
    fun isAwaitingSms(ctx: Context, subId: Int) = getLong(ctx, "await_$subId", 0) > System.currentTimeMillis()
}
