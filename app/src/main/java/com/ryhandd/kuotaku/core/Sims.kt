package com.ryhandd.kuotaku.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager

/** SIM aktif di perangkat. [slot] dimulai dari 0 (SIM 1). */
data class SimInfo(
    val subId: Int,
    val slot: Int,
    val carrier: String,
    val mccMnc: String?,
    val number: String?,
) {
    val slotLabel get() = "SIM ${slot + 1}"
}

object Sims {
    fun hasPhonePermission(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun list(ctx: Context): List<SimInfo> {
        if (!hasPhonePermission(ctx)) return emptyList()
        val sm = ctx.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        val subs: List<SubscriptionInfo> = try {
            sm.activeSubscriptionInfoList.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
        return subs.map { s ->
            SimInfo(
                subId = s.subscriptionId,
                slot = s.simSlotIndex,
                carrier = (s.carrierName?.toString()?.takeIf { it.isNotBlank() }
                    ?: s.displayName?.toString()).orEmpty(),
                mccMnc = mccMnc(s),
                number = number(ctx, sm, s),
            )
        }.sortedBy { it.slot }
    }

    fun bySlot(ctx: Context, slot: Int) = list(ctx).firstOrNull { it.slot == slot }
    fun bySub(ctx: Context, subId: Int) = list(ctx).firstOrNull { it.subId == subId }

    @Suppress("DEPRECATION")
    private fun mccMnc(s: SubscriptionInfo): String? =
        if (Build.VERSION.SDK_INT >= 29) {
            val mcc = s.mccString; val mnc = s.mncString
            if (mcc != null && mnc != null) mcc + mnc else null
        } else if (s.mcc > 0) {
            "%03d%02d".format(s.mcc, s.mnc)
        } else null

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun number(ctx: Context, sm: SubscriptionManager, s: SubscriptionInfo): String? = try {
        val n = if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS) == PackageManager.PERMISSION_GRANTED
        ) sm.getPhoneNumber(s.subscriptionId) else s.number
        n?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }

    /** 089612341234 -> 0896••••1234 */
    fun mask(number: String?): String {
        if (number.isNullOrBlank()) return ""
        var n = number.filter { it.isDigit() || it == '+' }
        if (n.startsWith("+62")) n = "0" + n.substring(3) else if (n.startsWith("62")) n = "0" + n.substring(2)
        return if (n.length <= 8) n else n.take(4) + "••••" + n.takeLast(4)
    }
}
