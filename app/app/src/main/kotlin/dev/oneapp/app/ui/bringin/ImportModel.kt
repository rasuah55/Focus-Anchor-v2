package dev.oneapp.app.ui.bringin

import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.sync.Newer
import dev.oneapp.core.sync.OneFile
import dev.oneapp.core.sync.Unknown
import dev.oneapp.core.sync.readOneFile
import dev.oneapp.data.work.anchorLimit
import dev.oneapp.data.action.Brought
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.bringIn
import dev.oneapp.data.work.Report
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.util.zip.ZipFile

/** What Bring things in shows. */
sealed interface ImportState {
    /** Nothing picked yet; [problem] says why the last pick didn't work. */
    data class Start(val problem: String? = null) : ImportState
    /** Files of FocusAnchor or Keep are picked, by their names. */
    data class Chosen(val anchor: String?, val zips: List<String>, val problem: String? = null) : ImportState
    data object Reading : ImportState
    data object Running : ImportState
    data class Ask(val projects: Int, val tasks: Int) : ImportState
    data class Report(val notes: Int, val photos: Int, val missed: List<String>, val wrong: List<String>, val thrown: Int = 0,
        val keep: Boolean = false) : ImportState
    data object Stopped : ImportState
    /** What a list file brought (B3.4). [newTopics] wait for Follow all of these. */
    data class Listed(val lines: List<String>, val logId: String? = null, val newTopics: List<String> = emptyList()) : ImportState
    /** A backup zip was picked: it goes to Bring back a copy. */
    data class Backup(val uri: Uri) : ImportState
}

sealed interface ImportEvent {
    data class AnyFile(val uri: Uri) : ImportEvent
    data class Anchor(val uri: Uri) : ImportEvent
    data class Zips(val uris: List<Uri>) : ImportEvent
    data object BringIn : ImportEvent
    data object Cancel : ImportEvent
    data object BringRest : ImportEvent
    data object LeaveRest : ImportEvent
    data object Again : ImportEvent
    data object Undo : ImportEvent
    data object Follow : ImportEvent
    data object Done : ImportEvent
    /** **Add many**: the host opens the list. */
    data object Many : ImportEvent
}

private const val UNKNOWN = "I don't know this kind of file. Nothing was changed."
private const val NEWER = "This file was made for a newer version of the app."
private const val TOO_BIG = "This file is too big. Nothing was changed."
private const val NOT_SAVED = "Couldn't save the file. Nothing on your phone changed."
private const val STOPPED_BY_COPY = "A copy is being brought back. Nothing was changed."
private const val LIMIT = 10L * 1024 * 1024

/** Bring things in (B3.4, N4.1): take any file, tell what it is, and show what came of it. */
class ImportModel(private val graph: AppGraph, private val biggest: kotlin.Long = anchorLimit()) : ViewModel() {
    private val imports = graph.imports
    // Read here, not later, so that the screen never draws empty first.
    private val shown = MutableStateFlow(onDisk())
    val state: StateFlow<ImportState> = shown
    /** What is being read or brought in; a test waits for its end. */
    internal var job: Job? = null
        private set

    init {
        if (imports.running) imports.queue()
        viewModelScope.launch {
            var seen = imports.changes.value
            imports.changes.collect {
                if (it != seen) shown.value = onDisk()
                seen = it
            }
        }
        // It may have changed between the first look and the line above.
        shown.value = onDisk()
    }

    private fun onDisk(): ImportState {
        val report = imports.report()
        val anchor = imports.anchor()?.name
        val zips = imports.zips().map { it.name }
        val picked = anchor != null || zips.isNotEmpty()
        return when {
            imports.running -> ImportState.Running
            imports.couldNotFinish -> ImportState.Stopped
            report != null && picked && report.projects + report.tasks > 0 -> ImportState.Ask(report.projects, report.tasks)
            report != null -> shownReport(report)
            picked -> ImportState.Chosen(anchor, zips)
            else -> ImportState.Start()
        }
    }

    private fun shownReport(report: Report) =
        ImportState.Report(report.notes, report.photos, report.missed.map { "${it.name}: ${it.reason}" }, report.wrong, report.thrown, report.keep)

    fun on(event: ImportEvent) {
        // One thing at a time: a second tap while a file is read or brought in does nothing.
        if (job?.isActive == true) return
        when (event) {
            is ImportEvent.AnyFile -> job = viewModelScope.launch { pick(listOf(event.uri), ::sort) }
            is ImportEvent.Anchor -> job = viewModelScope.launch { pick(listOf(event.uri)) { copy, name, _ -> takeAnchor(copy, name) } }
            is ImportEvent.Zips -> job = viewModelScope.launch { pick(event.uris) { copy, name, _ -> imports.take(copy, name, false); null } }
            ImportEvent.BringIn -> imports.start(withProjects = false)
            ImportEvent.BringRest -> imports.start(withProjects = true)
            ImportEvent.LeaveRest -> imports.leaveRest()
            ImportEvent.Again -> imports.again()
            ImportEvent.Cancel, ImportEvent.Done -> {
                imports.clear()
                shown.value = ImportState.Start()
            }
            ImportEvent.Undo -> job = viewModelScope.launch { undo() }
            ImportEvent.Follow -> job = viewModelScope.launch { follow() }
            ImportEvent.Many -> Unit // the host moves there
        }
    }

    /** One too big to be read is refused here, before anything is begun. */
    private fun takeAnchor(copy: File, name: String): ImportState? {
        if (copy.length() > biggest) throw CantDo(TOO_BIG)
        imports.take(copy, name, true)
        return null
    }

    /** Copies each picked file into the cache and hands it to [with]; what [with] gives back is shown instead of the files. */
    private suspend fun pick(uris: List<Uri>, with: suspend (File, String, Uri) -> ImportState?) {
        if (uris.isEmpty()) return
        shown.value = ImportState.Reading
        var after: ImportState? = null
        var problem: String? = null
        for (uri in uris) {
            val copy = File(graph.context.cacheDir, "import-pick")
            try {
                val name = withContext(Dispatchers.IO) { copyOf(uri, copy) }
                after = with(copy, name, uri)
            } catch (e: CantDo) {
                problem = e.message
            } finally {
                copy.delete()
            }
        }
        shown.value = after ?: when (val now = onDisk()) {
            is ImportState.Chosen -> now.copy(problem = problem)
            is ImportState.Start -> ImportState.Start(problem)
            else -> now
        }
    }

    /** Returns the file's name. */
    private fun copyOf(uri: Uri, into: File): String = try {
        val resolver = graph.context.contentResolver
        val named = if (uri.scheme == "content") {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        } else {
            null
        }
        (resolver.openInputStream(uri) ?: throw CantDo(NOT_SAVED)).use { from -> into.outputStream().use { from.copyTo(it) } }
        named ?: uri.lastPathSegment.orEmpty()
    } catch (e: CantDo) {
        throw e
    } catch (e: Exception) {
        throw CantDo(NOT_SAVED)
    }

    /** Any file: a list file comes in at once, FocusAnchor's and Keep's wait for Bring them in, a backup goes to restore. */
    private suspend fun sort(copy: File, name: String, uri: Uri): ImportState? {
        val start = withContext(Dispatchers.IO) { copy.inputStream().use { it.readNBytes(2) }.decodeToString() }
        if (start == "PK") {
            val backup = withContext(Dispatchers.IO) { runCatching { ZipFile(copy).use { it.getEntry("manifest.json") != null } }.getOrDefault(false) }
            if (backup) return ImportState.Backup(uri)
            // A damaged zip is named in the report.
            imports.take(copy, name, false)
            return null
        }
        // FocusAnchor's backup holds its photos and can be far bigger than a list file may be.
        if (copy.length() > LIMIT) {
            if (copy.length() > biggest || !withContext(Dispatchers.IO) { holds(copy, "\"backup_version\"") }) return ImportState.Start(TOO_BIG)
            imports.take(copy, name, true)
            return null
        }
        val text = withContext(Dispatchers.IO) { copy.readText().removePrefix("\uFEFF") }
        val isAnchor = withContext(Dispatchers.Default) {
            runCatching { "backup_version" in (Json.parseToJsonElement(text) as JsonObject) }.getOrDefault(false)
        }
        if (isAnchor) {
            imports.take(copy, name, true)
            return null
        }
        return when (val file = withContext(Dispatchers.Default) { readOneFile(text) }) {
            Unknown -> ImportState.Start(UNKNOWN)
            is Newer -> ImportState.Start(NEWER)
            else -> bring(file)
        }
    }

    private fun holds(file: File, word: String): Boolean = file.bufferedReader().use { reader ->
        val buffer = CharArray(64 * 1024)
        var tail = ""
        var found = false
        var n = reader.read(buffer)
        while (n >= 0 && !found) {
            val seen = tail + String(buffer, 0, n)
            found = word in seen
            tail = seen.takeLast(word.length)
            n = reader.read(buffer)
        }
        found
    }

    private suspend fun bring(file: OneFile): ImportState {
        shown.value = ImportState.Running
        // Once begun it ends, also when the window is closed; a restore stops it, so nothing old lands in the copy.
        val brought = withContext(NonCancellable) { graph.jobs.job { bringIn(graph.store, file) } } ?: return ImportState.Start(STOPPED_BY_COPY)
        return ImportState.Listed(lines(brought), brought.logId, brought.topics)
    }

    private fun lines(brought: Brought): List<String> = listOfNotNull(
        brought.line?.let { "$it." },
        brought.already.takeIf { it > 0 }?.let { "Already here: $it." },
        brought.bad.takeIf { it.isNotEmpty() }?.let { "Couldn't read ${it.size}: ${it.joinToString("; ")}." },
    ).ifEmpty { listOf("There was nothing new in this file.") }

    private suspend fun undo() {
        val listed = shown.value as? ImportState.Listed ?: return
        val logId = listed.logId ?: return
        shown.value = try {
            ImportState.Listed(listOf(graph.runner.run(Action.UndoEntry(logId)).line))
        } catch (e: CantDo) {
            listed.copy(lines = listed.lines + e.message!!)
        }
    }

    private suspend fun follow() {
        val listed = shown.value as? ImportState.Listed ?: return
        val said = listed.newTopics.map {
            try {
                graph.runner.run(Action.StartTopic(it)).line
            } catch (e: CantDo) {
                e.message!!
            }
        }
        shown.value = listed.copy(lines = listed.lines + said.filter { it.isNotBlank() }.map { "${it.removeSuffix(".")}." }, newTopics = emptyList())
    }
}
