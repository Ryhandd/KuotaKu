package com.ryhandd.kuotaku.core

import android.content.Context
import com.ryhandd.kuotaku.ussd.UssdA11yService
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Setup sekali klik untuk HP yang sudah di-root: memberi izin, mengecualikan dari optimasi
 * baterai, dan menyalakan Mode menu (Aksesibilitas). Hanya jalan saat pengguna menekan tombolnya.
 */
object Root {
    fun available(): Boolean = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/adb/ksu/bin/su", "/data/adb/ap/bin/su")
        .any { File(it).exists() } || System.getenv("PATH").orEmpty().split(':').any { File(it, "su").exists() }

    /** @return (berhasil, keluaran) */
    fun setup(ctx: Context): Pair<Boolean, String> {
        val pkg = ctx.packageName
        val svc = "$pkg/${UssdA11yService::class.java.name}"
        val perms = listOf(
            "CALL_PHONE", "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "RECEIVE_SMS", "READ_SMS",
        )
        val script = buildString {
            perms.forEach { appendLine("pm grant $pkg android.permission.$it 2>/dev/null") }
            appendLine("appops set $pkg GET_USAGE_STATS allow")
            appendLine("appops set $pkg SCHEDULE_EXACT_ALARM allow 2>/dev/null")
            appendLine("cmd appops set $pkg RUN_IN_BACKGROUND allow 2>/dev/null")
            appendLine("cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow 2>/dev/null")
            appendLine("dumpsys deviceidle whitelist +$pkg >/dev/null")
            appendLine("cur=\$(settings get secure enabled_accessibility_services)")
            appendLine("case \"\$cur\" in *$svc*) ;; null|'') settings put secure enabled_accessibility_services $svc ;; *) settings put secure enabled_accessibility_services \"\$cur:$svc\" ;; esac")
            appendLine("settings put secure accessibility_enabled 1")
            appendLine("echo selesai")
        }
        return try {
            val p = ProcessBuilder("su").redirectErrorStream(true).start()
            p.outputStream.bufferedWriter().use { it.write(script); it.write("exit\n") }
            val out = p.inputStream.bufferedReader().readText()
            val finished = p.waitFor(20, TimeUnit.SECONDS)
            (finished && p.exitValue() == 0 && out.contains("selesai")) to out.trim()
        } catch (e: Exception) {
            false to (e.message ?: "su tidak tersedia")
        }
    }
}
