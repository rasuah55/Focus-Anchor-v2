package dev.oneapp.app.ui.firststart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.phone.Step
import dev.oneapp.app.phone.nextStep
import dev.oneapp.app.ui.parts.storedValue
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Status
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One page of the first start: its words, and its buttons. without = the small line under the words, null on the first page. */
data class FirstStartPage(
    val step: Step,
    val title: String,
    val without: String?,
    val primary: String,
    val second: String?,
    val skippable: Boolean,
)

/** page = the page to show, null once every page is answered (or the page never shows again). */
data class FirstStartState(val loading: Boolean = true, val page: FirstStartPage? = null, val maker: String = "")

sealed interface FirstStartEvent {
    /** The answer to a page: done, or skipped (done = false), for the page's own step. */
    data class Answer(val step: Step, val done: Boolean) : FirstStartEvent
    /** The folder picked (uri), or none (null: refused, so skipped). */
    data class Folder(val uri: String?) : FirstStartEvent
    /** A page whose button opens another place: the answer comes when I come back. */
    data class Opened(val step: Step) : FirstStartEvent
    /** The screen is shown again: a page that opened another place is answered now. */
    data object Shown : FirstStartEvent
}

/**
 * The first start, one page at a time. Answers are kept in status as "first:<page>" ("done" or "skipped"); "first:end" once all are answered.
 * startAt = a page opened by Set it up: it shows until it is answered, then the next unanswered page follows.
 */
class FirstStartModel(private val graph: AppGraph, private val startAt: String? = null, private val maker: String = "") : ViewModel() {
    private val focus = MutableStateFlow(startAt?.let { Step.of(it) })
    private val pending = MutableStateFlow<Step?>(null)
    private val ending = Channel<Unit>(Channel.CONFLATED)
    private val rows = graph.status.all().map { list -> list.filter { it.id.startsWith("first:") } }

    val state: StateFlow<FirstStartState> = combine(rows, focus) { r, f -> stateOf(r, f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FirstStartState())

    /** One signal each time nothing is left to ask here: the screen moves on. */
    val over: Flow<Unit> = ending.receiveAsFlow()

    fun on(event: FirstStartEvent) {
        viewModelScope.launch {
            when (event) {
                is FirstStartEvent.Answer -> answer(event.step, event.done)
                is FirstStartEvent.Folder -> {
                    if (event.uri != null) graph.runner.run(Action.ChangeSetting(Settings.backupFolder.key, storedValue(Settings.backupFolder, event.uri)))
                    answer(Step.FOLDER, event.uri != null)
                }
                is FirstStartEvent.Opened -> pending.value = event.step
                FirstStartEvent.Shown -> {
                    val opened = pending.value
                    pending.value = null
                    if (opened != null) {
                        answer(opened, true)
                    } else {
                        focus.value = startAt?.let { Step.of(it) }   // Set it up may open the same page a second time
                        settle()
                    }
                }
            }
        }
    }

    private suspend fun answer(step: Step, done: Boolean) {
        graph.status.ok("first:${step.page}", if (done) "done" else "skipped")
        if (focus.value == step) focus.value = null
        settle()
    }

    /** Writes first:end once every page is answered, and says so when no page is left to show. */
    private suspend fun settle() {
        val all = nextStep(answeredSteps(), maker) == null
        val ended = graph.status.get("first:end") != null
        if (all && !ended) graph.status.ok("first:end")
        if (focus.value == null && (all || ended)) ending.send(Unit)
    }

    private suspend fun answeredSteps(): Set<Step> = graph.status.all().first().mapNotNull { Step.of(it.id.removePrefix("first:")) }.toSet()

    private fun stateOf(rows: List<Status>, focused: Step?): FirstStartState {
        val done = rows.mapNotNull { Step.of(it.id.removePrefix("first:")) }.toSet()
        val finished = rows.any { it.id == "first:end" }
        val shown = focused ?: if (finished) null else nextStep(done, maker)
        return FirstStartState(loading = false, page = shown?.let { Companion.page(it, maker) }, maker = maker)
    }

    companion object {
        /** The words of each page, from the first-start table of areas/app.md (B1.2). */
        fun page(step: Step, maker: String = ""): FirstStartPage = when (step) {
            Step.WHAT -> FirstStartPage(step, "One place for your notes, projects and interests.", null, "Start", "I have a copy", false)
            Step.NOTIFY -> FirstStartPage(step, "May I send notifications, for digests, deadlines and timers?", "Timers can't ring and nothing alerts you.", "Allow", null, true)
            Step.BATTERY -> FirstStartPage(step, "May I work while the phone sleeps, to search overnight?", "The digest may be late.", "Allow", null, true)
            Step.MAKER -> FirstStartPage(step, makerWords(maker), "The phone may stop me after some days.", "Open settings", "I've done it", true)
            Step.FOLDER -> FirstStartPage(step, "Pick a folder for backups. They stay if the app goes.", "There's no backup.", "Pick a folder", null, true)
            Step.NOTES -> FirstStartPage(step, "Bring in your notes and projects?", "You can do this later.", "Choose a file", null, true)
            Step.FOLLOW -> FirstStartPage(step, "Pick two or three things to follow.", "You can do this later.", "Choose", null, true)
        }

        /** The maker page's words for this maker. */
        fun makerWords(maker: String): String = when (maker) {
            "samsung" -> "Add this app to Never sleeping apps: Device care, Battery, Background usage limits."
            "xiaomi", "redmi", "poco" -> "Turn on Autostart and set battery to No restrictions."
            else -> "Allow auto-launch and turn battery optimisation off."
        }
    }
}
