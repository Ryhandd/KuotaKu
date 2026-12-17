package com.ryhandd.kuotaku.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.ryhandd.kuotaku.R
import com.ryhandd.kuotaku.core.Fmt
import com.ryhandd.kuotaku.core.Provider
import com.ryhandd.kuotaku.core.QuotaItem
import com.ryhandd.kuotaku.core.SimInfo
import com.ryhandd.kuotaku.core.Sims
import com.ryhandd.kuotaku.core.Store
import com.ryhandd.kuotaku.core.WidgetConfig
import com.ryhandd.kuotaku.ui.DetailActivity
import com.ryhandd.kuotaku.ui.RefreshActivity
import com.ryhandd.kuotaku.ussd.UssdRunner

/** Membangun tampilan widget (juga dipakai untuk kartu di layar aplikasi). */
object Widgets {
    enum class Size { LINE, SMALL, LARGE }

    private val PROVIDERS = listOf(
        KuotaWidgetLarge::class.java, KuotaWidgetLine::class.java, KuotaWidgetSmall::class.java,
    )

    /** Ukuran yang ditawarkan ke launcher (Android 12+), dalam dp. */
    private val SIZES = listOf(
        100f to 40f, 200f to 40f, 300f to 40f,
        100f to 100f, 200f to 100f, 300f to 100f,
        100f to 160f, 200f to 160f, 300f to 160f,
        200f to 220f, 300f to 220f, 300f to 300f,
    )

    fun allIds(ctx: Context): List<Int> {
        val mgr = AppWidgetManager.getInstance(ctx)
        return PROVIDERS.flatMap { mgr.getAppWidgetIds(ComponentName(ctx, it)).toList() }
    }

    fun updateAll(ctx: Context) {
        val app = ctx.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        for (p in PROVIDERS) for (id in mgr.getAppWidgetIds(ComponentName(app, p))) update(app, mgr, id)
        scheduleTick(app)
    }

    fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val cfg = Store.widget(ctx, id)
        val views = if (Build.VERSION.SDK_INT >= 31) {
            RemoteViews(SIZES.associate { (w, h) -> SizeF(w, h) to build(ctx, cfg, w, h, id) })
        } else {
            val o = mgr.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 250
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 110
            build(ctx, cfg, w.toFloat(), h.toFloat(), id)
        }
        try {
            mgr.updateAppWidget(id, views)
        } catch (_: Exception) {
            // Launcher menolak (mis. terlalu besar); jangan sampai aplikasi crash.
        }
    }

    /** Daftar slot SIM yang ditampilkan widget. */
    private fun slotsFor(ctx: Context, cfg: WidgetConfig, widthDp: Float): List<Int> {
        val present = Sims.list(ctx).map { it.slot }
        val slots = when (cfg.mode) {
            "sim1" -> listOf(0)
            "sim2" -> listOf(1)
            "both" -> listOf(0, 1)
            else -> if (present.size >= 2 && widthDp >= 200) present.take(2) else listOf(present.firstOrNull() ?: 0)
        }
        return if (cfg.swap) slots.reversed() else slots
    }

    fun build(ctx: Context, cfg: WidgetConfig, wDp: Float, hDp: Float, widgetId: Int): RemoteViews {
        val root = RemoteViews(ctx.packageName, R.layout.widget_root)
        val slots = slotsFor(ctx, cfg, wDp)
        val perW = (wDp - 6 * (slots.size - 1)) / slots.size
        val size = when {
            hDp < 100 -> Size.LINE
            perW < 200 -> Size.SMALL
            else -> Size.LARGE
        }
        // Launcher bisa memasang ulang (reapply) RemoteViews yang sama; tanpa ini kartu menumpuk.
        root.removeAllViews(R.id.container)
        slots.forEachIndexed { i, slot ->
            if (i > 0) root.addView(R.id.container, RemoteViews(ctx.packageName, R.layout.widget_gap))
            root.addView(R.id.container, block(ctx, slot, size, cfg, perW, hDp, widgetId * 10 + slot))
        }
        return root
    }

    /** Satu kartu SIM. [req] = request code unik untuk PendingIntent. */
    fun block(ctx: Context, slot: Int, size: Size, cfg: WidgetConfig, wDp: Float, hDp: Float, req: Int): RemoteViews {
        val layout = when (size) {
            Size.LINE -> R.layout.block_line
            Size.SMALL -> R.layout.block_small
            Size.LARGE -> R.layout.block_large
        }
        val v = RemoteViews(ctx.packageName, layout)
        val sim: SimInfo? = Sims.bySlot(ctx, slot)
        val second = slot == 1

        if (size == Size.LINE) v.setInt(R.id.provider, "setBackgroundResource", if (second) R.drawable.pill_sim2 else R.drawable.pill_sim1)
        else v.setInt(R.id.hdr, "setBackgroundResource", if (second) R.drawable.hdr_sim2 else R.drawable.hdr_sim1)

        val refreshIntent = Intent(ctx, RefreshActivity::class.java).putExtra(RefreshActivity.EXTRA_SLOT, slot)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        v.setOnClickPendingIntent(R.id.refresh, PendingIntent.getActivity(ctx, req, refreshIntent, PI_FLAGS))
        val detail = Intent(ctx, DetailActivity::class.java).putExtra(DetailActivity.EXTRA_SLOT, slot)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        v.setOnClickPendingIntent(R.id.card, PendingIntent.getActivity(ctx, 100_000 + req, detail, PI_FLAGS))

        if (sim == null) {
            v.setTextViewText(R.id.provider, "SIM ${slot + 1}")
            val msg = if (!Sims.hasPhonePermission(ctx)) "Buka KuotaKu untuk memberi izin" else "SIM ${slot + 1} tidak terdeteksi"
            showEmpty(v, size, msg)
            v.setViewVisibility(R.id.refresh, View.GONE)
            countdown(ctx, v, -1, size, cfg, wDp)
            return v
        }

        val simCfg = Store.config(ctx, sim)
        val st = Store.state(ctx, sim.subId)
        val title = simCfg.nameOverride ?: if (simCfg.provider != Provider.CUSTOM) simCfg.provider.title
        else sim.carrier.ifBlank { sim.slotLabel }
        v.setTextViewText(R.id.provider, title)

        val busy = UssdRunner.isRunning(sim.subId)
        v.setViewVisibility(R.id.busy, if (busy) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.refresh, if (busy) View.GONE else View.VISIBLE)

        if (size == Size.LARGE) {
            val num = Sims.mask(simCfg.numberOverride ?: sim.number).ifEmpty { sim.slotLabel }
            val status = when {
                busy -> "Mengecek…"
                st.lastError != null -> "Gagal cek"
                cfg.showUpdated && st.lastCheck > 0 -> Fmt.short(st.lastCheck)
                else -> null
            }
            v.setTextViewText(R.id.number, if (status != null) "$num · $status" else num)
        }

        val items = st.displayItems()
            .filter { it.kind in cfg.kinds }
            .sortedBy { cfg.kinds.indexOf(it.kind) }

        if (!st.hasData) {
            showEmpty(v, size, if (busy) "Mengecek kuota…" else st.lastError ?: "Ketuk tombol segarkan untuk cek kuota")
        } else {
            when (size) {
                Size.LARGE -> fillRows(ctx, v, items, second, cfg, hDp)
                Size.SMALL -> {
                    val main = items.firstOrNull { it.hasRemaining || it.unlimited || it.total > 0 } ?: items.firstOrNull()
                    if (main == null) showEmpty(v, size, st.packageName ?: "Tidak ada rincian kuota")
                    else {
                        v.setTextViewText(R.id.label, main.label)
                        v.setTextViewText(R.id.value, main.displayValue())
                        bar(ctx, v, main, second)
                    }
                }
                Size.LINE -> {
                    val main = items.firstOrNull { it.hasRemaining || it.unlimited || it.total > 0 } ?: items.firstOrNull()
                    v.setTextViewText(R.id.value, main?.displayValue() ?: st.packageName ?: "–")
                    if (main != null && main.hasRemaining && main.fraction in 0f..0.1f) warnText(ctx, v, R.id.value)
                }
            }
        }

        countdown(ctx, v, st.expiry, size, cfg, wDp)
        return v
    }

    private fun showEmpty(v: RemoteViews, size: Size, msg: String) {
        when (size) {
            Size.LINE -> v.setTextViewText(R.id.value, msg)
            Size.SMALL -> {
                v.setViewVisibility(R.id.empty, View.VISIBLE)
                v.setTextViewText(R.id.empty, msg)
                v.setViewVisibility(R.id.bars, View.GONE)
                v.setViewVisibility(R.id.value, View.GONE)
                v.setViewVisibility(R.id.label, View.GONE)
            }
            Size.LARGE -> {
                v.setViewVisibility(R.id.empty, View.VISIBLE)
                v.setTextViewText(R.id.empty, msg)
                v.setViewVisibility(R.id.rows, View.GONE)
            }
        }
    }

    private fun fillRows(ctx: Context, v: RemoteViews, items: List<QuotaItem>, second: Boolean, cfg: WidgetConfig, hDp: Float) {
        // header 44 + padding 8 + footer 30
        var avail = hDp - 82
        val bigFirst = hDp >= 150
        var count = 0
        v.removeAllViews(R.id.rows)
        for ((i, it) in items.withIndex()) {
            if (count >= cfg.maxRows) break
            val big = i == 0 && bigFirst
            val need = if (big) 58 else 33
            if (count > 0 && avail < need) break
            avail -= need
            val row = RemoteViews(ctx.packageName, if (big) R.layout.row_main else R.layout.row_quota)
            row.setTextViewText(R.id.label, it.label)
            row.setTextViewText(R.id.value, it.displayValue())
            bar(ctx, row, it, second)
            v.addView(R.id.rows, row)
            count++
        }
        if (count == 0) showEmpty(v, Size.LARGE, "Tidak ada kuota untuk jenis yang dipilih")
    }

    private fun bar(ctx: Context, v: RemoteViews, item: QuotaItem, second: Boolean) {
        val f = item.fraction
        if (f < 0) {
            v.setViewVisibility(R.id.bars, if (item.unlimited) View.VISIBLE else View.GONE)
            if (item.unlimited) setBar(v, if (second) R.id.bar2 else R.id.bar1, 1f)
            return
        }
        val warn = f < 0.10f
        setBar(v, if (warn) R.id.barw else if (second) R.id.bar2 else R.id.bar1, f)
        if (warn) warnText(ctx, v, R.id.value)
    }

    private fun setBar(v: RemoteViews, id: Int, f: Float) {
        for (b in intArrayOf(R.id.bar1, R.id.bar2, R.id.barw)) v.setViewVisibility(b, if (b == id) View.VISIBLE else View.GONE)
        v.setProgressBar(id, 1000, (f * 1000).toInt().coerceIn(if (f > 0f) 8 else 0, 1000), false)
    }

    private fun warnText(ctx: Context, v: RemoteViews, id: Int) {
        if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(id, "setTextColor", R.color.kk_warn)
        else v.setTextColor(id, ctx.getColor(R.color.kk_warn))
    }

    private fun countdown(ctx: Context, v: RemoteViews, expiry: Long, size: Size, cfg: WidgetConfig, wDp: Float) {
        val hasFooter = size != Size.LINE
        if (expiry <= 0 || !cfg.showCountdown) {
            v.setViewVisibility(R.id.days, View.GONE)
            v.setViewVisibility(R.id.chrono, View.GONE)
            if (hasFooter) {
                if (expiry > 0 && cfg.showDate) v.setTextViewText(R.id.date, "Aktif s.d. " + Fmt.dateTime(expiry))
                else v.setViewVisibility(R.id.footer, View.GONE)
            }
            return
        }
        val rem = expiry - System.currentTimeMillis()
        if (rem <= 0) {
            v.setTextViewText(R.id.days, "Masa aktif habis")
            warnText(ctx, v, R.id.days)
            v.setViewVisibility(R.id.chrono, View.GONE)
        } else {
            val days = rem / Fmt.DAY
            val inDay = rem % Fmt.DAY
            if (days > 0) v.setTextViewText(R.id.days, "${days}h") else v.setViewVisibility(R.id.days, View.GONE)
            v.setChronometer(R.id.chrono, SystemClock.elapsedRealtime() + inDay, null, true)
            v.setChronometerCountDown(R.id.chrono, true)
            if (rem < Fmt.DAY) { warnText(ctx, v, R.id.chrono); warnText(ctx, v, R.id.days) }
        }
        if (hasFooter) {
            val showDate = cfg.showDate && !(size == Size.SMALL && wDp < 150)
            if (showDate) v.setTextViewText(R.id.date, Fmt.dateTime(expiry)) else v.setViewVisibility(R.id.date, View.GONE)
        }
    }

    /**
     * Satu alarm (tidak membangunkan HP) di pergantian "hari" hitung mundur terdekat,
     * supaya angka hari ikut turun. Detiknya dijalankan sistem lewat Chronometer.
     */
    fun scheduleTick(ctx: Context) {
        val now = System.currentTimeMillis()
        val next = Sims.list(ctx).mapNotNull { s ->
            val e = Store.state(ctx, s.subId).expiry
            if (e > now) ((e - now) % Fmt.DAY).let { if (it == 0L) Fmt.DAY else it } else null
        }.minOrNull()
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, TickReceiver::class.java).setAction(TickReceiver.ACTION_TICK), PI_FLAGS)
        am.cancel(pi)
        if (next == null || allIds(ctx).isEmpty()) return
        val at = now + next + 1000
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExact(AlarmManager.RTC, at, pi)
            else am.setWindow(AlarmManager.RTC, at, 60_000, pi)
        } catch (_: SecurityException) {
            am.setWindow(AlarmManager.RTC, at, 60_000, pi)
        }
    }

    const val PI_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
