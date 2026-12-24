package dev.oneapp.app.ui.restore

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.phone.BackupFolder
import dev.oneapp.core.sync.ZipIn
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.work.Restore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/** note = which it is after a restore that was cut off. copy = what was found, in a sentence. done = the copy is back, and this is what it couldn't give. problem = why it didn't work. */
data class RestoreState(
    val copy: String? = null,
    val note: String? = null,
    val asking: Boolean = false,
    val working: Boolean = false,
    val done: List<String>? = null,
    val problem: String? = null,
)

sealed interface RestoreEvent {
    data class Folder(val uri: Uri) : RestoreEvent
    data class Zip(val uri: Uri) : RestoreEvent
    data object BringBack : RestoreEvent
    data object Cancel : RestoreEvent
    data object Replace : RestoreEvent
    data object Leave : RestoreEvent
}

/** The restore screen (N3.2): look at what was picked, ask once when something is here, bring it back. */
class RestoreModel(private val graph: AppGraph) : ViewModel() {
    private val shown = MutableStateFlow(RestoreState())
    val state: StateFlow<RestoreState> = shown
    private var found: Restore.Found? = null
    private var zip: ZipIn? = null
    private var job: Job? = null
    private var bringing = false

    init {
        // The lock: a restore that still runs, started before the window was closed, ends first.
        if (graph.restore.cutOff) job = viewModelScope.launch {
            val left = graph.night.lock.withLock { graph.restore.settle() } ?: return@launch
            shown.value = if (left.back) {
                RestoreState(note = "The copy is back. Everything here is from it.", done = left.missing)
            } else {
                RestoreState(note = "The copy wasn't brought back. Everything here is as it was.")
            }
        }
    }

    fun on(event: RestoreEvent) {
        // One thing at a time: a second tap while a copy is read or brought back does nothing.
        if (job?.isActive == true) return
        when (event) {
            is RestoreEvent.Folder -> job = viewModelScope.launch { look { graph.restore.look(BackupFolder(graph.context, event.uri), null) } }
            is RestoreEvent.Zip -> job = viewModelScope.launch { look { graph.restore.look(open(event.uri), null) } }
            RestoreEvent.BringBack -> job = viewModelScope.launch {
                if (graph.restore.holdsSomething()) shown.value = shown.value.copy(asking = true) else bring()
            }
            RestoreEvent.Replace -> job = viewModelScope.launch { bring() }
            RestoreEvent.Leave -> shown.value = shown.value.copy(asking = false)
            RestoreEvent.Cancel -> {
                found = null
                shown.value = RestoreState()
            }
        }
    }

    private suspend fun look(read: suspend () -> Restore.Found) {
        found = null
        shown.value = RestoreState()
        shown.value = try {
            val copy = read().also { found = it }
            RestoreState(copy = sentence(copy))
        } catch (e: CantDo) {
            RestoreState(problem = e.message)
        }
    }

    /** A picked zip is copied to the cache first: it has to be read in any order. */
    private suspend fun open(uri: Uri): ZipIn = withContext(Dispatchers.IO) {
        zip?.close()
        val file = File(graph.context.cacheDir, "picked.zip")
        try {
            val input = graph.context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing to read")
            input.use { from -> file.outputStream().use { from.copyTo(it) } }
        } catch (e: Exception) {
            throw CantDo("Couldn't save the file. Nothing on your phone changed.")
        }
        try { ZipIn(file).also { zip = it } } catch (e: IOException) { throw CantDo("This copy is damaged. Nothing was changed.") }
    }

    private suspend fun bring() {
        val copy = found ?: return
        val line = sentence(copy)
        shown.value = RestoreState(copy = line, working = true)
        bringing = true
        // Once begun it ends, also when the window is closed. Nothing else may write old rows into the new data:
        // the small jobs are stopped, then the night and the feeds are waited for.
        withContext(NonCancellable) {
            shown.value = try {
                val missing = graph.jobs.alone { graph.night.lock.withLock { graph.restore.apply(copy) } }
                RestoreState(copy = line, done = missing)
            } catch (e: CantDo) {
                RestoreState(problem = e.message)
            } finally {
                bringing = false
                graph.smallJobs.kickAll()     // what was stopped or skipped is taken up again
            }
            found = null
            // The window was closed meanwhile: nobody else clears up.
            if (!viewModelScope.isActive) drop()
        }
    }

    private fun sentence(copy: Restore.Found): String {
        val time = DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale.ENGLISH).format(Instant.ofEpochMilli(copy.madeAt).atZone(graph.clock.zone()))
        fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
        return "Copy from $time: ${count(copy.notes, "note")}, ${count(copy.photos, "photo")}."
    }

    override fun onCleared() {
        if (!bringing) drop()
    }

    private fun drop() {
        zip?.close()
        File(graph.context.cacheDir, "picked.zip").delete()
    }
}
