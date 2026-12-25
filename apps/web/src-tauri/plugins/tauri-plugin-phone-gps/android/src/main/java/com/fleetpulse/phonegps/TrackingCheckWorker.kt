package com.fleetpulse.phonegps

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Android can end the app while it tracks, and some phones do not start it again: the driver must know (FTW-273). */
class TrackingCheckWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val session = TrackingState(applicationContext).load()
        if (session == null) {
            WorkManager.getInstance(applicationContext).cancelUniqueWork(WORK_NAME)
        } else {
            TrackingNotification.showInterrupted(applicationContext, session.plate)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "phone-gps-check"
        /** The shortest time that Android accepts. */
        private const val MINUTES = 15L

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<TrackingCheckWorker>(MINUTES, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
