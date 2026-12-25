package dev.oneapp.core.action

import dev.oneapp.core.model.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Everything that can be done to my data, one class each. Buttons, rules and the in-app AI all go through ActionRunner.run(action, by, why),
 * which applies it in one transaction, writes the log entry and keeps what undo needs.
 *
 * What is NOT here can't be done by anyone: signing up, applying, buying, posting, sending, or going over the monthly limit.
 * Null in an Edit… action means "leave it as it is". To empty a text, pass "".
 */
@Serializable sealed interface Action {

    // ---- Notes (N1)
    @Serializable @SerialName("add_note") data class AddNote(val text: String, val url: String? = null, val photoShas: List<String> = emptyList(),
        val projectId: String? = null, val topicId: String? = null, val aboutKind: Kind? = null, val aboutId: String? = null,
        val sensitive: Boolean = false, val origin: NoteOrigin = NoteOrigin.TYPED, val id: String? = null,
        val outsideKey: String? = null) : Action   // outsideKey: "keep:<id>", "desk:<sha>"; the same thing twice adds nothing
    @Serializable @SerialName("edit_note") data class EditNote(val noteId: String, val text: String) : Action
    /** Puts photos, already copied into the photo folder as "sha.ext", after the ones the note has. */
    @Serializable @SerialName("add_photos") data class AddPhotos(val noteId: String, val shas: List<String>) : Action
    /** Puts a note under these projects and topics, and takes it out of all others. */
    @Serializable @SerialName("file_note") data class FileNote(val noteId: String, val projectIds: List<String> = emptyList(), val topicIds: List<String> = emptyList(),
        val filing: Filing = Filing.BY_ME, val updateKind: UpdateKind? = null) : Action
    /** Pins, archives or marks several notes, or one. Null = leave it as it is. */
    @Serializable @SerialName("mark_notes") data class MarkNotes(val noteIds: List<String>, val pinned: Boolean? = null, val archived: Boolean? = null,
        val sensitive: Boolean? = null) : Action
    /**
     * What FileNote does, for several notes, filed BY_ME: each is put under these projects and topics and taken out of all
     * others, as the filing sheet does it. Both lists empty = under nothing. One line in the log, one Undo.
     */
    @Serializable @SerialName("file_notes") data class FileNotes(val noteIds: List<String>, val projectIds: List<String> = emptyList(),
        val topicIds: List<String> = emptyList()) : Action
    @Serializable @SerialName("delete_notes") data class DeleteNotes(val noteIds: List<String>) : Action
    @Serializable @SerialName("tag_sensitive") data class TagSensitive(val kind: Kind, val id: String, val on: Boolean) : Action   // NOTE, TOPIC or PROJECT
    /** Works for NOTE, PHOTO, PROJECT, TOPIC, TASK, DECISION, GOAL, MILESTONE, HABIT, STUDY_SUBJECT, STUDY_CARD, TIMER, TIME_ENTRY, POST_PLACE, PROFILE_FACT, CHAT_TURN. */
    @Serializable @SerialName("delete") data class Delete(val kind: Kind, val id: String) : Action
    @Serializable @SerialName("bring_back") data class BringBack(val kind: Kind, val id: String) : Action

    // ---- Projects and decisions (P1 to P3)
    @Serializable @SerialName("add_project") data class AddProject(val title: String, val purpose: String? = null, val field: String? = null,
        val asleep: Boolean = false, val madeFromKind: Kind? = null, val madeFromId: String? = null, val outsideKey: String? = null) : Action
    @Serializable @SerialName("edit_project") data class EditProject(val projectId: String, val title: String? = null, val purpose: String? = null, val purposeReason: String? = null,
        val names: List<String>? = null, val field: String? = null, val repoUrl: String? = null, val autoTasks: Boolean? = null) : Action
    @Serializable @SerialName("set_project_state") data class SetProjectState(val projectId: String, val state: ProjectState, val reason: String? = null) : Action
    @Serializable @SerialName("set_next_step") data class SetNextStep(val projectId: String, val text: String) : Action
    @Serializable @SerialName("split_project") data class SplitProject(val projectId: String, val title: String, val noteIds: List<String>, val taskIds: List<String>) : Action
    /** One project taught me something for another. on = false takes the connection away. */
    @Serializable @SerialName("link_projects") data class LinkProjects(val fromId: String, val toId: String, val on: Boolean = true) : Action
    @Serializable @SerialName("add_decision") data class AddDecision(val projectId: String, val choice: String, val rejected: List<String> = emptyList(),
        val reason: String? = null, val leansOn: List<String> = emptyList(), val noteId: String? = null) : Action
    @Serializable @SerialName("edit_decision") data class EditDecision(val decisionId: String, val choice: String? = null, val rejected: List<String>? = null,
        val reason: String? = null, val leansOn: List<String>? = null, val state: DecisionState? = null) : Action

    // ---- Tasks (T1)
    @Serializable @SerialName("add_task") data class AddTask(val text: String, val projectId: String? = null, val parentId: String? = null, val doOn: String? = null,
        val dueOn: String? = null, val dueAt: String? = null, val minutes: Int? = null, val energy: Energy? = null, val repeat: Repeat = Repeat.NONE,
        val fromKind: Kind? = null, val fromId: String? = null) : Action
    @Serializable @SerialName("edit_task") data class EditTask(val taskId: String, val text: String? = null, val projectId: String? = null, val doOn: String? = null,
        val dueOn: String? = null, val dueAt: String? = null, val minutes: Int? = null, val energy: Energy? = null, val repeat: Repeat? = null) : Action
    @Serializable @SerialName("set_task_state") data class SetTaskState(val taskId: String, val state: TaskState) : Action
    @Serializable @SerialName("split_task") data class SplitTask(val taskId: String, val steps: List<String>) : Action

    // ---- Timers and time (T2)
    @Serializable @SerialName("start_countdown") data class StartCountdown(val minutes: Int, val label: String, val targetKind: Kind? = null, val targetId: String? = null) : Action
    @Serializable @SerialName("start_work") data class StartWork(val projectId: String) : Action
    @Serializable @SerialName("set_reminder") data class SetReminder(val at: Long, val label: String, val targetKind: Kind? = null, val targetId: String? = null) : Action
    @Serializable @SerialName("check_back") data class CheckBack(val day: String, val targetKind: Kind, val targetId: String, val label: String? = null) : Action
    /** A reminder or check back to another time. A rung one waits again: that is **Later**. */
    @Serializable @SerialName("move_reminder") data class MoveReminder(val timerId: String, val at: Long) : Action
    @Serializable @SerialName("pause_timer") data class PauseTimer(val timerId: String) : Action
    @Serializable @SerialName("resume_timer") data class ResumeTimer(val timerId: String) : Action
    /** Ends a timer. For COUNTDOWN and WORK the time so far is added to the project. */
    @Serializable @SerialName("stop_timer") data class StopTimer(val timerId: String) : Action
    @Serializable @SerialName("add_time") data class AddTime(val projectId: String, val minutes: Int, val day: String, val note: String? = null) : Action
    @Serializable @SerialName("edit_time") data class EditTime(val timeEntryId: String, val minutes: Int, val day: String? = null) : Action

    // ---- Following (R1, R2, I5 to I8)
    @Serializable @SerialName("plan_topic") data class PlanTopic(val sentence: String, val kind: TopicKind = TopicKind.INTEREST, val parentId: String? = null,
        val forKind: Kind? = null, val forId: String? = null) : Action
    @Serializable @SerialName("start_topic") data class StartTopic(val topicId: String, val plan: TopicPlan? = null) : Action
    @Serializable @SerialName("edit_topic") data class EditTopic(val topicId: String, val title: String? = null, val plan: TopicPlan? = null, val parentId: String? = null, val everyDays: Double? = null) : Action
    /** "less about mining companies": a sentence that changes the plan. */
    @Serializable @SerialName("correct_topic") data class CorrectTopic(val topicId: String, val sentence: String) : Action
    @Serializable @SerialName("pause_topic") data class PauseTopic(val topicId: String, val until: String? = null, val reason: String? = null) : Action
    @Serializable @SerialName("resume_topic") data class ResumeTopic(val topicId: String) : Action
    @Serializable @SerialName("stop_topic") data class StopTopic(val topicId: String) : Action
    /** address: a link or a name of a channel, podcast, blog or forum. */
    @Serializable @SerialName("follow_source") data class FollowSource(val address: String, val topicId: String? = null) : Action
    @Serializable @SerialName("stop_source") data class StopSource(val sourceId: String) : Action
    /** on = what the source brings stands under the topic; off = not for this topic, and the source stays followed. */
    @Serializable @SerialName("source_in_topic") data class SourceInTopic(val sourceId: String, val topicId: String, val on: Boolean) : Action
    @Serializable @SerialName("judge_source") data class JudgeSource(val sourceId: String, val rule: SourceRule) : Action
    @Serializable @SerialName("look_up_once") data class LookUpOnce(val question: String, val dig: Boolean = false) : Action
    @Serializable @SerialName("dig_deeper") data class DigDeeper(val kind: Kind, val id: String) : Action   // FINDING, TOPIC or CHAT_TURN

    // ---- Findings and digests (D1 to D5, L1, R3, X1)
    @Serializable @SerialName("open_finding") data class OpenFinding(val findingId: String) : Action   // never logged, only counted
    @Serializable @SerialName("dismiss_finding") data class DismissFinding(val findingId: String) : Action
    @Serializable @SerialName("save_finding") data class SaveFinding(val findingId: String) : Action   // becomes a note with the link
    @Serializable @SerialName("link_finding") data class LinkFinding(val findingId: String, val projectIds: List<String>, val decisionId: String? = null) : Action
    @Serializable @SerialName("unlink_finding") data class UnlinkFinding(val findingId: String, val projectId: String) : Action
    @Serializable @SerialName("report_finding") data class ReportFinding(val findingId: String, val whatIsWrong: String? = null) : Action
    @Serializable @SerialName("more_like_this") data class MoreLikeThis(val kind: Kind, val id: String) : Action
    @Serializable @SerialName("less_like_this") data class LessLikeThis(val kind: Kind, val id: String) : Action
    @Serializable @SerialName("set_taste") data class SetTaste(val tasteId: String, val weight: Double?) : Action   // null = let the app decide again
    @Serializable @SerialName("build_digest") data class BuildDigest(val day: String) : Action
    @Serializable @SerialName("clear_digests") data class ClearDigests(val before: String) : Action   // digests of days before this one go to the bin; their findings stay

    // ---- Opportunities (O1, O2)
    @Serializable @SerialName("set_opportunity") data class SetOpportunity(val findingId: String, val state: OppState) : Action
    @Serializable @SerialName("set_profile") data class SetProfile(val key: String, val label: String, val value: String, val words: List<String> = emptyList()) : Action

    // ---- Ideas for posts (A1, A2)
    @Serializable @SerialName("suggest_posts") data class SuggestPosts(val about: String? = null) : Action
    @Serializable @SerialName("set_post_idea") data class SetPostIdea(val ideaId: String, val state: PostIdeaState) : Action
    @Serializable @SerialName("set_post_place") data class SetPostPlace(val placeId: String? = null, val name: String, val format: String, val account: String? = null,
        val subjects: List<String> = emptyList(), val shape: String = "", val on: Boolean = true) : Action

    // ---- Goals, habits, study (H1 to H3)
    @Serializable @SerialName("add_goal") data class AddGoal(val title: String, val why: String? = null, val targetOn: String? = null, val milestones: List<String> = emptyList(),
        val madeFromKind: Kind? = null, val madeFromId: String? = null) : Action
    @Serializable @SerialName("edit_goal") data class EditGoal(val goalId: String, val title: String? = null, val why: String? = null, val targetOn: String? = null, val state: GoalState? = null) : Action
    @Serializable @SerialName("add_milestone") data class AddMilestone(val goalId: String, val title: String) : Action
    @Serializable @SerialName("tick_milestone") data class TickMilestone(val milestoneId: String, val done: Boolean) : Action
    @Serializable @SerialName("edit_milestone") data class EditMilestone(val milestoneId: String, val title: String) : Action
    @Serializable @SerialName("put_under_goal") data class PutUnderGoal(val goalId: String, val kind: Kind, val id: String, val on: Boolean = true) : Action
    @Serializable @SerialName("add_habit") data class AddHabit(val title: String, val times: Int = 4, val windowDays: Int = 7, val remindAt: String? = null, val goalId: String? = null, val projectId: String? = null) : Action
    @Serializable @SerialName("edit_habit") data class EditHabit(val habitId: String, val title: String? = null, val times: Int? = null, val windowDays: Int? = null, val remindAt: String? = null) : Action
    @Serializable @SerialName("tick_habit") data class TickHabit(val habitId: String, val day: String, val done: Boolean) : Action
    @Serializable @SerialName("break_habit") data class BreakHabit(val habitId: String, val fromDay: String, val untilDay: String) : Action
    @Serializable @SerialName("add_study") data class AddStudy(val title: String, val forKind: Kind? = null, val forId: String? = null) : Action
    @Serializable @SerialName("edit_study") data class EditStudy(val subjectId: String, val title: String? = null, val on: Boolean? = null, val perDay: Int? = null, val remindAt: String? = null) : Action
    @Serializable @SerialName("answer_card") data class AnswerCard(val cardId: String, val rating: Int, val ms: Long = 0) : Action

    // ---- The app itself (U1, X1, S3, C1, N2, N3)
    @Serializable @SerialName("answer_ask") data class AnswerAsk(val askIds: List<String>, val yes: Boolean) : Action
    @Serializable @SerialName("undo") data class UndoEntry(val logId: String) : Action
    @Serializable @SerialName("change_setting") data class ChangeSetting(val key: String, val value: String) : Action
    @Serializable @SerialName("save_answer") data class SaveAnswer(val chatTurnId: String) : Action
    @Serializable @SerialName("back_up") data object BackUp : Action
    @Serializable @SerialName("send_to_desktop") data object SendToDesktop : Action
    /** One batch from a file I brought in. from = "Keep", "FocusAnchor", "projects" or "interests"; count = things in this batch. The importer writes the rows itself, with their own dates. */
    @Serializable @SerialName("bring_in") data class BringIn(val from: String, val count: Int) : Action
    @Serializable @SerialName("check_now") data class CheckNow(val topicId: String? = null) : Action
}
