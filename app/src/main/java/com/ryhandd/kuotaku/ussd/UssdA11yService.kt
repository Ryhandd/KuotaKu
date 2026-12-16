package com.ryhandd.kuotaku.ussd

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * "Mode menu": membaca dialog USSD sistem dan membalas menu secara otomatis.
 *
 * Layanan ini hanya bertindak selama ada sesi yang dimulai KuotaKu (maks. 45 detik setelah dial).
 * Di luar sesi, semua event diabaikan.
 */
class UssdA11yService : AccessibilityService() {

    private class Session(
        val steps: ArrayDeque<String>,
        val deadline: Long,
        val onDone: (List<String>, Boolean) -> Unit,
    ) {
        val pages = mutableListOf<String>()
        var lastText: String? = null
        var done = false
    }

    companion object {
        private var session: Session? = null
        private val main = Handler(Looper.getMainLooper())
        private val PROGRESS = Regex("""(?i)running|berjalan|menjalankan|sedang|loading|memproses|processing""")
        private val POSITIVE = Regex("""(?i)^(send|kirim|balas|reply|jawab|ok|oke|yes|ya)$""")
        private val PHONE_PKG = Regex("""(?i)phone|telephony|telecom|ussd|stk|dialer|incallui""")
        private val LAUNCHER_PKG = Regex("""(?i)launcher|systemui|home""")
        private val NEGATIVE =Regex("""(?i)^(cancel|batal|batalkan|tutup|close|dismiss|ok|oke)$""")

        fun isEnabled(ctx: Context): Boolean {
            val cn = ComponentName(ctx, UssdA11yService::class.java)
            val names = setOf(cn.flattenToString().lowercase(), cn.flattenToShortString().lowercase())
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.trim().lowercase() in names }
        }

        fun start(steps: List<String>, timeoutMs: Long, onDone: (List<String>, Boolean) -> Unit) {
            val s = Session(ArrayDeque(steps), System.currentTimeMillis() + timeoutMs, onDone)
            session = s
            main.postDelayed({ if (session === s) finish(s, false) }, timeoutMs)
        }

        fun cancel() { session = null }

        private fun finish(s: Session, complete: Boolean) {
            if (s.done) return
            s.done = true
            if (session === s) session = null
            s.onDone(s.pages.toList(), complete)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val s = session ?: return
        if (s.done) return
        if (System.currentTimeMillis() > s.deadline) { finish(s, false); return }
        // Beri waktu dialog selesai digambar sebelum dibaca.
        main.removeCallbacksAndMessages(TOKEN)
        main.postAtTime({ handle(s) }, TOKEN, android.os.SystemClock.uptimeMillis() + 250)
    }

    private object TOKEN

    private fun handle(s: Session) {
        if (s.done || session !== s) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg == packageName) return
        // Hanya dialog milik telepon/USSD; jangan pernah membaca atau menekan apa pun di aplikasi lain.
        val phoneish = PHONE_PKG.containsMatchIn(pkg)
        val hasDialogMessage = root.findAccessibilityNodeInfosByViewId("android:id/message").isNotEmpty()
        if (!phoneish && !hasDialogMessage) return
        if (!phoneish && LAUNCHER_PKG.containsMatchIn(pkg)) return
        val message = findMessage(root, phoneish) ?: return
        if (PROGRESS.containsMatchIn(message) && message.length < 60) return
        if (message == s.lastText) return
        s.lastText = message
        s.pages += message

        val input = findFirst(root) { it.isEditable || it.className?.toString()?.endsWith("EditText") == true }
        val buttons = collect(root) { n ->
            n.isClickable && !n.text.isNullOrBlank() &&
                (n.className?.toString()?.endsWith("Button") == true || n.viewIdResourceName?.contains("button") == true)
        }
        val positive = root.findAccessibilityNodeInfosByViewId("android:id/button1").firstOrNull()
            ?: buttons.firstOrNull { POSITIVE.matches(it.text.toString().trim()) && !NEGATIVE.matches(it.text.toString().trim()) }
        val negative = root.findAccessibilityNodeInfosByViewId("android:id/button2").firstOrNull()
            ?: buttons.firstOrNull { NEGATIVE.matches(it.text.toString().trim()) }

        val step = s.steps.firstOrNull()
        if (step != null && input != null && positive != null) {
            s.steps.removeFirst()
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, step)
            }
            input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            main.postDelayed({ positive.performAction(AccessibilityNodeInfo.ACTION_CLICK) }, 200)
            return
        }

        // Halaman terakhir: tutup dialog.
        val close = if (input != null) negative ?: positive else positive ?: negative
        close?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        finish(s, s.steps.isEmpty())
    }

    private fun findMessage(root: AccessibilityNodeInfo, phoneish: Boolean): String? {
        root.findAccessibilityNodeInfosByViewId("android:id/message").firstOrNull()?.text?.toString()
            ?.takeIf { it.isNotBlank() }?.let { return it }
        if (!phoneish) return null
        // Cadangan (hanya di jendela telepon): teks non-tombol terpanjang.
        return collect(root) { n ->
            !n.text.isNullOrBlank() && !n.isClickable && !n.isEditable &&
                n.className?.toString()?.endsWith("TextView") == true
        }.map { it.text.toString() }.maxByOrNull { it.length }?.takeIf { it.length >= 12 }
    }

    private fun findFirst(root: AccessibilityNodeInfo, pred: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? =
        collect(root, pred).firstOrNull()

    private fun collect(root: AccessibilityNodeInfo, pred: (AccessibilityNodeInfo) -> Boolean): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var guard = 0
        while (stack.isNotEmpty() && guard++ < 400) {
            val n = stack.removeLast()
            if (pred(n)) out += n
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
        }
        return out
    }

    override fun onInterrupt() {}
}
