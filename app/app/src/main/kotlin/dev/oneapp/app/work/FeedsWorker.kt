package dev.oneapp.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.oneapp.app.OneApp
import java.util.concurrent.TimeUnit

/** Every two hours, with a connection: makes up a missed night, or else the two-hourly steps (R1.1). */
class FeedsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as OneApp
        if (app.updateFailed) return Result.success()
        val graph = app.graph
        // The night reads the same things and more; a feeds run beside it would only make it wait.
        if (graph.nightStarter.startIfDue()) return Result.success()
        graph.searchDesk.newRun()
        graph.jobs.job { graph.feeds.run(conditions(graph)) }
        return Result.success()
    }

    companion object {
        const val WORK = "feeds"

        /** Queued at the app's start. One that is queued already keeps its time. */
        fun schedule(context: Context) {
            // The app sets WorkManager up before its own start; a test that doesn't has no queue, and nothing is queued.
            if (!WorkManager.isInitialized()) return
            val request = PeriodicWorkRequest.Builder(FeedsWorker::class.java, 2, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
