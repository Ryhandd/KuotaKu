package com.ryhandd.kuotaku.ui

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.Switch
import android.widget.Toast
import com.ryhandd.kuotaku.BuildConfig
import com.ryhandd.kuotaku.R
import com.ryhandd.kuotaku.core.Provider
import com.ryhandd.kuotaku.core.Root
import com.ryhandd.kuotaku.core.SimConfig
import com.ryhandd.kuotaku.core.Sims
import com.ryhandd.kuotaku.core.Store
import com.ryhandd.kuotaku.core.Usage
import com.ryhandd.kuotaku.job.RefreshJob
import com.ryhandd.kuotaku.ussd.UssdA11yService
import com.ryhandd.kuotaku.widget.Widgets

/** Pengaturan: kode USSD per SIM, interval cek, izin latar belakang, panduan ColorOS. */
class SettingsActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupScreen("Pengaturan", back = true)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        content.removeAllViews()
        simSection()
        intervalSection()
        permissionSection()
        colorOsSection()
        widgetSection()
        aboutSection()
    }

    // ---------- SIM ----------
    private fun simSection() {
        content.addView(Ui.section(this, "Kode USSD per SIM"))
        val sims = Sims.list(this)
        if (sims.isEmpty()) {
            content.addView(Ui.text(this, "Tidak ada SIM terdeteksi (atau izin telepon belum diberikan).", 14f, R.color.kk_text2))
            return
        }
        for (sim in sims) {
            val cfg = Store.config(this, sim)
            val card = Ui.card(this)
            card.addView(Ui.text(this, "${sim.slotLabel} · ${sim.carrier.ifBlank { "Tanpa nama" }}", 16f, medium = true)
                .apply { setPadding(0, 0, 0, Ui.dp(this@SettingsActivity, 8)) })

            val providers = Provider.entries
            val spinner = Spinner(this).apply {
                adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_dropdown_item,
                    providers.map { it.title + if (it.verified) "" else if (it == Provider.CUSTOM) "" else " (belum diuji)" })
                setSelection(providers.indexOf(cfg.provider))
                minimumHeight = Ui.dp(this@SettingsActivity, 48)
            }
            val code = Ui.field(this, "Kode USSD, mis. *995#", cfg.code, phone = true)
            val steps = Ui.field(this, "Balasan menu, pisah koma (mis. 1)", cfg.steps.joinToString(", "), phone = true)
            val number = Ui.field(this, "Nomor untuk tampilan (opsional)", cfg.numberOverride, phone = true)
            val name = Ui.field(this, "Nama di widget (opsional)", cfg.nameOverride)
            val note = Ui.text(this, cfg.provider.note, 12f, R.color.kk_text2).apply {
                setPadding(0, 0, 0, Ui.dp(this@SettingsActivity, 8))
            }
            var first = true
            spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (first) { first = false; return }
                    val pr = providers[pos]
                    code.setText(pr.code)
                    steps.setText(pr.steps.joinToString(", "))
                    note.text = pr.note
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            val enabled = Switch(this).apply {
                text = "Ikut cek otomatis"
                isChecked = cfg.enabled
                setTextColor(getColor(R.color.kk_text))
                minHeight = Ui.dp(this@SettingsActivity, 48)
            }
            card.addView(Ui.text(this, "Operator", 12f, R.color.kk_text2))
            card.addView(spinner)
            card.addView(note)
            card.addView(code)
            card.addView(steps)
            card.addView(number)
            card.addView(name)
            card.addView(enabled)
            card.addView(Ui.button(this, "Simpan") {
                Store.saveConfig(this, sim.subId, SimConfig(
                    provider = providers[spinner.selectedItemPosition],
                    code = code.text.toString().trim(),
                    steps = SimConfig.parseSteps(steps.text.toString()),
                    numberOverride = number.text.toString().trim().ifBlank { null },
                    nameOverride = name.text.toString().trim().ifBlank { null },
                    enabled = enabled.isChecked,
                ))
                Widgets.updateAll(this)
                Toast.makeText(this, "Tersimpan", Toast.LENGTH_SHORT).show()
            }, Ui.lp(this, top = 8))
            content.addView(card)
        }
        content.addView(Ui.text(this,
            "Mode kode sendiri: isi kode USSD operator apa pun. Parser otomatis mengenali angka GB/MB, label kuota, kata \"Sepuasnya/Unlimited\", dan tanggal kedaluwarsa. Balasan lewat SMS juga ditangkap selama 3 menit setelah cek.",
            12f, R.color.kk_text2).apply { setPadding(Ui.dp(this@SettingsActivity, 4), 0, Ui.dp(this@SettingsActivity, 4), 0) })
    }

    // ---------- interval ----------
    private fun intervalSection() {
        content.addView(Ui.section(this, "Cek otomatis"))
        val card = Ui.card(this)
        val options = listOf(1 to "Tiap 1 jam", 3 to "Tiap 3 jam", 6 to "Tiap 6 jam", 0 to "Manual saja")
        val group = RadioGroup(this)
        val current = Store.intervalHours(this)
        options.forEach { (h, label) ->
            group.addView(RadioButton(this).apply {
                id = View.generateViewId()
                text = label
                tag = h
                isChecked = h == current
                setTextColor(getColor(R.color.kk_text))
                minHeight = Ui.dp(this@SettingsActivity, 48)
            })
        }
        group.setOnCheckedChangeListener { g, id ->
            val h = g.findViewById<View>(id).tag as Int
            Store.setIntervalHours(this, h)
            RefreshJob.schedule(this)
        }
        card.addView(group)
        card.addView(Ui.text(this,
            "Cek otomatis berjalan tanpa dialog, jadi hanya halaman pertama menu yang terbaca. Hitung mundur di widget tetap berjalan per detik apa pun pilihannya.",
            12f, R.color.kk_text2))
        content.addView(card)
    }

    // ---------- izin ----------
    private fun permissionSection() {
        content.addView(Ui.section(this, "Izin & latar belakang"))
        val card = Ui.card(this)
        val pm = getSystemService(PowerManager::class.java)

        statusRow(card, "Mode menu (Aksesibilitas)", UssdA11yService.isEnabled(this),
            "Membaca halaman lanjutan menu USSD, mis. sisa kuota Smartfren.") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        statusRow(card, "Akses penggunaan (Usage Access)", Usage.hasAccess(this),
            "Mengisi celah estimasi pemakaian data setelah HP restart.") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        statusRow(card, "Bebas optimasi baterai", pm.isIgnoringBatteryOptimizations(packageName),
            "Supaya cek terjadwal tidak dimatikan sistem.") {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val am = getSystemService(AlarmManager::class.java)
            statusRow(card, "Alarm tepat waktu", am.canScheduleExactAlarms(),
                "Angka hari di hitung mundur berganti tepat waktu.") {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        }
        if (Root.available()) {
            card.addView(Ui.text(this, "Root terdeteksi", 15f, medium = true).apply {
                setPadding(0, Ui.dp(this@SettingsActivity, 12), 0, 0)
            })
            card.addView(Ui.text(this,
                "Beri semua izin, bebaskan dari optimasi baterai, dan nyalakan Mode menu sekaligus lewat su.",
                12f, R.color.kk_text2).apply { setPadding(0, 0, 0, Ui.dp(this@SettingsActivity, 8)) })
            card.addView(Ui.button(this, "Atur semua otomatis (root)") {
                Toast.makeText(this, "Menjalankan su…", Toast.LENGTH_SHORT).show()
                Thread {
                    val (ok, out) = Root.setup(applicationContext)
                    runOnUiThread {
                        Toast.makeText(this, if (ok) "Selesai. Semua sudah diatur." else "Gagal: ${out.take(120)}", Toast.LENGTH_LONG).show()
                        render()
                    }
                }.start()
            })
        }
        content.addView(card)
    }

    private fun statusRow(card: LinearLayout, title: String, on: Boolean, desc: String, open: () -> Unit) {
        card.addView(Ui.row(this).apply {
            setPadding(0, Ui.dp(this@SettingsActivity, 4), 0, Ui.dp(this@SettingsActivity, 4))
            addView(LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(Ui.text(this@SettingsActivity, title, 15f, medium = true))
                addView(Ui.text(this@SettingsActivity, (if (on) "Aktif. " else "Belum aktif. ") + desc, 12f,
                    if (on) R.color.kk_text2 else R.color.kk_warn))
            }, Ui.weight())
            addView(Ui.button(this@SettingsActivity, if (on) "Buka" else "Aktifkan", filled = !on) { open() })
        })
    }

    // ---------- ColorOS ----------
    private fun colorOsSection() {
        content.addView(Ui.section(this, "Panduan whitelist ColorOS"))
        val card = Ui.card(this)
        val steps = listOf(
            "Pengaturan → Aplikasi → Manajemen aplikasi → KuotaKu → Penggunaan baterai: nyalakan \"Izinkan aktivitas latar belakang\", \"Izinkan mulai otomatis\", dan \"Izinkan dimulai oleh aplikasi lain\".",
            "Pengaturan → Baterai → Pengaturan lainnya → Optimalkan penggunaan baterai → KuotaKu → \"Jangan optimalkan\" (atau tombol Bebas optimasi baterai di atas).",
            "Buka layar aplikasi terbaru, tahan kartu KuotaKu lalu pilih Kunci, supaya tidak ikut dibersihkan.",
            "Pengaturan → Pengaturan tambahan → Aksesibilitas → Aplikasi yang diunduh → KuotaKu → aktifkan Mode menu.",
            "ColorOS kadang mematikan layanan Aksesibilitas setelah aplikasi dibersihkan. Kalau banner \"Aktifkan Mode menu\" muncul lagi, ulangi langkah 4 atau pakai tombol root.",
        )
        steps.forEachIndexed { i, s ->
            card.addView(Ui.row(this).apply {
                gravity = android.view.Gravity.TOP
                addView(Ui.text(this@SettingsActivity, "${i + 1}.", 14f, R.color.kk_sim1, medium = true),
                    LinearLayout.LayoutParams(Ui.dp(this@SettingsActivity, 24), LinearLayout.LayoutParams.WRAP_CONTENT))
                addView(Ui.text(this@SettingsActivity, s, 14f), Ui.weight())
                setPadding(0, Ui.dp(this@SettingsActivity, 4), 0, Ui.dp(this@SettingsActivity, 4))
            })
        }
        card.addView(Ui.button(this, "Buka info aplikasi", filled = false) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }, Ui.lp(this, top = 8))
        content.addView(card)
    }

    // ---------- widget ----------
    private fun widgetSection() {
        content.addView(Ui.section(this, "Widget"))
        val ids = Widgets.allIds(this)
        val card = Ui.card(this)
        if (ids.isEmpty()) {
            card.addView(Ui.text(this,
                "Belum ada widget. Tahan layar beranda → Widget → KuotaKu. Tersedia ukuran 4×2, 4×1, dan 2×2, semuanya bisa di-resize.",
                14f, R.color.kk_text2))
        }
        ids.forEachIndexed { i, id ->
            card.addView(Ui.button(this, "Atur susunan widget ${i + 1}", filled = false) {
                startActivity(Intent(this, WidgetConfigActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(WidgetConfigActivity.EXTRA_EDIT, true))
            }, Ui.lp(this, bottom = 8))
        }
        content.addView(card)
    }

    private fun aboutSection() {
        content.addView(Ui.section(this, "Tentang"))
        content.addView(Ui.card(this).apply {
            addView(Ui.text(this@SettingsActivity, "KuotaKu ${BuildConfig.VERSION_NAME}", 15f, medium = true))
            addView(Ui.text(this@SettingsActivity,
                "Monitor kuota ringan tanpa internet, tanpa iklan, tanpa pelacak. Semua data tersimpan di HP.",
                13f, R.color.kk_text2).apply { setPadding(0, 0, 0, Ui.dp(this@SettingsActivity, 8)) })
            addView(Ui.button(this@SettingsActivity, "Buka GitHub", filled = false) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Ryhandd/KuotaKu")))
            })
        })
    }
}
