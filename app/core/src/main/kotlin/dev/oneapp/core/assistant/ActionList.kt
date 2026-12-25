package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.settings.Settings
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.descriptors.elementNames

/**
 * What the in-app AI may ask for, by name. A new action is not in it until someone puts it here.
 * Left out: open_finding, build_digest, bring_in (the app's own); answer_ask (a yes is mine to give); undo (could take back a protection);
 * add_photos (only I can pick a photo); back_up, send_to_desktop, clear_digests (they send my things out or remove many, and no question names them); edit_note (my words are never
 * rewritten); set_profile (what is said about me leaves the phone); answer_card (only I know how well I knew it).
 */
val AI_ACTIONS: Set<String> = setOf(
    "add_note", "file_note", "tag_sensitive", "delete", "bring_back", "mark_notes", "file_notes", "delete_notes",
    "add_project", "edit_project", "set_project_state", "set_next_step", "split_project", "link_projects", "add_decision", "edit_decision",
    "add_task", "edit_task", "set_task_state", "split_task",
    "start_countdown", "start_work", "set_reminder", "check_back", "move_reminder", "pause_timer", "resume_timer", "stop_timer", "add_time", "edit_time",
    "plan_topic", "start_topic", "edit_topic", "correct_topic", "pause_topic", "resume_topic", "stop_topic", "follow_source", "stop_source", "judge_source", "source_in_topic",
    "look_up_once", "dig_deeper", "check_now",
    "dismiss_finding", "save_finding", "link_finding", "unlink_finding", "report_finding", "more_like_this", "less_like_this", "set_taste",
    "set_opportunity", "suggest_posts", "set_post_idea", "set_post_place",
    "add_goal", "edit_goal", "add_milestone", "tick_milestone", "edit_milestone", "put_under_goal", "add_habit", "edit_habit", "tick_habit", "break_habit", "add_study", "edit_study",
    "change_setting", "save_answer",
)

/**
 * The settings AI may change. None of the others: they decide what leaves the phone, what is spent besides the two limits (whose raise is asked about),
 * what the app does alone, how long things can be brought back, or when I'm asked.
 */
val AI_SETTINGS: Set<String> = setOf(
    Settings.digestReadyAt, Settings.digestTop, Settings.todayTop, Settings.skippedLookbackDays, Settings.deadlineSoonDays, Settings.catchUpAfterDays,
    Settings.catchUpItems, Settings.outsideShare, Settings.asksShown, Settings.quietFrom, Settings.quietUntil, Settings.notifyDeadlines, Settings.notifyDigest,
    Settings.notifyBigNews, Settings.notifyTimers, Settings.bigNewsPerDay, Settings.projectSleepDays, Settings.taskListShort, Settings.countdownMinutes,
    Settings.trustHighlight, Settings.postsOpen, Settings.postSubjectDays, Settings.studyRetention, Settings.monthLimitInr, Settings.askAboveInr,
).map { it.key }.toSet()

/** Fields only the app itself fills in: not listed, and an action that sends one is dropped. */
internal val HIDDEN_FIELDS: Map<String, Set<String>> = mapOf(
    "add_note" to setOf("photoShas", "id", "outsideKey", "origin"),
    "add_project" to setOf("outsideKey"),
    "edit_project" to setOf("repoUrl", "autoTasks"),
    "file_note" to setOf("filing"),
    "start_topic" to setOf("plan"),
    "edit_topic" to setOf("plan"),
)

internal val DAY_FIELDS = setOf("doOn", "dueOn", "until", "day", "targetOn", "fromDay", "untilDay")
internal val TIME_FIELDS = setOf("dueAt", "remindAt")
internal const val AT_FORMAT = "YYYY-MM-DDTHH:mm"

/** The ACTIONS part of the understand input: one line per action, with its fields, "?" for one that may be left out. */
@OptIn(ExperimentalSerializationApi::class)
fun actionList(): String = Action.serializer().descriptor.getElementDescriptor(1).elementDescriptors
    .filter { it.serialName in AI_ACTIONS }
    .sortedBy { it.serialName }
    .joinToString("\n") { d -> "${d.serialName}(${fields(d).joinToString(", ")})" }

@OptIn(ExperimentalSerializationApi::class)
private fun fields(d: SerialDescriptor): List<String> = d.elementNames.mapIndexedNotNull { i, name ->
    if (name in HIDDEN_FIELDS[d.serialName].orEmpty()) return@mapIndexedNotNull null
    val type = d.getElementDescriptor(i)
    val optional = d.isElementOptional(i) || type.isNullable
    val value = when {
        d.serialName == "change_setting" && name == "key" -> AI_SETTINGS.joinToString("|")
        name == "at" -> AT_FORMAT
        name in DAY_FIELDS || (d.serialName == "clear_digests" && name == "before") -> "YYYY-MM-DD"
        name in TIME_FIELDS -> "HH:mm"
        else -> typeName(type)
    }
    "$name${if (optional) "?" else ""}: $value"
}

@OptIn(ExperimentalSerializationApi::class)
private fun typeName(d: SerialDescriptor): String = when (d.kind) {
    PrimitiveKind.BOOLEAN -> "true|false"
    PrimitiveKind.INT, PrimitiveKind.LONG, PrimitiveKind.DOUBLE, PrimitiveKind.FLOAT -> "number"
    SerialKind.ENUM -> d.elementNames.joinToString("|")
    StructureKind.LIST -> "[${typeName(d.getElementDescriptor(0))}]"
    else -> "text"
}
