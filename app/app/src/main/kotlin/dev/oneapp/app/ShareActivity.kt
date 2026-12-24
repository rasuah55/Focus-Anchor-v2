package dev.oneapp.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.oneapp.app.ui.share.ShareEvent
import dev.oneapp.app.ui.share.ShareMode
import dev.oneapp.app.ui.share.ShareModel
import dev.oneapp.app.ui.share.ShareSheet
import dev.oneapp.app.ui.share.Shared
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.openIntent
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.Ids
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The small window. What another app shares lands here (N1.1, K1.1): saved at once, then a sheet over the app I came from.
 * "New note" and "New task" (K1.3) open it empty.
 */
class ShareActivity : ComponentActivity() {
    internal var model by mutableStateOf<ShareModel?>(null)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // An update that didn't work: the database must not be opened, so nothing is taken in.
        if ((application as OneApp).updateFailed) return finish()
        enableEdgeToEdge()
        // A second share that came as a new copy: what I typed in the first sheet is saved before this one starts.
        if (savedInstanceState == null) open?.on(ShareEvent.Close)
        // Made once and kept, so a turned or restored sheet saves the same note, not a second one.
        take(savedInstanceState?.getString(NOTE_ID) ?: Ids.new(), savedInstanceState?.getString(TASK_ID))
        setContent {
            OneTheme {
                model?.let { sheet ->
                    key(sheet.noteId) {
                        val state by sheet.state.collectAsStateWithLifecycle()
                        BackHandler { sheet.on(ShareEvent.Close) }
                        ShareSheet(state, sheet::on)
                    }
                }
            }
        }
    }

    /** A second share that came to this same window. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        model?.on(ShareEvent.Close)
        setIntent(intent)
        take(Ids.new())
    }

    private fun take(id: String, task: String? = null) {
        val app = application as OneApp
        val talkBack = app.getSystemService(AccessibilityManager::class.java)
        val mode = when (intent.action) {
            NEW_NOTE -> ShareMode.NEW_NOTE
            NEW_TASK -> ShareMode.NEW_TASK
            else -> ShareMode.SHARED
        }
        val made = ViewModelProvider(this, viewModelFactory {
            initializer {
                ShareModel(app.graph, id, shared(intent), { app.contentResolver.openInputStream(it) }, { talkBack.isTouchExplorationEnabled }, task, mode)
            }
        })[id, ShareModel::class.java]
        model = made
        open = made
        // Not from the screen: it stops following the state once I've left the app, and the sheet has to close then too.
        lifecycleScope.launch {
            val end = made.state.first { it.closed }
            end.lost?.let { Toast.makeText(app, it, Toast.LENGTH_LONG).show() }
            // An earlier sheet's end leaves the window to the one on it now.
            if (made !== model) return@launch
            end.opened?.let { startActivity(openIntent(app, Route.NoteOf(it))) }
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        model?.let {
            outState.putString(NOTE_ID, it.noteId)
            outState.putString(TASK_ID, it.taskId)
        }
    }

    /** I left the app: what I typed is saved and the sheet closes. It isn't among the recent apps, so there is no way back to it. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) model?.on(ShareEvent.Close)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!isChangingConfigurations && open === model) open = null
    }

    private fun shared(intent: Intent): Shared {
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty().filterNotNull()
            else -> emptyList()
        }
        // Selected text comes under its own name. No result is set, so nothing goes back into the other app.
        val text = intent.getCharSequenceExtra(if (intent.action == Intent.ACTION_PROCESS_TEXT) Intent.EXTRA_PROCESS_TEXT else Intent.EXTRA_TEXT)
        return Shared(text?.toString(), intent.getStringExtra(Intent.EXTRA_SUBJECT), uris)
    }

    companion object {
        const val NEW_NOTE = "dev.oneapp.app.NEW_NOTE"
        const val NEW_TASK = "dev.oneapp.app.NEW_TASK"
        private const val NOTE_ID = "noteId"
        private const val TASK_ID = "taskId"

        /** The sheet that is on screen now, if any. */
        private var open: ShareModel? = null
    }
}
