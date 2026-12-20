package com.celander.app.task.google

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Background runs of the Google Tasks sync; each run covers every connected account. */
interface TaskSyncScheduler {
    /**
     * Runs the sync once after [delayMillis] when online. A run already waiting is kept, so a burst of
     * local changes leads to a single upload.
     */
    fun requestSoon(delayMillis: Long)

    /** Runs the sync again after [delayMillis], also when called from within a running sync. */
    fun requestFollowUp(delayMillis: Long)

    /** Sends what is waiting right away, deletes without their undo window: the app left the screen. */
    fun requestOnLeaving()

    /** The sync every [PERIODIC_MINUTES] minutes (the calendars' rhythm) while at least one account is connected. */
    fun schedulePeriodic()

    fun cancelAll()

    companion object {
        /** Longer than the 8 s undo snackbar, so an undone change is never sent. */
        const val LOCAL_CHANGE_DELAY = 10_000L
        const val PERIODIC_MINUTES = 15L
    }
}

@Singleton
class WorkManagerTaskSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : TaskSyncScheduler {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    override fun requestSoon(delayMillis: Long) = enqueue(delayMillis, ExistingWorkPolicy.KEEP)

    // KEEP would drop a request made while the sync is running; appending runs it afterwards.
    override fun requestFollowUp(delayMillis: Long) = enqueue(delayMillis, ExistingWorkPolicy.APPEND_OR_REPLACE)

    // Its own work: it must not wait for the delayed one. Syncs never overlap (see GoogleTasksSync).
    override fun requestOnLeaving() {
        val request = OneTimeWorkRequestBuilder<GoogleTasksSyncWorker>()
            .setConstraints(online)
            .setInputData(workDataOf(GoogleTasksSyncWorker.LEAVING to true))
            .build()
        workManager.enqueueUniqueWork(LEAVING, ExistingWorkPolicy.KEEP, request)
    }

    private fun enqueue(delayMillis: Long, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<GoogleTasksSyncWorker>()
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .setInitialDelay(delayMillis.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(ONE_TIME, policy, request)
    }

    override fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<GoogleTasksSyncWorker>(TaskSyncScheduler.PERIODIC_MINUTES, TimeUnit.MINUTES)
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    override fun cancelAll() {
        workManager.cancelUniqueWork(ONE_TIME)
        workManager.cancelUniqueWork(LEAVING)
        workManager.cancelUniqueWork(PERIODIC)
    }

    companion object {
        const val ONE_TIME = "google-tasks-sync"
        const val LEAVING = "google-tasks-leaving"
        const val PERIODIC = "google-tasks-periodic"
        private const val BACKOFF_SECONDS = 30L
    }
}
