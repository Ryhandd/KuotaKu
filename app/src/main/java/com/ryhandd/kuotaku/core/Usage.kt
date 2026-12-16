package com.ryhandd.kuotaku.core

import android.app.AppOpsManager
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Process
import android.telephony.SubscriptionManager

/**
 * Estimasi pemakaian data seluler di sela cek USSD.
 *
 * Penghitung `TrafficStats` (tanpa izin) dibaca tiap kali aplikasi/widget/job berjalan, lalu selisihnya
 * dibebankan ke SIM data yang aktif saat itu. Kalau penghitung ter-reset (HP restart) dan izin
 * Usage Access diberikan, celahnya diisi dari `NetworkStatsManager`.
 */
object Usage {
    private const val K_TOTAL = "usage_total"
    private const val K_AT = "usage_at"

    fun hasAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    @Synchronized
    fun tick(ctx: Context) {
        val now = System.currentTimeMillis()
        val cur = mobileBytes()
        if (cur < 0) return
        val last = Store.getLong(ctx, K_TOTAL, -1)
        val lastAt = Store.getLong(ctx, K_AT, 0)
        Store.putLong(ctx, K_TOTAL, cur)
        Store.putLong(ctx, K_AT, now)
        if (last < 0) return

        val delta = if (cur >= last) cur - last else gapFromStats(ctx, lastAt, now) ?: cur
        if (delta <= 0) return
        val dataSub = SubscriptionManager.getDefaultDataSubscriptionId()
        if (dataSub == SubscriptionManager.INVALID_SUBSCRIPTION_ID) return
        Store.addUsage(ctx, dataSub, delta)
    }

    private fun mobileBytes(): Long {
        val rx = TrafficStats.getMobileRxBytes()
        val tx = TrafficStats.getMobileTxBytes()
        if (rx == TrafficStats.UNSUPPORTED.toLong() || tx == TrafficStats.UNSUPPORTED.toLong()) return -1
        return rx + tx
    }

    private fun gapFromStats(ctx: Context, from: Long, to: Long): Long? {
        if (!hasAccess(ctx) || from <= 0) return null
        return try {
            val nsm = ctx.getSystemService(NetworkStatsManager::class.java)
            @Suppress("DEPRECATION")
            val b = nsm.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, null, from, to)
            b.rxBytes + b.txBytes
        } catch (_: Exception) {
            null
        }
    }
}
