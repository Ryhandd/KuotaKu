package com.ryhandd.kuotaku.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.ryhandd.kuotaku.R
import com.ryhandd.kuotaku.core.Sims
import com.ryhandd.kuotaku.core.Store
import com.ryhandd.kuotaku.core.Usage
import com.ryhandd.kuotaku.core.WidgetConfig
import com.ryhandd.kuotaku.job.RefreshJob
import com.ryhandd.kuotaku.sms.SmsReceiver
import com.ryhandd.kuotaku.ussd.UssdA11yService
import com.ryhandd.kuotaku.ussd.UssdRunner
import com.ryhandd.kuotaku.widget.Widgets

/** Beranda: kartu per SIM (gaya sama dengan widget), tarik ke bawah untuk menyegarkan. */
class MainActivity : BaseActivity() {

    private val perms = buildList {
        add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.READ_SMS)
        if (Build.VERSION.SDK_INT >= 26) add(Manifest.permission.READ_PHONE_NUMBERS)
    }.toTypedArray()

    private lateinit var cards: LinearLayout
    private lateinit var banner: LinearLayout
    private lateinit var pullHint: TextView
    private val listener: () -> Unit = { runOnUiThread { render() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupScreen(getString(R.string.app_name), back = false)
        topBar.addView(Ui.iconButton(this, R.drawable.ic_refresh, getString(R.string.cd_refresh)) { refreshAll() })
        topBar.addView(Ui.iconButton(this, R.drawable.ic_settings, getString(R.string.cd_settings)) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })

        pullHint = Ui.text(this, "Lepas untuk menyegarkan", 13f, R.color.kk_text2).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 8))
        }
        banner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(pullHint)
        content.addView(banner)
        content.addView(cards)
        setupPull()

        if (missingPerms().isEmpty()) firstRun() else requestPermissions(missingPerms(), 1)
    }

    override fun onResume() {
        super.onResume()
        Store.addListener(listener)
        Usage.tick(this)
        render()
    }

    override fun onPause() {
        super.onPause()
        Store.removeListener(listener)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (missingPerms().isEmpty()) firstRun()
        render()
    }

    private fun missingPerms() = perms.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()

    private fun firstRun() {
        RefreshJob.schedule(this)
        Thread {
            SmsReceiver.scanInbox(applicationContext)
            Widgets.updateAll(applicationContext)
        }.start()
    }

    private fun refreshAll() {
        if (missingPerms().isNotEmpty()) { requestPermissions(missingPerms(), 1); return }
        UssdRunner.checkAll(this, interactive = true)
        render()
    }

    private fun render() {
        banner.removeAllViews()
        cards.removeAllViews()

        val missing = missingPerms()
        if (missing.isNotEmpty()) {
            banner.addView(Ui.card(this).apply {
                addView(Ui.text(this@MainActivity, "Izin dibutuhkan", 16f, medium = true))
                addView(Ui.text(this@MainActivity,
                    "KuotaKu perlu izin Telepon (mengirim kode USSD dan membaca SIM) dan SMS (membaca SMS info kuota dari operator). Tidak ada data yang dikirim ke internet.",
                    13f, R.color.kk_text2).apply { setPadding(0, Ui.dp(this@MainActivity, 4), 0, Ui.dp(this@MainActivity, 12)) })
                addView(Ui.button(this@MainActivity, "Beri izin") { requestPermissions(missing, 1) })
                addView(Ui.button(this@MainActivity, "Buka info aplikasi", filled = false) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                }, Ui.lp(this@MainActivity, top = 8))
            })
        }

        val sims = Sims.list(this)
        val needsMenu = sims.any { Store.config(this, it).steps.isNotEmpty() }
        if (needsMenu && !UssdA11yService.isEnabled(this)) {
            banner.addView(Ui.card(this).apply {
                addView(Ui.text(this@MainActivity, "Aktifkan Mode menu", 16f, medium = true))
                addView(Ui.text(this@MainActivity,
                    "Sisa kuota Smartfren ada di halaman kedua menu *995#. Mode menu (Aksesibilitas) membalas \"1\" otomatis saat kamu menekan segarkan. Tanpa ini, hanya paket dan masa aktif yang terbaca.",
                    13f, R.color.kk_text2).apply { setPadding(0, Ui.dp(this@MainActivity, 4), 0, Ui.dp(this@MainActivity, 12)) })
                addView(Ui.button(this@MainActivity, "Buka pengaturan Aksesibilitas") {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                })
            })
        }

        if (sims.isEmpty()) {
            cards.addView(Ui.text(this, if (missing.isNotEmpty()) "Beri izin untuk mulai." else "Tambahkan SIM untuk mulai.", 15f, R.color.kk_text2).apply {
                gravity = Gravity.CENTER
                setPadding(0, Ui.dp(this@MainActivity, 48), 0, Ui.dp(this@MainActivity, 48))
            })
            return
        }

        val cfg = WidgetConfig(maxRows = 6)
        for (sim in sims) {
            val rv = Widgets.block(this, sim.slot, Widgets.Size.LARGE, cfg, 360f, 420f, 9_000 + sim.slot)
            val v = rv.apply(this, cards)
            v.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = Ui.dp(this@MainActivity, 12) }
            cards.addView(v)
        }
        cards.addView(Ui.text(this,
            "Tarik ke bawah atau tekan tombol segarkan untuk cek semua SIM. Ketuk kartu untuk rincian dan teks balasan asli.",
            12f, R.color.kk_text2).apply { setPadding(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4), 0) })
    }

    /** Tarik-untuk-menyegarkan sederhana tanpa library. */
    private fun setupPull() {
        var startY = -1f
        var armed = false
        val threshold = Ui.dp(this, 96)
        scroll.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startY = if (scroll.scrollY == 0) e.rawY else -1f; armed = false }
                MotionEvent.ACTION_MOVE -> if (startY >= 0 && scroll.scrollY == 0) {
                    val d = e.rawY - startY
                    armed = d > threshold
                    pullHint.visibility = if (d > threshold / 3) View.VISIBLE else View.GONE
                    pullHint.text = if (armed) "Lepas untuk menyegarkan" else "Tarik untuk menyegarkan"
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pullHint.visibility = View.GONE
                    if (armed && e.actionMasked == MotionEvent.ACTION_UP) refreshAll()
                    startY = -1f; armed = false
                }
            }
            false
        }
    }
}
