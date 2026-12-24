package dev.oneapp.app.ui.following

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.mail.ImapBox
import dev.oneapp.core.mail.Way
import dev.oneapp.core.model.Source
import dev.oneapp.core.model.Status
import dev.oneapp.core.model.Tables
import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.today
import dev.oneapp.data.query.NewsletterRow
import dev.oneapp.data.work.StepContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Reads the mailbox when the app opens, if the last read was over 10 minutes ago. */
suspend fun readMailIfDue(graph: AppGraph) {
    if (!graph.connected() || !mailReadDue(graph.status.get("mail")?.at, graph.clock.now())) return
    graph.mailStep.run(StepContext(graph.clock.today().toString(), graph.clock.now() + READ_LIMIT_MS, true, graph.clock))
}

private const val READ_LIMIT_MS = 5 * 60_000L

/** A web page in the browser, on my tap. Links from a letter are only ever web pages: nothing else is started. */
fun openInBrowser(context: Context, url: String) {
    val uri = Uri.parse(url)
    if (uri.scheme?.lowercase() !in listOf("https", "http")) return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun copyText(context: Context, text: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Newsletter address", text))

/** The block on Following with its sheet, and the sign-up that waits for Today. */
data class NewslettersScreen(
    val block: NewsletterState = NewsletterState(), val setup: MailSetupState? = null, val signUp: ConfirmState? = null, val signUpDone: FollowingUndo? = null,
)

class NewsletterModel(
    private val graph: AppGraph,
    private val openLink: (String) -> Unit = { openInBrowser(graph.context, it) },
    private val copy: (String) -> Unit = { copyText(graph.context, it) },
) : ViewModel() {
    private val ui = MutableStateFlow(NewslettersScreen())
    /** The unsubscribe that couldn't be sent. */
    private var unsent: Source? = null
    private var checking = false
    private var fading: Job? = null

    /** The address shows once the mailbox has let me in; the refused line while it doesn't. */
    private val mailbox = graph.status.all().map { all ->
        val mail: Status? = all.firstOrNull { it.id == "mail" }
        Mailbox(graph.keys.get(KeyName.MAIL_ADDRESS)?.takeIf { mail?.lastOkAt != null }, mail?.takeIf { !it.ok }?.detail, mail?.lastOkAt)
    }.flowOn(Dispatchers.IO)

    private class Mailbox(val address: String?, val refused: String?, val readAt: Long?)

    val state: StateFlow<NewslettersScreen> = combine(graph.db.channelQueries().newsletters(), mailbox, ui) { rows, box, u ->
        u.copy(
            block = u.block.copy(address = box.address, refused = box.refused, lines = rows.map { line(it, box.readAt) }),
            signUp = rows.firstOrNull { it.confirmUrl != null }?.let { ConfirmState(it.id, it.title) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NewslettersScreen())

    private fun line(row: NewsletterRow, readAt: Long?) = NewsletterLine(row.id, row.title, checkedAge(readAt, graph.clock), Action.StopSource(row.id))

    fun on(event: NewsletterEvent) {
        when (event) {
            NewsletterEvent.Toggle -> block { it.copy(open = !it.open) }
            NewsletterEvent.Setup -> ui.update { it.copy(setup = MailSetupState(address = graph.keys.get(KeyName.MAIL_ADDRESS).orEmpty())) }
            is NewsletterEvent.Copy -> copy(event.address)
            is NewsletterEvent.Stop -> viewModelScope.launch { stop(event.action) }
            NewsletterEvent.Undo -> ui.value.block.done?.logId?.let { viewModelScope.launch { undo(it); block { b -> b.copy(done = null, unsubscribe = false) } } }
            NewsletterEvent.Unsubscribe -> viewModelScope.launch { unsent?.let { unsubscribe(it, null) } }
        }
    }

    fun on(event: MailSetupEvent) {
        when (event) {
            is MailSetupEvent.Address -> sheet { it.copy(address = event.text, result = null) }
            is MailSetupEvent.Password -> sheet { it.copy(password = event.text, result = null) }
            is MailSetupEvent.Check -> check(event.address, event.password)
            MailSetupEvent.OpenPasswords -> openLink("https://myaccount.google.com/apppasswords")
            MailSetupEvent.Close -> ui.update { it.copy(setup = null) }
        }
    }

    fun on(event: ConfirmEvent) {
        viewModelScope.launch {
            when (event) {
                is ConfirmEvent.Open -> graph.store.get(Tables.source, event.sourceId)?.confirmUrl?.let { clearConfirm(event.sourceId); openLink(it) }
                is ConfirmEvent.NotMine -> {
                    val out = graph.runner.run(event.action)
                    clearConfirm(event.action.sourceId)
                    ui.update { it.copy(signUpDone = FollowingUndo(out.line, out.logId)) }
                    fade()
                }
            }
        }
    }

    fun undoSignUp() {
        val id = ui.value.signUpDone?.logId ?: return
        viewModelScope.launch { undo(id); ui.update { it.copy(signUpDone = null) } }
    }

    private suspend fun undo(logId: String) {
        graph.runner.run(Action.UndoEntry(logId))
    }

    private suspend fun clearConfirm(id: String) {
        graph.store.quiet { get(Tables.source, id)?.let { put(Tables.source, it.copy(confirmUrl = null)) } }
    }

    /** Saves what I typed in the phone's locked key store, and nowhere else, then signs in with it. */
    private fun check(address: String, typed: String) {
        // App passwords are shown in groups of four; the spaces are no part of them.
        val password = typed.filterNot { it.isWhitespace() }
        if (checking || address.isBlank() || password.isEmpty()) return
        if (ImapBox.hostFor(address) == null) return sheet { it.copy(result = "I can read Gmail, Yahoo and Zoho mailboxes only.") }
        checking = true
        viewModelScope.launch {
            var works = false
            val result = try {
                withContext(Dispatchers.IO) {
                    graph.keys.set(KeyName.MAIL_ADDRESS, address)
                    graph.keys.set(KeyName.MAIL_PASSWORD, password)
                    works = graph.connected() && graph.mailStep.signIn()
                }
                when {
                    works -> "It works. Use this address when you sign up."
                    !graph.connected() -> "Needs a connection"
                    else -> "The mailbox didn't let me in. Check the app password."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Needs a connection"
            }
            checking = false
            sheet { it.copy(password = if (works) "" else it.password, result = result) }
            if (works) withContext(Dispatchers.IO) {
                runCatching { graph.mailStep.run(StepContext(graph.clock.today().toString(), graph.clock.now() + READ_LIMIT_MS, true, graph.clock)) }
            }
        }
    }

    /** Reading stops at once; then the unsubscribe, which only this tap of mine ever sends. */
    private suspend fun stop(action: Action.StopSource) {
        val source = graph.store.get(Tables.source, action.sourceId) ?: return
        val out = graph.runner.run(action)
        unsubscribe(source, out.logId)
    }

    private suspend fun unsubscribe(source: Source, logId: String?) {
        val url = source.home?.takeIf { it.startsWith("https://", ignoreCase = true) }
        var way = when {
            url == null -> Way.None
            source.etag == "one-click" -> Way.OneClick(url)
            else -> Way.Browser(url)
        }
        var connected = graph.connected()
        if (way is Way.OneClick && connected) {
            try {
                val got = graph.http.send("POST", url!!, "List-Unsubscribe=One-Click".toByteArray(), "application/x-www-form-urlencoded")
                if (!got.ok) way = Way.Browser(url!!)
            } catch (e: Blocked) {
                way = Way.Browser(url!!)
            } catch (e: IOException) {
                connected = false
            } catch (e: IllegalArgumentException) {
                way = Way.Browser(url!!) // an address a letter wrote wrong
            }
        }
        if (way is Way.Browser && connected) openLink(way.url)
        val again = way !is Way.None && !connected
        unsent = source.takeIf { again }
        // Undo stays with the line also after a second try, which has no log entry of its own.
        val id = logId ?: ui.value.block.done?.logId
        block { it.copy(done = FollowingUndo(stopLine(source.title, way, connected), id), unsubscribe = again) }
        if (again) fading?.cancel() else fade()
    }

    /** The lines of what was just done go after 6 seconds. */
    private fun fade() {
        fading?.cancel()
        fading = viewModelScope.launch {
            delay(6_000)
            ui.update { it.copy(block = it.block.copy(done = null), signUpDone = null) }
        }
    }

    private fun block(change: (NewsletterState) -> NewsletterState) = ui.update { it.copy(block = change(it.block)) }

    private fun sheet(change: (MailSetupState) -> MailSetupState) = ui.update { it.copy(setup = it.setup?.let(change)) }
}

/** "Newsletters" as Following places it: the block and the set-up sheet. */
@Composable fun Newsletters(graph: AppGraph, modifier: Modifier = Modifier) {
    val model = viewModel<NewsletterModel> { NewsletterModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    NewsletterBlock(state.block, model::on, modifier)
    state.setup?.let { MailSetupSheet(it, model::on) }
}

/** The sign-up to confirm as Today places it, one at a time; nothing when none waits. */
@Composable fun SignUp(graph: AppGraph, modifier: Modifier = Modifier) {
    val model = viewModel<NewsletterModel> { NewsletterModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    Column(modifier) {
        state.signUp?.let { ConfirmCard(it, model::on) }
        state.signUpDone?.let { u -> UndoLine(u.line, u.logId?.let { { model.undoSignUp() } }, Modifier.padding(horizontal = Look.space.side)) }
    }
}
