package dev.oneapp.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.ui.parts.LocalReminders
import dev.oneapp.app.ui.parts.RemindersModel
import dev.oneapp.core.model.Kind
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import dev.oneapp.core.status.openedDetail
import dev.oneapp.core.today
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.Screen
import dev.oneapp.app.ui.Shell
import dev.oneapp.app.ui.Trail
import dev.oneapp.app.ui.box.BoxBar
import dev.oneapp.app.ui.thing
import dev.oneapp.app.ui.route
import dev.oneapp.app.ui.status.UpdateFailed
import dev.oneapp.app.ui.status.UpdateFailedEvent
import dev.oneapp.app.ui.status.UpdateFailedState
import dev.oneapp.app.ui.status.updateReport
import dev.oneapp.core.SystemClock
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.app.ui.toText
import dev.oneapp.app.ui.whereIWas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import dev.oneapp.app.notify.Words
import dev.oneapp.app.ui.theme.Look

/** "Find" on the app's icon (K1.3). */
private const val FIND = "dev.oneapp.app.FIND"

private fun Intent.wanted(): Route? = if (action == FIND) Route.BoxScreen("") else route()

/** The one window. What a notification asked for opens on top of where I was. */
class MainActivity : ComponentActivity() {
    private var asked by mutableStateOf<Route?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) asked = intent.wanted()
        val app = application as OneApp
        setContent { if (app.updateFailed) FailedUpdate(app) else App(app.graph, asked) { asked = null } }
    }

    override fun onStart() {
        super.onStart()
        val app = application as OneApp
        if (app.updateFailed) return
        // A sign-up to confirm shows right away, not at the next two-hourly look.
        app.readMail()
        val graph = app.graph
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { graph.status.ok("opened", openedDetail(graph.status.get("opened")?.detail, graph.clock.today())) }
            // A night that was missed is made up now.
            runCatching { graph.nightStarter.startIfDue() }
            // Notes put into the desktop's folder are fetched when the app is opened (N2.4).
            runCatching { graph.jobs.job { graph.desktopSync.run() } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        asked = intent.wanted()
    }
}

/** An update that didn't work: one screen, and nothing else of the app. */
@Composable private fun MainActivity.FailedUpdate(app: OneApp) {
    var state by remember { mutableStateOf(UpdateFailedState()) }
    OneTheme {
        UpdateFailed(state) { event ->
            val report = state.report.orEmpty()
            when (event) {
                UpdateFailedEvent.TryAgain -> if (app.start()) recreate()
                UpdateFailedEvent.MakeReport -> state = UpdateFailedState(updateReport(this, SystemClock))
                UpdateFailedEvent.Copy -> getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("One app report", report))
                UpdateFailedEvent.Share -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), null))
            }
        }
    }
}

/** The shell with the screen I'm on. Where I was survives a rotation, and a list is where I left it when I come back to it. */
@Composable fun App(graph: AppGraph, asked: Route? = null, opened: () -> Unit = {}) {
    OneTheme {
        val where = whereIWas(graph)
        val trail = where.trail
        LaunchedEffect(asked) { if (asked != null) { where.show(where.trail.go(asked)); opened() } }
        val up = trail.back()
        BackHandler(enabled = up != null) { up?.let(where::show) }
        val nav = Nav(go = { where.show(where.trail.go(it)) }, back = { up?.let(where::show) })
        // The first start shows until it has been answered through (first:end); a fresh install starts there.
        // A restore that was cut off comes first: its screen says whether the copy is here. Looked at again on each return to Today,
        // since a restore leaves the first start open for what this phone still has to be asked.
        LaunchedEffect(graph) { if (graph.restore.cutOff) where.show(where.trail.go(Route.Restore)) }
        val today = trail.here == Route.Today
        LaunchedEffect(graph, today) {
            if (today && !graph.restore.cutOff && graph.status.get("first:end") == null) where.show(Trail(listOf(Route.FirstStart())))
        }
        // What the box screen is over is where I am, as much as the screen the box is shown on.
        val under = up?.here?.thing()
        // Away from the restore screen, what is saved waits: said on whichever screen I'm on.
        val held by graph.store.shut.collectAsState()
        val reminders: @Composable (Kind, String) -> RemindersModel = { kind, id -> viewModel(key = "reminders:$kind:$id") { RemindersModel(graph, kind, id) } }
        CompositionLocalProvider(LocalReminders provides reminders) {
        Shell(trail.here, nav.go, box = { BoxBar(graph, trail.here.thing(), nav.go) }, content = {
            Column {
                if (held && trail.here != Route.Restore) {
                    Text(Words.WAITS, Modifier.padding(horizontal = Look.space.side, vertical = Look.space.s), color = Look.colors.ink, style = Look.type.body)
                }
                Box(Modifier.weight(1f)) { where.pages.SaveableStateProvider(trail.here.toText()) { Screen(trail.here, graph, nav, under) } }
            }
        })
        }
    }
}
