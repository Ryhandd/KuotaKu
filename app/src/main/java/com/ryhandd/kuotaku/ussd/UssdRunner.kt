package com.ryhandd.kuotaku.ussd

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import com.ryhandd.kuotaku.core.SimInfo
import com.ryhandd.kuotaku.core.Sims
import com.ryhandd.kuotaku.core.Store
import com.ryhandd.kuotaku.core.Usage
import com.ryhandd.kuotaku.widget.Widgets

/**
 * Menjalankan cek kuota untuk satu SIM.
 *
 * - Kode tanpa langkah menu: `TelephonyManager.sendUssdRequest` (tanpa dialog, bisa di latar).
 * - Kode dengan langkah menu (Smartfren: *995# lalu 1): kalau Mode menu (Aksesibilitas) aktif dan
 *   cek dipicu pengguna, nomor USSD di-dial biasa lalu [UssdA11yService] membaca dan membalas dialognya.
 *   Kalau tidak, hanya halaman pertama yang dibaca dan data lama dipertahankan.
 * - Operator yang membalas lewat SMS (Tri) ditangkap [com.ryhandd.kuotaku.sms.SmsReceiver] selama 3 menit.
 */
object UssdRunner {
    private const val TIMEOUT_MS = 45_000L
    private const val SMS_WINDOW_MS = 3 * 60_000L
    private val main = Handler(Looper.getMainLooper())
    private val running = mutableSetOf<Int>()

    fun isRunning(subId: Int) = synchronized(running) { subId in running }

    fun canCall(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

    fun checkAll(ctx: Context, interactive: Boolean, done: (() -> Unit)? = null) {
        val sims = Sims.list(ctx).filter { Store.config(ctx, it).let { c -> c.enabled && c.code.isNotBlank() } }
        if (sims.isEmpty()) { done?.invoke(); return }
        // Satu per satu: modem dual SIM biasanya hanya melayani satu sesi USSD.
        fun next(i: Int) {
            if (i >= sims.size) { done?.invoke(); return }
            check(ctx, sims[i], interactive) { main.postDelayed({ next(i + 1) }, 1500) }
        }
        next(0)
    }

    fun check(ctx: Context, sim: SimInfo, interactive: Boolean, done: ((Boolean) -> Unit)? = null) {
        val app = ctx.applicationContext
        val cfg = Store.config(app, sim)
        if (cfg.code.isBlank()) { done?.invoke(false); return }
        if (!canCall(app)) {
            Store.setError(app, sim.subId, "Izin telepon belum diberikan")
            done?.invoke(false); return
        }
        synchronized(running) {
            if (sim.subId in running) { done?.invoke(false); return }
            running += sim.subId
        }
        Usage.tick(app)
        Store.awaitSms(app, sim.subId, System.currentTimeMillis() + SMS_WINDOW_MS)
        Widgets.updateAll(app)

        val finish: (Boolean) -> Unit = { ok ->
            synchronized(running) { running -= sim.subId }
            Widgets.updateAll(app)
            done?.invoke(ok)
        }

        val useMenu = cfg.steps.isNotEmpty() && interactive && UssdA11yService.isEnabled(app)
        if (useMenu && dialWithMenu(app, sim, cfg.code, cfg.steps, finish)) return
        sendSingle(app, sim, cfg.code, complete = cfg.steps.isEmpty(), finish = finish)
    }

    @SuppressLint("MissingPermission")
    private fun sendSingle(ctx: Context, sim: SimInfo, code: String, complete: Boolean, finish: (Boolean) -> Unit) {
        var finished = false
        val once = { ok: Boolean -> if (!finished) { finished = true; finish(ok) } }
        val tm = ctx.getSystemService(TelephonyManager::class.java).createForSubscriptionId(sim.subId)
        val timeout = Runnable {
            Store.setError(ctx, sim.subId, "USSD tidak merespons, coba lagi")
            once(false)
        }
        main.postDelayed(timeout, TIMEOUT_MS)
        try {
            tm.sendUssdRequest(code, object : TelephonyManager.UssdResponseCallback() {
                override fun onReceiveUssdResponse(t: TelephonyManager, request: String, response: CharSequence) {
                    main.removeCallbacks(timeout)
                    Store.applyResult(ctx, sim.subId, listOf(response.toString()), "USSD", complete)
                    once(true)
                }

                override fun onReceiveUssdResponseFailed(t: TelephonyManager, request: String, failureCode: Int) {
                    main.removeCallbacks(timeout)
                    // Sebagian operator tetap mengirim SMS walau USSD "gagal"; jendela SMS tetap terbuka.
                    Store.setError(ctx, sim.subId, "USSD tidak merespons (kode $failureCode), coba lagi")
                    once(false)
                }
            }, main)
        } catch (e: Exception) {
            main.removeCallbacks(timeout)
            Store.setError(ctx, sim.subId, "USSD gagal: ${e.message ?: e.javaClass.simpleName}")
            once(false)
        }
    }

    @SuppressLint("MissingPermission")
    private fun dialWithMenu(ctx: Context, sim: SimInfo, code: String, steps: List<String>, finish: (Boolean) -> Unit): Boolean {
        val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", code, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        phoneAccount(ctx, sim)?.let { intent.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        // Ekstra tidak resmi yang dibaca dialer sebagian vendor.
        for (k in listOf("com.android.phone.extra.slot", "slot", "simSlot", "slot_id", "simSlotIndex", "subscription")) {
            intent.putExtra(k, if (k == "subscription") sim.subId else sim.slot)
        }

        UssdA11yService.start(steps, TIMEOUT_MS) { pages, complete ->
            main.post {
                if (pages.isEmpty()) {
                    Store.setError(ctx, sim.subId, "Dialog USSD tidak terbaca, coba lagi")
                    finish(false)
                } else {
                    Store.applyResult(ctx, sim.subId, pages, "USSD", complete)
                    finish(true)
                }
            }
        }
        return try {
            ctx.startActivity(intent)
            true
        } catch (e: Exception) {
            UssdA11yService.cancel()
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun phoneAccount(ctx: Context, sim: SimInfo): PhoneAccountHandle? = try {
        val tc = ctx.getSystemService(TelecomManager::class.java)
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val accounts = tc.callCapablePhoneAccounts
        accounts.firstOrNull { h ->
            if (Build.VERSION.SDK_INT >= 30) tm.getSubscriptionId(h) == sim.subId
            else h.id == sim.subId.toString()
        } ?: accounts.getOrNull(sim.slot)
    } catch (_: Exception) {
        null
    }
}
