package dev.oneapp.app.work

import android.content.Context
import android.util.Log
import androidx.room.RoomRawQuery
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.oneapp.app.AppGraph
import dev.oneapp.app.OneApp
import dev.oneapp.app.graph
import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Tables
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * The small jobs (N1.2, N1.3, N1.5): filing a note, reading a page, reading the words of a photo. Each is one unique work, one at a time,
 * kicked at start and whenever the table it reads changes. A kill loses nothing: a note still WAITING is filed by the next start.
 */
class SmallJobs(private val context: Context) {
    /** Notes the share sheet holds: not filed while they are in here, and filed once the sheet lets them go. */
    val held: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Notes whose filing broke. Left until the next start, so a note can't go round and round, asking the AI each time. */
    val broken: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun kickAll() {
        kickFile()
        kickPages()
        kickWords()
    }

    fun kickFile() = enqueue(FILE, FileWorker::class.java, Constraints.NONE)
    fun kickPages() = enqueue(PAGES, PagesWorker::class.java, NETWORK)
    fun kickWords() = enqueue(WORDS, WordsWorker::class.java, Constraints.NONE)

    /** The share sheet lets a held note go: it is filed now. */
    fun release(noteId: String) {
        held.remove(noteId)
        kickFile()
    }

    /**
     * The next page is due in [delayMs]. A wake-up puts the page work back in its queue then. It has its own name, so a page
     * saved meanwhile still starts at once: the page work is never held behind a wait.
     */
    fun pagesLater(delayMs: Long) {
        if (!WorkManager.isInitialized()) return
        val wake = OneTimeWorkRequest.Builder(PagesWakeWorker::class.java)
            .setInitialDelay(delayMs.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(PAGES_WAIT, ExistingWorkPolicy.REPLACE, wake)
    }

    /** Kicks the works when the tables they read change: a note, a page or a photo. */
    fun follow(changed: SharedFlow<Set<String>>, scope: CoroutineScope) {
        // Undispatched: it listens from this line on, not from whenever a thread gets to it.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            changed.collect { tables ->
                if (Tables.note.name in tables) kickFile()
                if (Tables.page.name in tables) kickPages()
                if (Tables.photo.name in tables) kickWords()
            }
        }
    }

    private fun enqueue(name: String, worker: Class<out ListenableWorker>, constraints: Constraints) {
        // The app sets WorkManager up before its own start; a test that doesn't has no queue, and nothing is queued.
        if (!WorkManager.isInitialized()) return
        val request = OneTimeWorkRequest.Builder(worker).setConstraints(constraints).build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    companion object {
        const val FILE = "file"
        const val PAGES = "pages"
        const val WORDS = "words"
        const val PAGES_WAIT = "pages-wait"
        private val NETWORK = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    }
}

/** Files every waiting note that isn't held (N1.3). A note that fails is logged by its id only, and the others are still filed. */
suspend fun fileWaiting(graph: AppGraph) {
    val waiting = graph.store.db.daoOf(Tables.note).many(RoomRawQuery("SELECT * FROM note WHERE filing = ? AND deletedAt IS NULL") {
        it.bindText(1, Filing.WAITING.name)
    })
    for (note in waiting) {
        if (note.id in graph.smallJobs.held || note.id in graph.smallJobs.broken) continue
        try {
            graph.fileJob.run(note.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.smallJobs.broken.add(note.id)
            Log.w(TAG, "Couldn't file note ${note.id}: ${e.javaClass.simpleName}")
        }
    }
}

/** A worker does nothing, and doesn't touch the graph, when an update failed: the database must not be opened then. */
private fun Context.updateFailed(): Boolean = (applicationContext as OneApp).updateFailed

class FileWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (applicationContext.updateFailed()) return Result.success()
        val graph = applicationContext.graph
        graph.jobs.job { fileWaiting(graph) }
        return Result.success()
    }
}

class PagesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (applicationContext.updateFailed()) return Result.success()
        val graph = applicationContext.graph
        try {
            val next = graph.jobs.job { graph.pageJob.run() }
            if (next != null) graph.smallJobs.pagesLater(next - graph.clock.now())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A page that breaks the reading is retried at the next change or start; the others are not held back by a retry.
            Log.w(TAG, "Couldn't read pages: ${e.javaClass.simpleName}")
        }
        return Result.success()
    }
}

class PagesWakeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (applicationContext.updateFailed()) return Result.success()
        applicationContext.graph.smallJobs.kickPages()
        return Result.success()
    }
}

class WordsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (applicationContext.updateFailed()) return Result.success()
        val graph = applicationContext.graph
        graph.jobs.job { graph.photoWords.readWaiting() }
        return Result.success()
    }
}

private const val TAG = "SmallJobs"
