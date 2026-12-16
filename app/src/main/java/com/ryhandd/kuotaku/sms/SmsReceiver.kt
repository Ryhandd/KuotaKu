package com.ryhandd.kuotaku.sms

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import android.telephony.SubscriptionManager
import com.ryhandd.kuotaku.core.Sims
import com.ryhandd.kuotaku.core.Store
import com.ryhandd.kuotaku.widget.Widgets

/**
 * Menangkap SMS info kuota dari operator (Tri mengirim paket & masa aktif lewat SMS).
 * Didaftarkan di manifest, jadi aplikasi tidak perlu berjalan terus.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (msgs.isEmpty()) return
        val sender = msgs[0].displayOriginatingAddress.orEmpty()
        val body = msgs.joinToString("") { it.displayMessageBody.orEmpty() }
        var subId = intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX",
            intent.getIntExtra("subscription", SubscriptionManager.INVALID_SUBSCRIPTION_ID))

        val sims = Sims.list(ctx)
        if (sims.none { it.subId == subId }) {
            subId = sims.singleOrNull()?.subId
                ?: sims.singleOrNull { Store.isAwaitingSms(ctx, it.subId) }?.subId
                ?: return
        }
        if (!accept(ctx, subId, sender, body)) return
        Store.applyResult(ctx, subId, listOf(body), "SMS", complete = false)
        Widgets.updateAll(ctx)
    }

    companion object {
        private val DATA = Regex("""(?i)\d+(?:[.,]\d+)?\s*(GB|MB)\b""")
        private val DATE = Regex("""\d{1,2}[/.-]\d{1,2}[/.-]\d{2,4}|\d{1,2}\s+[A-Za-z]{3,9}\s+\d{4}""")
        private val QUOTA = Regex("""(?i)kuota|quota|aktif|berlaku|expired|sisa|masa""")
        private val OFFER = Regex("""(?i)\b(beli|promo|diskon|dapatkan|hanya\s+rp|cuma|ketik|reg\s)""")

        /** Pengirim operator biasanya nama (alfanumerik) atau nomor pendek. */
        private fun isOperatorSender(sender: String): Boolean {
            val digits = sender.filter { it.isDigit() }
            return sender.any { it.isLetter() } || digits.length in 1..6
        }

        fun looksLikeQuota(body: String) =
            DATA.containsMatchIn(body) && DATE.containsMatchIn(body) && QUOTA.containsMatchIn(body)

        fun accept(ctx: Context, subId: Int, sender: String, body: String): Boolean {
            if (!isOperatorSender(sender) || !looksLikeQuota(body)) return false
            // Di luar jendela cek, tolak SMS yang lebih mirip iklan.
            return Store.isAwaitingSms(ctx, subId) || !OFFER.containsMatchIn(body)
        }

        /** Ambil SMS kuota terbaru dari kotak masuk saat pertama dibuka. */
        fun scanInbox(ctx: Context) {
            if (ctx.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return
            val sims = Sims.list(ctx)
            if (sims.isEmpty()) return
            val since = System.currentTimeMillis() - 45L * 24 * 3600 * 1000
            val found = HashMap<Int, Pair<Long, String>>()
            try {
                ctx.contentResolver.query(
                    Uri.parse("content://sms/inbox"), null, "date > ?", arrayOf(since.toString()), "date DESC"
                )?.use { c ->
                    val iAddr = c.getColumnIndex("address")
                    val iBody = c.getColumnIndex("body")
                    val iDate = c.getColumnIndex("date")
                    val iSub = c.getColumnIndex("sub_id").takeIf { it >= 0 } ?: c.getColumnIndex("subscription_id")
                    var n = 0
                    while (c.moveToNext() && n++ < 400 && found.size < sims.size) {
                        val body = c.getString(iBody) ?: continue
                        val addr = c.getString(iAddr).orEmpty()
                        if (!isOperatorSender(addr) || !looksLikeQuota(body) || OFFER.containsMatchIn(body)) continue
                        val sub = if (iSub >= 0) c.getInt(iSub) else sims.singleOrNull()?.subId ?: continue
                        if (sims.none { it.subId == sub } || found.containsKey(sub)) continue
                        found[sub] = c.getLong(iDate) to body
                    }
                }
            } catch (_: Exception) {
                return
            }
            for ((sub, v) in found) {
                val st = Store.state(ctx, sub)
                if (st.lastCheck < v.first) Store.applyResult(ctx, sub, listOf(v.second), "SMS", complete = false)
            }
        }
    }
}
