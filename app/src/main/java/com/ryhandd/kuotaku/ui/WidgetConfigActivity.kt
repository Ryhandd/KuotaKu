package com.ryhandd.kuotaku.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Switch
import com.ryhandd.kuotaku.R
import com.ryhandd.kuotaku.core.Kind
import com.ryhandd.kuotaku.core.Store
import com.ryhandd.kuotaku.core.WidgetConfig
import com.ryhandd.kuotaku.widget.Widgets

/** Atur susunan widget: SIM mana, jenis kuota apa dan urutannya, jumlah baris, info yang tampil. */
class WidgetConfigActivity : BaseActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var cfg: WidgetConfig
    private val enabled = mutableMapOf<Kind, Boolean>()
    private val order = mutableListOf<Kind>()
    private lateinit var preview: FrameLayout
    private lateinit var kindsBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        cfg = Store.widget(this, widgetId)
        order += cfg.kinds + Kind.entries.filter { it !in cfg.kinds }
        Kind.entries.forEach { enabled[it] = it in cfg.kinds }

        setupScreen("Atur widget", back = true)
        build()
    }

    private fun build() {
        preview = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@WidgetConfigActivity, 176))
        }
        content.addView(Ui.text(this, "Pratinjau (4×2)", 12f, R.color.kk_text2).apply { setPadding(Ui.dp(this@WidgetConfigActivity, 4), 0, 0, Ui.dp(this@WidgetConfigActivity, 6)) })
        content.addView(preview)

        // SIM
        content.addView(Ui.section(this, "SIM yang ditampilkan"))
        val modes = listOf("auto" to "Otomatis (dua SIM kalau muat)", "sim1" to "SIM 1 saja", "sim2" to "SIM 2 saja", "both" to "Dua SIM sekaligus")
        content.addView(Ui.card(this).apply {
            val group = RadioGroup(this@WidgetConfigActivity)
            modes.forEach { (key, label) ->
                group.addView(RadioButton(this@WidgetConfigActivity).apply {
                    id = View.generateViewId(); text = label; tag = key
                    isChecked = cfg.mode == key
                    setTextColor(getColor(R.color.kk_text)); minHeight = Ui.dp(this@WidgetConfigActivity, 48)
                })
            }
            group.setOnCheckedChangeListener { g, id -> cfg = cfg.copy(mode = g.findViewById<View>(id).tag as String); refresh() }
            addView(group)
            addView(switch("Tukar urutan (SIM 2 di kiri)", cfg.swap) { cfg = cfg.copy(swap = it) })
        })

        // Jenis kuota
        content.addView(Ui.section(this, "Jenis kuota & urutan"))
        kindsBox = Ui.card(this)
        content.addView(kindsBox)
        renderKinds()

        // Baris
        content.addView(Ui.section(this, "Tampilan"))
        content.addView(Ui.card(this).apply {
            addView(Ui.text(this@WidgetConfigActivity, "Maksimal baris kuota (ukuran 4×2)", 14f))
            val g = RadioGroup(this@WidgetConfigActivity).apply { orientation = RadioGroup.HORIZONTAL }
            (1..4).forEach { n ->
                g.addView(RadioButton(this@WidgetConfigActivity).apply {
                    id = View.generateViewId(); text = "$n"; tag = n; isChecked = cfg.maxRows == n
                    setTextColor(getColor(R.color.kk_text)); minHeight = Ui.dp(this@WidgetConfigActivity, 48)
                    setPadding(0, 0, Ui.dp(this@WidgetConfigActivity, 16), 0)
                })
            }
            g.setOnCheckedChangeListener { gr, id -> cfg = cfg.copy(maxRows = gr.findViewById<View>(id).tag as Int); refresh() }
            addView(g)
            addView(switch("Hitung mundur masa aktif", cfg.showCountdown) { cfg = cfg.copy(showCountdown = it) })
            addView(switch("Tanggal & jam habis", cfg.showDate) { cfg = cfg.copy(showDate = it) })
            addView(switch("Waktu update terakhir", cfg.showUpdated) { cfg = cfg.copy(showUpdated = it) })
        })

        content.addView(Ui.button(this, "Simpan widget") { save() }, Ui.lp(this, top = 8))
        refresh()
    }

    private fun switch(label: String, value: Boolean, set: (Boolean) -> Unit) = Switch(this).apply {
        text = label; isChecked = value
        setTextColor(getColor(R.color.kk_text)); minHeight = Ui.dp(this@WidgetConfigActivity, 48)
        setOnCheckedChangeListener { _, b -> set(b); refresh() }
    }

    private fun renderKinds() {
        kindsBox.removeAllViews()
        order.forEachIndexed { i, kind ->
            kindsBox.addView(Ui.row(this).apply {
                addView(CheckBox(this@WidgetConfigActivity).apply {
                    text = kind.label; isChecked = enabled[kind] == true
                    setTextColor(getColor(R.color.kk_text)); minHeight = Ui.dp(this@WidgetConfigActivity, 48)
                    setOnCheckedChangeListener { _, b -> enabled[kind] = b; syncKinds() }
                }, Ui.weight())
                addView(Ui.iconButton(this@WidgetConfigActivity, R.drawable.ic_up, getString(R.string.cd_up) + " " + kind.label) {
                    if (i > 0) { order.add(i - 1, order.removeAt(i)); syncKinds(); renderKinds() }
                }.apply { isEnabled = i > 0; alpha = if (i > 0) 1f else 0.3f })
                addView(Ui.iconButton(this@WidgetConfigActivity, R.drawable.ic_down, getString(R.string.cd_down) + " " + kind.label) {
                    if (i < order.size - 1) { order.add(i + 1, order.removeAt(i)); syncKinds(); renderKinds() }
                }.apply { isEnabled = i < order.size - 1; alpha = if (i < order.size - 1) 1f else 0.3f })
            })
        }
    }

    private fun syncKinds() {
        cfg = cfg.copy(kinds = order.filter { enabled[it] == true })
        refresh()
    }

    private fun refresh() {
        preview.removeAllViews()
        try {
            val w = resources.displayMetrics.widthPixels / resources.displayMetrics.density - 32
            val v = Widgets.build(this, cfg, w, 170f, widgetId).apply(this, preview)
            preview.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        } catch (_: Exception) {
        }
    }

    private fun save() {
        Store.saveWidget(this, widgetId, cfg)
        Widgets.update(this, AppWidgetManager.getInstance(this), widgetId)
        Widgets.scheduleTick(this)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }

    companion object {
        const val EXTRA_EDIT = "edit"
    }
}
