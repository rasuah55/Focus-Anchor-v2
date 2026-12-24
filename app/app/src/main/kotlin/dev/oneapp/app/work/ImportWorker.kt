package dev.oneapp.app.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.oneapp.app.AppGraph
import dev.oneapp.app.OneApp
import dev.oneapp.app.graph
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.work.Importer
import dev.oneapp.data.work.Report
import dev.oneapp.data.work.SavedPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The import of FocusAnchor's backup and Google Keep's zips (N4.1), from the picked files to the report. Where it stands is kept
 * in files/import/, so it goes on after the screen is left or the app is killed: the copies are in anchor/ and zip/, "todo" says
 * a run is due, "report" holds what the last one brought and "stopped" that one couldn't finish.
 */
class Imports(private val graph: AppGraph) {
    /** Counts up whenever something in the folder changed. */
    val changes = MutableStateFlow(0)
    val dir = File(graph.context.filesDir, "import")
    private val anchorDir = File(dir, "anchor")
    private val zipDir = File(dir, "zip")
    private val todo = File(dir, "todo")
    private val reportFile = File(dir, "report")
    private val stopped = File(dir, "stopped")
    private val one = Mutex()

    fun anchor(): File? = anchorDir.listFiles()?.firstOrNull()

    /** The Takeout zips, in the order they were picked. */
    fun zips(): List<File> = zipDir.listFiles().orEmpty().sortedBy { it.name.toIntOrNull() ?: 0 }.flatMap { it.listFiles().orEmpty().toList() }

    val running: Boolean get() = todo.exists()
    val couldNotFinish: Boolean get() = stopped.exists()

    fun report(): Report? = reportFile.takeIf { it.exists() }
        ?.let { runCatching { Json.decodeFromString(Report.serializer(), it.readText()) }.getOrNull() }

    /** Takes a copied file in as FocusAnchor's (it replaces an earlier one) or as one more zip. */
    fun take(copy: File, name: String, isAnchor: Boolean) {
        val safe = name.substringAfterLast('/').substringAfterLast('\\').takeLast(NAME).takeUnless { it.isBlank() || it == "." || it == ".." } ?: "file"
        val into = if (isAnchor) {
            anchorDir.deleteRecursively()
            anchorDir
        } else {
            File(zipDir, "${(zipDir.list().orEmpty().mapNotNull { it.toIntOrNull() }.maxOrNull() ?: 0) + 1}")
        }
        into.mkdirs()
        if (!copy.renameTo(File(into, safe))) {
            copy.copyTo(File(into, safe), overwrite = true)
            copy.delete()
        }
        reportFile.delete()
        changes.update { it + 1 }
    }

    /** Puts a run in the queue. [withProjects]: after my yes, projects, tasks and time come too. */
    fun start(withProjects: Boolean) {
        dir.mkdirs()
        reportFile.delete()
        stopped.delete()
        todo.writeText(if (withProjects) PROJECTS else "")
        changes.update { it + 1 }
        queue()
    }

    /** After a run that couldn't finish: the same again. */
    fun again() = start(stopped.takeIf { it.exists() }?.readText() == PROJECTS)

    /** Also asked for when the screen opens on a run that is due: asking twice does nothing twice. */
    fun queue() {
        // A test that sets up no WorkManager calls work() itself.
        if (!WorkManager.isInitialized()) return
        val request = OneTimeWorkRequest.Builder(ImportWorker::class.java).build()
        WorkManager.getInstance(graph.context).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** "Leave them": the notes are in, projects and tasks stay out. */
    fun leaveRest() {
        dropCopies()
        changes.update { it + 1 }
    }

    /** Done with it, or cancelled: nothing of the picked files stays. */
    fun clear() {
        dir.deleteRecursively()
        changes.update { it + 1 }
    }

    /** Does the run that is due. False = a restore stopped it; it is to be run again. */
    suspend fun work(): Boolean = one.withLock {
        if (!todo.exists()) return true
        val mode = todo.readText()
        try {
            val report = graph.jobs.job {
                Importer(graph.store, graph.status, ::keepPhoto).run(anchor(), zips(), withProjects = mode == PROJECTS)
            } ?: return false
            reportFile.writeText(Json.encodeToString(Report.serializer(), report))
            // The copies are only needed again for a yes.
            if (report.projects + report.tasks == 0) dropCopies()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            stop(mode, e)
        } catch (e: OutOfMemoryError) {
            stop(mode, e)
        }
        todo.delete()
        changes.update { it + 1 }
        true
    }

    private fun stop(mode: String, why: Throwable) {
        Log.w("Import", "Couldn't finish: ${why.javaClass.simpleName}")
        stopped.writeText(mode)
    }

    private fun dropCopies() {
        anchorDir.deleteRecursively()
        zipDir.deleteRecursively()
    }

    private suspend fun keepPhoto(bytes: ByteArray): SavedPhoto? = try {
        graph.photoFiles.keep(bytes.inputStream()).let { SavedPhoto(it.sha, it.ext, it.width, it.height, it.bytes) }
    } catch (e: CantDo) {
        null
    }

    private companion object {
        const val WORK = "import"
        const val PROJECTS = "projects"
        const val NAME = 100
    }
}

class ImportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if ((applicationContext as OneApp).updateFailed) return Result.success()
        return if (applicationContext.graph.imports.work()) Result.success() else Result.retry()
    }
}
