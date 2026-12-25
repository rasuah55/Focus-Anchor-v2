package dev.oneapp.app.ui.status

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.phone.download
import dev.oneapp.app.phone.downloadName
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.storedValue
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The backup rows. folder = the stored address ("" = none); line = what the last button said; today names the downloaded file. */
data class BackupState(val folder: String = "", val line: String? = null, val today: LocalDate = LocalDate.of(1970, 1, 1))

sealed interface BackupEvent {
    data object BackUp : BackupEvent
    /** A folder was picked, or "" to have none. */
    data class Folder(val uri: String) : BackupEvent
    /** The file Android's save dialog made. */
    data class Download(val uri: Uri) : BackupEvent
}

/** The backup folder, Back up now, Download everything, and the two ways back in. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun BackupRows(state: BackupState, on: (BackupEvent) -> Unit, go: (Route) -> Unit) {
    val context = LocalContext.current
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            on(BackupEvent.Folder(uri.toString()))
        }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { on(BackupEvent.Download(it)) } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        Text(Settings.backupFolder.label, style = Look.type.body, color = Look.colors.ink)
        Text(folderName(state.folder), style = Look.type.caption, color = Look.colors.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            PlainButton("Pick a folder", { folder.launch(null) })
            if (state.folder.isNotEmpty()) PlainButton("Back to normal", { on(BackupEvent.Folder("")) })
        }
        PlainButton("Back up now", { on(BackupEvent.BackUp) })
        PlainButton("Download everything", { file.launch(downloadName(null, state.today)) })
        state.line?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Look.type.body, color = Look.colors.ink) }
        Line("Bring things in", { go(Route.Import) })
        Line("Bring back a copy", { go(Route.Restore) })
    }
}

/** A picked folder's own name; the address Android gives is nothing to read. */
private fun folderName(address: String): String = when {
    address.isEmpty() -> "No folder yet"
    else -> Uri.decode(address).substringAfterLast(':').trimEnd('/').substringAfterLast('/').ifEmpty { "A folder is picked" }
}

class BackupModel(private val graph: AppGraph) : ViewModel() {
    private val line = MutableStateFlow<String?>(null)
    private var busy = false

    val state: StateFlow<BackupState> = combine(graph.settings.flow(Settings.backupFolder), line) { folder, said -> BackupState(folder, said, graph.clock.today()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupState(today = graph.clock.today()))

    fun on(event: BackupEvent) {
        when (event) {
            BackupEvent.BackUp -> say { graph.runner.run(Action.BackUp).line }
            is BackupEvent.Folder -> say { graph.runner.run(Action.ChangeSetting(Settings.backupFolder.key, storedValue(Settings.backupFolder, event.uri))); null }
            is BackupEvent.Download -> say { graph.download(event.uri, null) }
        }
    }

    /** One thing at a time, so that a second tap doesn't start a second backup. */
    private fun say(what: suspend () -> String?) {
        if (busy) return
        busy = true
        line.value = null
        viewModelScope.launch {
            line.value = try {
                what()
            } catch (e: CantDo) {
                e.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "That didn't work. Nothing was lost."
            }
            busy = false
        }
    }
}
