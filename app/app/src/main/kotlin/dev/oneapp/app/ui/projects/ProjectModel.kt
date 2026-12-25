package dev.oneapp.app.ui.projects

import dev.oneapp.data.query.named
import dev.oneapp.core.text.Urls
import dev.oneapp.data.query.Sensitivity
import java.time.LocalDateTime
import dev.oneapp.data.action.linkId
import dev.oneapp.core.tasks.ProjectName
import dev.oneapp.core.tasks.QuickLine
import dev.oneapp.core.notes.decisionTyped
import dev.oneapp.app.ui.tasks.minutesWords
import dev.oneapp.app.ui.tasks.quickChips
import dev.oneapp.app.ui.tasks.addTyped
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.kindsOf
import dev.oneapp.core.notes.looksFinished
import dev.oneapp.core.notes.noteKind
import dev.oneapp.core.projects.ReturnFacts
import dev.oneapp.core.projects.summary
import dev.oneapp.core.today
import dev.oneapp.data.action.actionOrNull
import dev.oneapp.data.query.ProjectCounts
import dev.oneapp.data.query.ProjectQueries
import dev.oneapp.data.query.SplitRow
import dev.oneapp.data.query.returnFacts
import dev.oneapp.data.work.InShort
import dev.oneapp.data.work.ReposStep
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The next step as the page shows it. line = as it stands among the top lines; guess is null when I wrote the step myself. */
data class NextLine(val text: String, val line: String, val guess: String?)

/** A problem that is open until a note says it is solved. part = the words of the problem. */
data class ProblemLine(val noteId: String, val part: String)

data class DecisionItem(
    val id: String, val choice: String, val rejected: String? = null, val reason: String? = null, val date: String = "",
    val standing: Boolean = true, val since: List<String> = emptyList(), val note: String? = null,
    /** "instead of" and "because" without those words, for **Change**. */
    val instead: String = "", val why: String = "",
    /** "From your note of 2 June", and the note it opens. */
    val from: String? = null, val noteId: String? = null,
)
data class TaskItem(val id: String, val text: String, val muted: String, val minutes: String? = null)
data class NoteItem(val id: String, val text: String, val muted: String)
/** why = what its link to this project says. */
data class FindingItem(val id: String, val title: String, val muted: String, val why: String = "")

/** The night's question about a side branch, with what the sheet ticks: ids and the words of each. */
data class SplitOffer(val askId: String, val question: String, val why: String, val name: String, val notes: List<Pair<String, String>>, val tasks: List<Pair<String, String>>)

enum class Part { DECISIONS, TASKS, NOTES, FINDINGS, TIME }

/** Everything the project page shows, ready to draw. lines are the top lines of the tier, the next step and the problems among them. */
data class ProjectPage(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val id: String = "",
    val title: String = "",
    val project: Project? = null,
    val lines: List<String> = emptyList(),
    /** The whole text of each line that was cut. */
    val whole: Map<String, String> = emptyMap(),
    val inShort: InShort = InShort(),
    val next: NextLine? = null,
    val problems: List<ProblemLine> = emptyList(),
    /** What stands behind "N more". */
    val moreProblems: List<ProblemLine> = emptyList(),
    val moreChanges: List<String> = emptyList(),
    val newestNote: String? = null,
    val looksFinished: List<TaskItem> = emptyList(),
    val split: SplitOffer? = null,
    val splits: List<SplitRow> = emptyList(),
    val earlier: List<String> = emptyList(),
    val counts: ProjectCounts? = null,
    val decisions: List<DecisionItem> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val doneTasks: List<TaskItem> = emptyList(),
    val notes: List<NoteItem> = emptyList(),
    val findings: List<FindingItem> = emptyList(),
    val sensitive: Boolean = false,
    val marked: Sensitivity.Why? = null,
    /** The outside check of this project is running. */
    val checking: Boolean = false,
    /** "Outside changes not checked since 3 October." */
    val unchecked: String? = null,
    val ended: String? = null,
    /** What changed last in the project's repository. */
    val repo: List<String> = emptyList(),
    val undo: UndoState? = null,
) {
    val state: ProjectState get() = project?.state ?: ProjectState.ACTIVE
}

sealed interface ProjectEvent {
    data object Start : ProjectEvent
    /** **Use AI for this**: my yes for a sensitive project. */
    data object UseAi : ProjectEvent
    data class SetNext(val text: String) : ProjectEvent
    data object NotThis : ProjectEvent
    data class Solved(val problem: ProblemLine) : ProjectEvent
    data class TickOff(val taskId: String) : ProjectEvent
    data class AddLine(val text: String) : ProjectEvent
    data class AddTask(val text: String) : ProjectEvent
    /** The box of a finished task. */
    data class Untick(val taskId: String) : ProjectEvent
    /** **Not for this project**. */
    data class NotFor(val findingId: String) : ProjectEvent
    data class ShowMore(val part: Part) : ProjectEvent
    data object Undo : ProjectEvent
    data class AddDecision(val choice: String) : ProjectEvent
    /** rejected and reason: null leaves what is there, empty takes it away. */
    data class ChangeDecision(val decisionId: String, val choice: String, val rejected: List<String>? = null, val reason: String? = null) : ProjectEvent
    data class ReplaceDecision(val decisionId: String, val choice: String) : ProjectEvent
    data class WithdrawDecision(val decisionId: String) : ProjectEvent
    data class DeleteDecision(val decisionId: String) : ProjectEvent
    data class End(val state: ProjectState, val reason: String?) : ProjectEvent
    data object Reopen : ProjectEvent
    data object PutToSleep : ProjectEvent
    data class Rename(val name: String) : ProjectEvent
    data class Settings(val names: String, val field: String, val repo: String, val autoTasks: Boolean, val sensitive: Boolean) : ProjectEvent
    data class SetPurpose(val text: String, val reason: String?) : ProjectEvent
    data class Split(val name: String, val noteIds: List<String>, val taskIds: List<String>) : ProjectEvent
    data class KeepBranch(val askId: String) : ProjectEvent
}

private val NOT_ACTED_ON = setOf(NoteOrigin.KEEP, NoteOrigin.FOCUSANCHOR, NoteOrigin.FILE, NoteOrigin.ANSWER, NoteOrigin.FINDING, NoteOrigin.POST_IDEA)

/**
 * One project's page (P2.1, P2.3, P3.1). Opening a sleeping project wakes it, by the app, so coming back counts; wake = false
 * when only one of its decisions is shown. A line I add here runs through the same effects as a note filed anywhere.
 */
class ProjectModel(private val graph: AppGraph, private val id: String, wake: Boolean = true) : ViewModel() {
    private val dao: ProjectQueries = graph.db.projectQueries()
    private val skipped = MutableStateFlow(0)
    private val shown = MutableStateFlow(emptyMap<Part, Int>())
    private val acts = Undoing(viewModelScope) { graph.runner.run(it) }
    /** Counts the answers of the AI: they are kept beside the tables the page watches. */
    private val asked = MutableStateFlow(0)

    /** Emits whenever any part of this project changes. */
    private val changed: Flow<Unit> = merge(
        dao.page(id).map { }, dao.counts(id).map { }, dao.taskList(id, PAGE).map { }, dao.decisionList(id, PAGE).map { },
        dao.noteList(id, PAGE).map { }, graph.db.noteQueries().pageTitles().map { }, dao.findingList(id, PAGE).map { }, dao.splitAsk(id).map { }, asked.map { },
        graph.status.all().map { rows -> rows.filter { it.id == "repo:$id" || it.id == "release:$id" } }.distinctUntilChanged().map { },
    )

    val state: StateFlow<ProjectPage> = combine(changed, skipped, shown, acts.line, graph.outsideRun.checking) { _, skip, more, u, busy ->
        build(skip, more).copy(undo = u, checking = id in busy)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProjectPage())

    init {
        // Leaving lastWorkAt alone keeps "Last here" true.
        if (wake) viewModelScope.launch {
            if (dao.project(id)?.state == ProjectState.ASLEEP) graph.runner.run(Action.SetProjectState(id, ProjectState.ACTIVE), By.APP, "You opened it")
            graph.outsideRun.opened(id)
            askInShort(yes = false)
        }
    }

    fun on(event: ProjectEvent) {
        when (event) {
            ProjectEvent.UseAi -> viewModelScope.launch { askInShort(yes = true) }
            ProjectEvent.Start -> { skipped.value = 0; run(Action.StartWork(id)) }
            is ProjectEvent.SetNext -> { skipped.value = 0; run(Action.SetNextStep(id, event.text)) }
            ProjectEvent.NotThis -> skipped.update { it + 1 }
            is ProjectEvent.Solved -> run(Action.AddNote(text = "Solved: ${event.problem.part}", aboutKind = Kind.NOTE, aboutId = event.problem.noteId))
            is ProjectEvent.TickOff -> run(Action.SetTaskState(event.taskId, TaskState.DONE))
            is ProjectEvent.AddLine -> addLine(event.text)
            is ProjectEvent.AddTask -> if (event.text.isNotBlank()) viewModelScope.launch { addTask(event.text.trim()) }
            is ProjectEvent.Untick -> run(Action.SetTaskState(event.taskId, TaskState.OPEN))
            is ProjectEvent.NotFor -> run(Action.UnlinkFinding(event.findingId, id))
            is ProjectEvent.ShowMore -> shown.update { it + (event.part to (it[event.part] ?: PAGE) + PAGE) }
            ProjectEvent.Undo -> acts.line.value?.logId?.let { run(Action.UndoEntry(it)) }
            is ProjectEvent.AddDecision -> decisionTyped(event.choice.trim()).let { run(Action.AddDecision(id, it.choice, it.rejected, it.reason)) }
            is ProjectEvent.ChangeDecision -> run(Action.EditDecision(event.decisionId, choice = event.choice.trim(), rejected = event.rejected, reason = event.reason?.trim()))
            is ProjectEvent.ReplaceDecision -> decisionTyped(event.choice.trim()).let {
                run(Action.EditDecision(event.decisionId, choice = it.choice, rejected = it.rejected, reason = it.reason, state = DecisionState.REPLACED))
            }
            is ProjectEvent.WithdrawDecision -> run(Action.EditDecision(event.decisionId, state = DecisionState.WITHDRAWN))
            is ProjectEvent.DeleteDecision -> run(Action.Delete(Kind.DECISION, event.decisionId))
            is ProjectEvent.End -> run(Action.SetProjectState(id, event.state, event.reason?.trim()?.takeIf { it.isNotEmpty() }))
            ProjectEvent.Reopen -> run(Action.SetProjectState(id, ProjectState.ACTIVE))
            ProjectEvent.PutToSleep -> run(Action.SetProjectState(id, ProjectState.ASLEEP))
            is ProjectEvent.Rename -> run(Action.EditProject(id, title = event.name))
            is ProjectEvent.Settings -> settings(event)
            is ProjectEvent.SetPurpose -> run(Action.EditProject(id, purpose = event.text.trim(), purposeReason = event.reason?.trim()?.takeIf { it.isNotEmpty() }))
            is ProjectEvent.Split -> run(Action.SplitProject(id, event.name, event.noteIds, event.taskIds))
            is ProjectEvent.KeepBranch -> run(Action.AnswerAsk(listOf(event.askId), false))
        }
    }

    /** The projects a typed task can name. */
    private var names = emptyList<ProjectName>()

    /** The words a line of **Add a task** will set, as Tasks shows them. */
    fun chipsFor(line: String): List<String> {
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(graph.clock.now()), graph.clock.zone())
        return quickChips(line, now, graph.clock.today(), names)
    }

    /** As Tasks reads it, into this project unless the line names another. */
    private suspend fun addTask(line: String) {
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(graph.clock.now()), graph.clock.zone())
        val named = QuickLine.parse(line, now, names).projectId
        addTyped(graph, line, names, { acts.run(it) }, projectId = named ?: id)
    }

    private fun settings(e: ProjectEvent.Settings) {
        val p = state.value.project ?: return
        val names = e.names.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (names != p.names || e.field.trim() != p.field.orEmpty() || e.repo.trim() != p.repoUrl.orEmpty() || e.autoTasks != p.autoTasks) {
            run(Action.EditProject(id, names = names, field = e.field.trim(), repoUrl = e.repo.trim(), autoTasks = e.autoTasks))
        }
        if (e.sensitive != p.sensitive) run(Action.TagSensitive(Kind.PROJECT, id, e.sensitive))
    }

    /** A line typed here belongs to this project, is filed under it with its kind, and its effects run as for any note. */
    private fun addLine(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val noteId = Ids.new()
            acts.run(Action.AddNote(clean, projectId = id, id = noteId)) ?: return@launch
            graph.runner.run(Action.FileNote(noteId, projectIds = listOf(id), filing = Filing.BY_ME, updateKind = noteKind(clean)))
            graph.updateEffects.applyUpdate(noteId)
        }
    }

    private suspend fun askInShort(yes: Boolean) {
        graph.backSummary.ask(id, yes)
        asked.update { it + 1 }
    }

    private fun run(action: Action) {
        viewModelScope.launch { acts.run(action) }
    }

    private suspend fun build(skip: Int, more: Map<Part, Int>): ProjectPage {
        val facts = dao.returnFacts(id) ?: return ProjectPage(loading = false, missing = true, id = id)
        val p = facts.project
        val now = graph.clock.now()
        val zone = graph.clock.zone()
        val today = graph.clock.today()
        fun limit(part: Part) = more[part] ?: PAGE
        fun day(at: Long) = dayText(at, zone, today)
        val s = summary(facts, today, zone, skip)
        val counts = dao.counts(id).first()
        names = dao.list(Int.MAX_VALUE).first().map { ProjectName(it.id, it.title) }
        val tasks = dao.taskList(id, limit(Part.TASKS)).first()
        val (done, open) = tasks.filter { it.state != TaskState.DROPPED }.partition { it.state == TaskState.DONE }
        return ProjectPage(
            loading = false, id = id, title = p.title, project = p, lines = s.lines,
            whole = s.lines.zip(s.whole).filter { it.first != it.second }.toMap(), inShort = graph.backSummary.show(id),
            next = s.next?.let { NextLine(it.text, it.line, it.guess) },
            problems = s.problems.map { ProblemLine(it.noteId, it.part) },
            moreProblems = s.moreProblems.map { ProblemLine(it.noteId, it.part) }, moreChanges = s.moreChanges,
            newestNote = facts.notes.firstOrNull { it.aboutId == null }?.id,
            looksFinished = finished(facts, now),
            split = splitOffer(facts),
            splits = dao.splits(id),
            earlier = dao.history(id).filter { it.what == ChangeKind.PURPOSE }.map { c ->
                "Before: ${c.before} (until ${day(c.at)})." + c.reason?.let { " Because ${it.replaceFirstChar(Char::lowercase).trimEnd('.')}." }.orEmpty()
            },
            counts = counts,
            decisions = dao.decisionList(id, limit(Part.DECISIONS)).first().map { d -> item(d, facts, ::day) },
            tasks = open.map { t ->
                TaskItem(t.id, t.text, t.dueOn?.let { "Due ${day(LocalDate.parse(it).atStartOfDay(zone).toInstant().toEpochMilli())}" }.orEmpty(), t.minutes?.let(::minutesWords))
            },
            doneTasks = done.map { TaskItem(it.id, it.text, "") },
            notes = dao.noteList(id, limit(Part.NOTES)).first().map { n ->
                val page = if (n.title == null) graph.db.noteQueries().pageTitlesOf(n.id).named(n.text) else null
                NoteItem(n.id, page?.title ?: n.text.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty(),
                    listOfNotNull(page?.let { Urls.site(it.url) }, day(n.createdAt)).joinToString(" · "))
            },
            findings = dao.findingList(id, limit(Part.FINDINGS)).first().map {
                FindingItem(it.id, it.title, day(it.foundAt), graph.store.get(Tables.link, linkId(it.id, id, LinkRole.HELPS))?.why.orEmpty())
            },
            sensitive = p.sensitive,
            marked = Sensitivity(graph.db).why(Kind.PROJECT, id),
            repo = ReposStep.lines(graph.status, p, now, zone),
            unchecked = graph.outsideRun.missedSince(id)?.let { "Outside changes not checked since ${day(it)}." },
            ended = when (p.state) {
                ProjectState.FINISHED -> "Finished on ${day(p.stateSince)}."
                ProjectState.DROPPED -> "Dropped on ${day(p.stateSince)}."
                else -> null
            },
        )
    }

    /** Open tasks that a line of the last 7 days sounds done with. Worked out each time, never stored. */
    private fun finished(facts: ReturnFacts, now: Long): List<TaskItem> = facts.notes
        .filter { it.aboutId == null && it.origin !in NOT_ACTED_ON && it.createdAt >= now - LOOKS_DAYS * DAY_MS }
        .flatMap { n -> kindsOf(n.text).filter { it.first == UpdateKind.PROGRESS }.mapNotNull { looksFinished(it.second, facts.tasks) } }
        .distinctBy { it.id }.map { TaskItem(it.id, it.text, "") }

    private suspend fun item(d: Decision, facts: ReturnFacts, day: (Long) -> String): DecisionItem {
        val note = when (d.state) {
            DecisionState.STANDS -> null
            DecisionState.REPLACED -> facts.decisions.firstOrNull { it.id == d.replacedById }?.let { "Replaced on ${day(it.decidedAt)} by: ${it.choice}" }
            DecisionState.WITHDRAWN -> dao.linesAbout(d.id)
                .firstOrNull { (it.actionOrNull() as? Action.EditDecision)?.state == DecisionState.WITHDRAWN }?.let { "Withdrawn on ${day(it.at)}." }
        }
        val source = d.noteId?.let { graph.store.get(Tables.note, it) }?.takeIf { it.deletedAt == null }
        return DecisionItem(
            d.id, d.choice, d.rejected.takeIf { it.isNotEmpty() }?.let { "instead of ${it.joinToString(" and ")}" }, d.reason?.let { "because $it" },
            day(d.decidedAt), d.state == DecisionState.STANDS,
            facts.changes.filter { it.decisionId == d.id }.map { "Since then: ${it.title} (${day(it.at)}, ${it.site})" }, note,
            instead = d.rejected.joinToString(" and "), why = d.reason.orEmpty(),
            from = source?.let { "From your note of ${day(it.createdAt)}" }, noteId = source?.id,
        )
    }

    private suspend fun splitOffer(facts: ReturnFacts): SplitOffer? {
        val ask = dao.splitAsk(id).first().firstOrNull() ?: return null
        val action = runCatching { RowJson.decodeFromString(Action.serializer(), ask.action) }.getOrNull() as? Action.SplitProject ?: return null
        return SplitOffer(
            ask.id, ask.title, ask.why, action.title,
            facts.notes.filter { it.id in action.noteIds }.map { it.id to it.text.lines().first().trim() },
            facts.tasks.filter { it.id in action.taskIds }.map { it.id to it.text },
        )
    }

    private companion object {
        const val PAGE = 50
        const val LOOKS_DAYS = 7L
    }
}

/** "3 October", with the year only when it isn't this one. */
fun dayText(at: Long, zone: ZoneId, today: LocalDate): String {
    val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    return day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
}
