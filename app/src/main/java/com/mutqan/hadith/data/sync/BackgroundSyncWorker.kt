package com.mutqan.hadith.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mutqan.hadith.MutqanApplication
import java.util.concurrent.TimeUnit

/**
 * Keeps the learner's progress in step with their account while the app is closed: once about every twelve hours, when
 * there is a network and someone is signed in. The same code as when the app opens, so there is one way to sync, not two.
 */
class BackgroundSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as MutqanApplication).container
        // A failed run is tried again later by WorkManager, with a growing wait.
        return if (container.progressSyncer.syncAndAwait()) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "background-sync"

        /** Plans the periodic run; asking again while one is planned changes nothing. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BackgroundSyncWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
