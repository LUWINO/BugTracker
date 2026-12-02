package com.example.bugtracker.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.bugtracker.BugTrackerApp
import java.util.concurrent.TimeUnit

/**
 * Runs IssueRepository.sync() in the background. WorkManager persists the request,
 * so a sync that fails, or is interrupted because the app is closed or the device
 * restarts, is retried automatically with exponential backoff.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repository = (applicationContext as BugTrackerApp).container.repository
        val report = repository.sync()
        return when {
            report.isSuccess -> Result.success()
            report.shouldRetry && runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.failure(workDataOf(KEY_ERROR to report.firstMessage))
        }
    }

    companion object {
        const val UNIQUE_NAME = "issue-sync"
        const val PERIODIC_NAME = "issue-sync-periodic"
        const val KEY_ERROR = "error"
        const val MAX_ATTEMPTS = 5

        private val onlineOnly = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        /** Called after every local change and from the "Sync now" button. */
        fun enqueue(workManager: WorkManager) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(onlineOnly) // waits until the device is back online
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            // APPEND_OR_REPLACE: a change made while a sync is running gets its own
            // follow-up sync instead of being dropped, and jobs never run in parallel.
            workManager.enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        /** Pulls changes from teammates even when this user edits nothing. */
        fun schedulePeriodic(workManager: WorkManager) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(onlineOnly)
                .build()
            workManager.enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
