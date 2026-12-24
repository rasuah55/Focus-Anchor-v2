package dev.oneapp.app.ui.growth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Kind
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Where
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.QuestionRow
import dev.oneapp.data.query.SubjectRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One subject in the Study section. line = "3 a day", "Off", or "No questions yet". */
data class SubjectItem(val id: String, val title: String, val line: String)
data class SubjectsState(val loading: Boolean = true, val subjects: List<SubjectItem> = emptyList())

/** The subjects of Study, folded on Projects. */
class SubjectsModel(graph: AppGraph) : ViewModel() {
    val state: StateFlow<SubjectsState> = graph.db.growthQueries().subjects().map { rows ->
        SubjectsState(false, rows.map { SubjectItem(it.id, it.title, subjectLine(it)) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubjectsState())

    private fun subjectLine(s: SubjectRow) = when {
        s.cards == 0 -> "No questions yet"
        !s.isOn -> "Off"
        else -> "${s.perDay} a day"
    }
}

/** A question on the screen. chosen = the index the person tapped; right is null until they have tapped. */
data class StudyQuestion(
    val cardId: String, val text: String, val choices: List<String>, val answer: String, val explain: String?,
    val from: String?, val fromRoute: Route?, val chosen: Int?, val right: Boolean?,
)

/** Everything the study screen shows. gone = the subject was deleted: the screen goes back. */
data class StudyScreenState(
    val loading: Boolean = true, val gone: Boolean = false, val title: String = "", val on: Boolean = true, val perDay: Int = 3, val remindAt: String? = null,
    val question: StudyQuestion? = null, val finished: Boolean = false, val noSources: Boolean = false,
    val settings: List<SettingItem> = emptyList(), val undo: UndoState? = null,
)

sealed interface StudyEvent {
    /** A choice tapped: right gives "good", wrong gives "forgot". */
    data class Choose(val index: Int) : StudyEvent
    /** After a right answer: the same question again, rated hard or easy. */
    data object Hard : StudyEvent
    data object Easy : StudyEvent
    data object Next : StudyEvent
    data object NotThis : StudyEvent
    /** A line of the question's source: the host goes there. */
    data class Open(val route: Route) : StudyEvent
    data class SetOn(val on: Boolean) : StudyEvent
    data class SetPerDay(val perDay: Int) : StudyEvent
    /** A time such as 09:00, or "" for no reminder. */
    data class Remind(val at: String) : StudyEvent
    data class Change(val change: Action.ChangeSetting) : StudyEvent
    data object Delete : StudyEvent
    data object Undo : StudyEvent
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
/** One study subject's questions, one at a time. Answers are actions; Hard and Easy take the last answer back and give another. */
class StudyModel(private val graph: AppGraph, private val subjectId: String) : ViewModel() {
    private data class Shown(val row: QuestionRow, val chosen: Int?, val logId: String?)

    private val shown = MutableStateFlow<Shown?>(null)
    private val undoing = Undoing(viewModelScope) { graph.runner.run(it) }

    /** Today's questions of this subject, in the order they come. Collected for the whole life of the model. */
    private val queue: StateFlow<List<QuestionRow>> = halfMinute()
        .flatMapLatest { graph.db.growthQueries().today(graph.clock.now(), graph.clock.zone()) }
        .map { rows -> rows.filter { it.subjectId == subjectId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val subject: Flow<SubjectRow?> = graph.db.growthQueries().subjects().map { rows -> rows.firstOrNull { it.id == subjectId } }

    private val settings: Flow<List<SettingItem>> = combine(Settings.all.filter { it.where == Where.STUDY && it.key == RETENTION_KEY }.map { typed(it) }) { it.toList() }

    val state: StateFlow<StudyScreenState> = combine(subject, queue, shown, undoing.line, settings) { s, due, now, u, items ->
        if (s == null) StudyScreenState(loading = false, gone = true) else {
            val cur = now ?: due.firstOrNull()?.let { Shown(it, null, null) }
            StudyScreenState(
                loading = false, title = s.title, on = s.isOn, perDay = s.perDay, remindAt = s.remindAt,
                question = cur?.let(::question), finished = cur == null && s.cards > 0, noSources = s.cards == 0,
                settings = items, undo = u,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StudyScreenState())

    fun on(event: StudyEvent) {
        when (event) {
            is StudyEvent.Choose -> choose(event.index)
            StudyEvent.Hard -> regrade(2)
            StudyEvent.Easy -> regrade(4)
            StudyEvent.Next -> shown.value = null
            StudyEvent.NotThis -> notThis()
            is StudyEvent.Open -> Unit
            is StudyEvent.SetOn -> run(Action.EditStudy(subjectId, on = event.on))
            is StudyEvent.SetPerDay -> run(Action.EditStudy(subjectId, perDay = event.perDay))
            is StudyEvent.Change -> run(event.change)
            is StudyEvent.Remind -> run(Action.EditStudy(subjectId, remindAt = event.at))
            StudyEvent.Delete -> run(Action.Delete(Kind.STUDY_SUBJECT, subjectId))
            StudyEvent.Undo -> undoing.line.value?.logId?.let { run(Action.UndoEntry(it)) }
        }
    }

    /** The question on screen: the one being answered, else the next one due. */
    private fun current(): Shown? = shown.value ?: queue.value.firstOrNull()?.let { Shown(it, null, null) }

    private fun choose(index: Int) {
        val cur = current() ?: return
        if (cur.chosen != null) return
        val right = cur.row.choices.getOrNull(index) == cur.row.answer
        viewModelScope.launch {
            try {
                val out = graph.runner.run(Action.AnswerCard(cur.row.cardId, if (right) GOOD else FORGOT))
                shown.value = Shown(cur.row, index, out.logId)
            } catch (e: CantDo) {
                undoing.line.value = UndoState(e.message.orEmpty(), null)
            }
        }
    }

    /** Takes the answer back and gives the same question again, rated hard (2) or easy (4). */
    private fun regrade(rating: Int) {
        val cur = shown.value ?: return
        val logId = cur.logId ?: return
        viewModelScope.launch {
            try {
                graph.runner.run(Action.UndoEntry(logId))
                val out = graph.runner.run(Action.AnswerCard(cur.row.cardId, rating))
                shown.value = cur.copy(logId = out.logId)
            } catch (e: CantDo) {
                undoing.line.value = UndoState(e.message.orEmpty(), null)
            }
        }
    }

    private fun notThis() {
        val cur = current() ?: return
        shown.value = null
        run(Action.Delete(Kind.STUDY_CARD, cur.row.cardId))
    }

    private fun run(action: Action) { viewModelScope.launch { undoing.run(action) } }

    private fun question(cur: Shown): StudyQuestion {
        val row = cur.row
        val from = when (row.fromKind) {
            Kind.NOTE -> row.fromAt?.let { "From your note of " + graph.clock.dayOf(it).format(DAY) }
            Kind.FINDING -> row.fromTitle?.let { "From a finding: $it" }
            else -> null
        }
        val route = if (row.fromKind == Kind.FINDING) row.fromId?.let { Route.OneThing(Kind.FINDING, it) } else null
        return StudyQuestion(
            cardId = row.cardId, text = row.question, choices = row.choices, answer = row.answer, explain = row.explain,
            from = from, fromRoute = route, chosen = cur.chosen, right = cur.chosen?.let { row.choices.getOrNull(it) == row.answer },
        )
    }

    private fun typed(s: Setting<*>): Flow<SettingItem> = graph.settings.flow(s as Setting<Any>).map { SettingItem(s, it as Any) }

    companion object {
        const val RETENTION_KEY = "study.retention"
        const val FORGOT = 1
        const val GOOD = 3
        private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
    }
}
