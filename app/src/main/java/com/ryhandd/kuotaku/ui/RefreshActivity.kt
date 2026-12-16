package com.ryhandd.kuotaku.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import com.ryhandd.kuotaku.core.Sims
import com.ryhandd.kuotaku.ussd.UssdRunner

/**
 * Trampolin tak terlihat untuk tombol segarkan di widget. Karena dipicu dari activity di depan,
 * dial USSD untuk Mode menu tidak diblokir aturan "start activity dari latar" Android 10+.
 */
class RefreshActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ok = listOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)
            .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (!ok) {
            startActivity(Intent(this, MainActivity::class.java))
            finish(); return
        }
        val slot = intent.getIntExtra(EXTRA_SLOT, -1)
        val sim = if (slot >= 0) Sims.bySlot(this, slot) else null
        if (sim != null) {
            Toast.makeText(this, "Mengecek kuota ${sim.slotLabel}…", Toast.LENGTH_SHORT).show()
            UssdRunner.check(applicationContext, sim, interactive = true)
        } else {
            Toast.makeText(this, "Mengecek kuota…", Toast.LENGTH_SHORT).show()
            UssdRunner.checkAll(applicationContext, interactive = true)
        }
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_SLOT = "slot"
    }
}
