package com.ryhandd.kuotaku.ui

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.ryhandd.kuotaku.R
import com.ryhandd.kuotaku.core.Bytes
import com.ryhandd.kuotaku.core.Fmt
import com.ryhandd.kuotaku.core.Provider
import com.ryhandd.kuotaku.core.QuotaItem
import com.ryhandd.kuotaku.core.Sims
import com.ryhandd.kuotaku.core.Store
import com.ryhandd.kuotaku.ussd.UssdRunner

/** Detail SIM: semua jenis kuota, teks balasan mentah (bisa disalin), dan riwayat cek. */
class DetailActivity : BaseActivity() {
    private var slot = 0
    private val handler = Handler(Looper.getMainLooper())
    private var countdownView: TextView? = null
    private var expiry = -1L
    private val listener: () -> Unit = { runOnUiThread { render() } }
    private val ticker = object : Runnable {
        override fun run() {
            countdownView?.let { tv ->
                val rem = expiry - System.currentTimeMillis()
                tv.text = if (rem > 0) Fmt.countdown(rem) else "Masa aktif habis"
                tv.setTextColor(getColor(if (rem < Fmt.DAY) R.color.kk_warn else R.color.kk_text))
            }
            handler.postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        slot = intent.getIntExtra(EXTRA_SLOT, 0)
        setupScreen("SIM ${slot + 1}", back = true)
        topBar.addView(Ui.iconButton(this, R.drawable.ic_refresh, getString(R.string.cd_refresh)) { check() })
    }

    override fun onResume() {
        super.onResume()
        Store.addListener(listener)
        render()
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        Store.removeListener(listener)
        handler.removeCallbacks(ticker)
    }

    private fun check() {
        val sim = Sims.bySlot(this, slot) ?: return
        UssdRunner.check(this, sim, interactive = true)
        Toast.makeText(this, "Mengecek kuota…", Toast.LENGTH_SHORT).show()
        render()
    }

    private fun render() {
        content.removeAllViews()
        countdownView = null
        val sim = Sims.bySlot(this, slot)
        if (sim == null) {
            content.addView(Ui.text(this, "SIM ${slot + 1} tidak terdeteksi.", 15f, R.color.kk_text2))
            return
        }
        val cfg = Store.config(this, sim)
        val st = Store.state(this, sim.subId)
        val title = cfg.nameOverride ?: if (cfg.provider != Provider.CUSTOM) cfg.provider.title else sim.carrier
        (topBar.getChildAt(1) as? TextView)?.text = "${sim.slotLabel} · $title"

        // Ringkasan
        content.addView(Ui.card(this).apply {
            val num = Sims.mask(cfg.numberOverride ?: sim.number)
            if (num.isNotEmpty()) addView(Ui.text(this@DetailActivity, num, 13f, R.color.kk_text2))
            addView(Ui.text(this@DetailActivity, st.packageName ?: "Paket belum diketahui", 18f, medium = true))
            if (st.expiry > 0) {
                expiry = st.expiry
                addView(Ui.text(this@DetailActivity, "Sisa masa aktif", 12f, R.color.kk_text2).apply {
                    setPadding(0, Ui.dp(this@DetailActivity, 12), 0, 0)
                })
                countdownView = Ui.text(this@DetailActivity, "", 24f, medium = true).apply {
                    fontFeatureSettings = "tnum"
                }
                addView(countdownView)
                addView(Ui.text(this@DetailActivity, "Habis ${Fmt.dateTime(st.expiry)}", 13f, R.color.kk_text2))
            }
            val status = when {
                UssdRunner.isRunning(sim.subId) -> "Sedang mengecek…"
                st.lastError != null -> "Gagal: ${st.lastError}"
                else -> "Diperbarui ${Fmt.short(st.lastCheck)}"
            }
            addView(Ui.text(this@DetailActivity, status, 12f, if (st.lastError != null) R.color.kk_warn else R.color.kk_text2).apply {
                setPadding(0, Ui.dp(this@DetailActivity, 8), 0, 0)
            })
        })

        // Semua kuota
        content.addView(Ui.section(this, "Semua kuota"))
        val items = st.displayItems()
        content.addView(Ui.card(this).apply {
            if (items.isEmpty()) addView(Ui.text(this@DetailActivity, "Belum ada rincian kuota. Tekan segarkan.", 14f, R.color.kk_text2))
            items.forEach { addView(row(it, sim.slot == 1)) }
            if (st.usage > 0 || st.manualRemaining >= 0) {
                val since = if (st.baselineAt > 0) Fmt.short(st.baselineAt) else "cek terakhir"
                addView(Ui.text(this@DetailActivity,
                    "Data seluler terpakai di SIM ini sejak $since: ${Bytes.format(st.usage)}. Angka bertanda ≈ adalah estimasi.",
                    12f, R.color.kk_text2).apply { setPadding(0, Ui.dp(this@DetailActivity, 4), 0, 0) })
            }
        })
        content.addView(Ui.row(this).apply {
            addView(Ui.button(this@DetailActivity, "Cek sekarang") { check() }, Ui.weight())
            addView(View(this@DetailActivity), LinearLayout.LayoutParams(Ui.dp(this@DetailActivity, 8), 1))
            addView(Ui.button(this@DetailActivity, if (st.manualRemaining >= 0) "Ubah sisa manual" else "Atur sisa manual", filled = false) {
                askManual(sim.subId, st.manualRemaining)
            }, Ui.weight())
        })
        if (st.manualRemaining >= 0) {
            content.addView(Ui.button(this, "Hapus sisa manual", filled = false) {
                Store.setManualRemaining(this, sim.subId, -1)
            }, Ui.lp(this, top = 8))
        }
        if (cfg.provider == Provider.TRI) {
            content.addView(Ui.text(this,
                "Tri hanya mengirim nama paket dan masa aktif. Isi sisa kuota dari aplikasi bima+ lewat \"Atur sisa manual\", lalu KuotaKu menguranginya otomatis sesuai pemakaian data.",
                12f, R.color.kk_text2).apply { setPadding(Ui.dp(this@DetailActivity, 4), Ui.dp(this@DetailActivity, 8), 0, 0) })
        }

        // Teks mentah
        content.addView(Ui.section(this, "Teks balasan asli"))
        if (st.raw.isEmpty()) content.addView(Ui.text(this, "Belum ada.", 14f, R.color.kk_text2))
        st.raw.forEach { r ->
            content.addView(Ui.card(this).apply {
                addView(Ui.row(this@DetailActivity).apply {
                    addView(Ui.text(this@DetailActivity, "${r.source} · ${Fmt.short(r.time)}", 12f, R.color.kk_text2), Ui.weight())
                    addView(Ui.iconButton(this@DetailActivity, R.drawable.ic_copy, getString(R.string.cd_copy)) {
                        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("USSD", r.text))
                        Toast.makeText(this@DetailActivity, "Disalin", Toast.LENGTH_SHORT).show()
                    })
                })
                addView(Ui.text(this@DetailActivity, r.text, 13f).apply {
                    typeface = Typeface.MONOSPACE
                    setTextIsSelectable(true)
                })
            })
        }

        // Riwayat
        content.addView(Ui.section(this, "Riwayat cek"))
        content.addView(Ui.card(this).apply {
            if (st.history.isEmpty()) addView(Ui.text(this@DetailActivity, "Belum ada.", 14f, R.color.kk_text2))
            st.history.forEach { h ->
                addView(Ui.text(this@DetailActivity, "${Fmt.short(h.time)}  ${h.summary}", 13f,
                    if (h.ok) R.color.kk_text else R.color.kk_warn).apply { setPadding(0, Ui.dp(this@DetailActivity, 3), 0, Ui.dp(this@DetailActivity, 3)) })
            }
        })
    }

    private fun row(item: QuotaItem, second: Boolean): View {
        val v = LayoutInflater.from(this).inflate(R.layout.row_quota, null)
        v.findViewById<TextView>(R.id.label).text = item.label
        val value = v.findViewById<TextView>(R.id.value)
        value.text = item.displayValue() + if (item.total > 0 && item.hasRemaining) " / ${Bytes.format(item.total)}" else ""
        val f = item.fraction
        val bars = v.findViewById<View>(R.id.bars)
        val b1 = v.findViewById<ProgressBar>(R.id.bar1)
        val b2 = v.findViewById<ProgressBar>(R.id.bar2)
        val bw = v.findViewById<ProgressBar>(R.id.barw)
        val shown = when {
            f >= 0 && f < 0.1f -> bw
            f >= 0 || item.unlimited -> if (second) b2 else b1
            else -> null
        }
        if (shown == null) bars.visibility = View.GONE
        for (b in listOf(b1, b2, bw)) b.visibility = if (b === shown) View.VISIBLE else View.GONE
        shown?.progress = if (item.unlimited) 1000 else (f * 1000).toInt().coerceIn(if (f > 0f) 8 else 0, 1000)
        if (f >= 0 && f < 0.1f) value.setTextColor(getColor(R.color.kk_warn))
        return v
    }

    private fun askManual(subId: Int, current: Long) {
        val field = Ui.field(this, "contoh: 2.5 GB atau 800 MB", if (current >= 0) Bytes.format(current) else "").apply {
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val box = LinearLayout(this).apply {
            val p = Ui.dp(this@DetailActivity, 20)
            setPadding(p, Ui.dp(this@DetailActivity, 8), p, 0)
            addView(field)
        }
        AlertDialog.Builder(this)
            .setTitle("Sisa kuota saat ini")
            .setMessage("Isi dari aplikasi operator. KuotaKu akan menguranginya sesuai pemakaian data SIM ini.")
            .setView(box)
            .setPositiveButton("Simpan") { _, _ ->
                val b = parseSize(field.text.toString())
                if (b == null) Toast.makeText(this, "Format tidak dikenali", Toast.LENGTH_SHORT).show()
                else Store.setManualRemaining(this, subId, b)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun parseSize(s: String): Long? {
        val m = Regex("""(?i)(\d+(?:[.,]\d+)?)\s*(gb|mb|kb)?""").find(s.trim()) ?: return null
        val v = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val mult = when (m.groupValues[2].lowercase()) { "mb" -> Bytes.MB; "kb" -> Bytes.KB; else -> Bytes.GB }
        return (v * mult).toLong()
    }

    companion object {
        const val EXTRA_SLOT = "slot"
    }
}
