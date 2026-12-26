package dev.oneapp.app.ui.box

import androidx.compose.ui.graphics.ImageBitmap
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.log.ProjectDelete
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.core.assistant.HelpGroup
import dev.oneapp.core.assistant.LineKind
import dev.oneapp.core.assistant.Named
import dev.oneapp.core.model.Topic
import dev.oneapp.data.BoxReply

internal const val PLAIN_HINT = "Add, find or ask anything"

/** Everything the box's screen shows, with its words made. earlier = null until it is read. */
data class BoxState(
    val line: String = "",
    val hint: String = PLAIN_HINT,
    /** What the line is taken for; null = nothing typed and no photo. */
    val kind: LineKind? = null,
    val kindsOpen: Boolean = false,
    /** Where a note, link or task would go, and the day of a task. */
    val place: String? = null,
    val day: String? = null,
    val sensitive: Boolean = false,
    val menu: Boolean = false,
    /** What I picked under +: the line is that, whatever it says. */
    val adding: Adding? = null,
    val photos: List<BoxPhoto> = emptyList(),
    val busy: Boolean = false,
    val found: List<FoundGroup> = emptyList(),
    /** How many things match in all, of which [found] holds the first. */
    val total: Int = 0,
    val nothing: Boolean = false,
    val card: BoxCard? = null,
    val earlier: List<Earlier>? = null,
    val moreEarlier: Boolean = false,
    val undo: UndoState? = null,
    val connected: Boolean = true,
    /** A topic just planned, whose plan sheet is up; plans makes each sheet a new one. */
    val plan: Topic? = null,
    val plans: Int = 0,
    /** A project my line asked to delete, whose sheet is up. */
    val delete: ProjectDelete? = null,
    /** A screen my line asked for; the host goes there and says so. */
    val go: Route? = null,
)

/** A picture waiting to be saved. name = the file in the phone's photo folder; picture = null when it can't be drawn. */
data class BoxPhoto(val name: String, val picture: ImageBitmap? = null)

/** The things + adds. start = the words in front that the box's rules know it by; none for a note, which is kept as it is typed. */
enum class Adding(val word: String, val hint: String, val start: String) {
    NOTE("Note", "Write the note", ""),
    TASK("Task", "What to do, and when", "new task: "),
    REMINDER("Reminder", "Call the bank tomorrow at 10:00", "remind me "),
    PROJECT("Project", "Name of the project", "new project: "),
    HABIT("Habit", "Walk 3 times a week", "new habit: "),
}

data class FoundGroup(val name: String, val rows: List<FoundRow>)

/** A thing as a row: what it is called, one line of it, when, and the screen it opens. open = null: nowhere to go. */
data class FoundRow(val title: String, val line: String?, val age: String?, val open: Route?)

data class Earlier(val turnId: String, val question: String, val age: String)

/** also = entries that its Undo takes back with it. */
data class DoneLine(val line: String, val said: String, val logId: String?, val also: List<String> = emptyList())

/** The ways to be shown less. */
enum class Relief { DIGEST, TODAY, PAUSE }

/** done = what the tap on it did. */
data class LessChoice(val relief: Relief, val label: String, val note: String? = null, val done: DoneLine? = null)

sealed interface BoxCard {
    /** What a command did, each with its own Undo. */
    data class Done(val results: List<DoneLine>, val say: List<String>, val ideas: List<String> = emptyList()) : BoxCard
    /** Nothing has run: only a tap on the first button runs it. */
    data class Check(val id: String, val question: String, val yes: String, val no: String, val say: List<String>, val said: String) : BoxCard
    data class Which(val asked: BoxReply.Choose) : BoxCard
    /** saveLine = the words "Save as a note" keeps; null = no button. */
    data class Cant(val message: String, val saveLine: String?) : BoxCard
    data class AskSensitive(val line: String) : BoxCard
    data class Answer(
        val turnId: String, val question: String, val answer: String, val from: List<FoundRow>,
        val findMore: String? = null, val known: List<FoundRow> = emptyList(), val alsoYours: List<FoundRow> = emptyList(),
        /** The next line may follow on from it, until "New question". */
        val follows: Boolean = false,
    ) : BoxCard
    /** An answer about my day. empty = what stands there when there is no row. */
    data class Listed(val title: String, val rows: List<FoundRow>, val empty: String) : BoxCard
    data class Help(val groups: List<HelpGroup>) : BoxCard
    data class Less(val choices: List<LessChoice>) : BoxCard
    /** "bring back …": the words to narrow "Recently deleted" by. */
    data class Deleted(val words: String) : BoxCard
}

sealed interface BoxEvent {
    data class Type(val text: String) : BoxEvent
    /** Save or Go. */
    data object Go : BoxEvent
    data object Kinds : BoxEvent
    data class Kind(val kind: LineKind) : BoxEvent
    data object Sensitive : BoxEvent
    data object Plus : BoxEvent
    /** One of the things under +; null puts it back to what the words say. */
    data class Add(val what: Adding?) : BoxEvent
    data object TakePhoto : BoxEvent
    data object ChoosePhotos : BoxEvent
    data class RemovePhoto(val name: String) : BoxEvent
    data class Yes(val yes: Boolean) : BoxEvent
    data class Pick(val choice: Named) : BoxEvent
    data class UndoResult(val logId: String) : BoxEvent
    data object Undo : BoxEvent
    /** Show more, under what was found. */
    data object MoreFound : BoxEvent
    data object SaveAsNote : BoxEvent
    data class Open(val route: Route) : BoxEvent
    data class ShowAnswer(val turnId: String) : BoxEvent
    data object AllAnswers : BoxEvent
    data class SaveAnswer(val turnId: String) : BoxEvent
    data class DeleteAnswer(val turnId: String) : BoxEvent
    data class LookUp(val question: String) : BoxEvent
    data class Allow(val yes: Boolean) : BoxEvent
    data class PlanClosed(val undo: UndoState?) : BoxEvent
    data object NewQuestion : BoxEvent
    data class Relieve(val relief: Relief) : BoxEvent
    data class SetDeleteNotes(val on: Boolean) : BoxEvent
    data object ConfirmDelete : BoxEvent
    data object CancelDelete : BoxEvent
    data object Went : BoxEvent
    /** I left the box. */
    data object Leave : BoxEvent
}
