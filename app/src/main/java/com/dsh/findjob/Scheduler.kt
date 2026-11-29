package com.dsh.findjob

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object Scheduler {
    private const val NAME = "job-refresh"

    fun schedule(ctx: Context) {
        try {
            val req = PeriodicWorkRequestBuilder<RefreshWorker>(4, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        } catch (e: Exception) {}
    }

    fun cancel(ctx: Context) {
        try { WorkManager.getInstance(ctx).cancelUniqueWork(NAME) } catch (e: Exception) {}
    }
}
