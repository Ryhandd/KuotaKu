package com.ryhandd.kuotaku.job

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.ryhandd.kuotaku.core.Store
import com.ryhandd.kuotaku.core.Usage
import com.ryhandd.kuotaku.ussd.UssdRunner
import com.ryhandd.kuotaku.widget.Widgets

/**
 * Cek kuota berkala lewat JobScheduler bawaan sistem (setara WorkManager, tapi tanpa
 * library tambahan sehingga APK tetap kecil). Tidak ada service yang berjalan terus.
 */
class RefreshJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Usage.tick(this)
        UssdRunner.checkAll(this, interactive = false) {
            Widgets.updateAll(this)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val JOB_ID = 4201

        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            val hours = Store.intervalHours(ctx)
            if (hours <= 0) { js.cancel(JOB_ID); return }
            val interval = hours * 3_600_000L
            val existing = js.getPendingJob(JOB_ID)
            if (existing != null && existing.intervalMillis == interval) return
            val info = JobInfo.Builder(JOB_ID, ComponentName(ctx, RefreshJob::class.java))
                .setPeriodic(interval, 15 * 60_000L)
                .setPersisted(true)
                .build()
            try { js.schedule(info) } catch (_: Exception) {}
        }
    }
}
