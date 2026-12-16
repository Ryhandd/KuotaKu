package com.ryhandd.kuotaku.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.ryhandd.kuotaku.core.Store
import com.ryhandd.kuotaku.core.Usage
import com.ryhandd.kuotaku.job.RefreshJob

/** Satu kelas dasar untuk tiga ukuran widget; semuanya responsif dan bisa di-resize. */
open class KuotaWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Usage.tick(ctx)
        ids.forEach { Widgets.update(ctx, mgr, it) }
        Widgets.scheduleTick(ctx)
        RefreshJob.schedule(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        Widgets.update(ctx, mgr, id)
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        ids.forEach { Store.deleteWidget(ctx, it) }
    }

    override fun onEnabled(ctx: Context) {
        RefreshJob.schedule(ctx)
    }
}

class KuotaWidgetLarge : KuotaWidget()
class KuotaWidgetLine : KuotaWidget()
class KuotaWidgetSmall : KuotaWidget()

/** Alarm pergantian hari hitung mundur, boot, dan perubahan jam/zona waktu. */
class TickReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> RefreshJob.schedule(ctx)
        }
        Usage.tick(ctx)
        Widgets.updateAll(ctx)
    }

    companion object {
        const val ACTION_TICK = "com.ryhandd.kuotaku.TICK"
    }
}
