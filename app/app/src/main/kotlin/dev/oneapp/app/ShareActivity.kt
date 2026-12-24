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
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.oneapp.app.ui.share.ShareEvent
import dev.oneapp.app.ui.share.ShareModel
import dev.oneapp.app.ui.share.ShareSheet
import dev.oneapp.app.ui.share.Shared
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.Ids
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What another app shares lands here (N1.1): saved at once, then a small sheet over the app I came from. */
class ShareActivity : ComponentActivity() {
    private var model: ShareModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OneApp
        // An update that didn't work: the database must not be opened, so nothing is taken in.
        if (app.updateFailed) return finish()
        enableEdgeToEdge()
        // Made once and kept, so a turned or restored sheet saves the same note, not a second one.
        val id = savedInstanceState?.getString(NOTE_ID) ?: Ids.new()
        val talkBack = app.getSystemService(AccessibilityManager::class.java)
        val made = ViewModelProvider(this, viewModelFactory {
            initializer {
                ShareModel(app.graph, id, shared(intent), { app.contentResolver.openInputStream(it) }, { talkBack.isTouchExplorationEnabled })
            }
        })[ShareModel::class.java]
        model = made
        // Not from the screen: it stops following the state once I've left the app, and the sheet has to close then too.
        lifecycleScope.launch {
            made.state.first { it.closed }.lost?.let { Toast.makeText(app, it, Toast.LENGTH_LONG).show() }
            finish()
        }
        setContent {
            OneTheme {
                val state by made.state.collectAsStateWithLifecycle()
                BackHandler { made.on(ShareEvent.Close) }
                ShareSheet(state, made::on)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        model?.let { outState.putString(NOTE_ID, it.noteId) }
    }

    /** I left the app: what I typed is saved and the sheet closes. It isn't among the recent apps, so there is no way back to it. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) model?.on(ShareEvent.Close)
    }

    private fun shared(intent: Intent): Shared {
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty().filterNotNull()
            else -> emptyList()
        }
        return Shared(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(), intent.getStringExtra(Intent.EXTRA_SUBJECT), uris)
    }

    private companion object {
        const val NOTE_ID = "noteId"
    }
}
