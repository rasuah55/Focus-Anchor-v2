package dev.oneapp.data.action

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Setting
import androidx.room.RoomRawQuery

/** The setting that says how much the app may do alone for this action, or null when the action has none (U1.3). */
fun aloneKey(action: Action): Setting<String>? = when (action) {
    is Action.FileNote -> Settings.aloneFile
    is Action.EditTopic -> Settings.aloneRhythm
    is Action.SetTaste -> Settings.aloneLearn
    is Action.SetProjectState -> Settings.aloneSleep.takeIf { action.state == ProjectState.ASLEEP }
    is Action.PauseTopic -> Settings.alonePause
    is Action.AddTask -> Settings.aloneTasks
    is Action.AddDecision, is Action.EditDecision, is Action.SetNextStep -> Settings.aloneFromNotes
    else -> null
}

private const val ALONE = "alone"
private const val ASK = "ask"
private const val OFF = "off"
/** These two have nothing to ask each time, so a repeated undo turns them off. */
private val NO_ASK = setOf(Settings.aloneFile.key, Settings.aloneRhythm.key)
private const val REPEATS = 2
private const val WINDOW_DAYS = 30L

/** The action of a log line, or null when its contents went with the erased thing they were about. */
fun LogEntry.actionOrNull(): Action? = runCatching { RowJson.decodeFromString(Action.serializer(), action) }.getOrNull()

/** As [aloneKey], but a line that only asked whether to add a task made none, so taking it back says nothing about adding them alone. */
private fun aloneKeyOf(entry: LogEntry): Setting<String>? {
    val action = entry.actionOrNull() ?: return null
    return if (action is Action.AddTask && entry.aboutKind != Kind.TASK) null else aloneKey(action)
}

/**
 * Called after an undo. When I undo the same kind of thing the app did alone twice within 30 days, the app stops doing it alone:
 * "ask" (or "off" where asking isn't a choice), with one question that puts "alone" back. My own undos change nothing.
 */
suspend fun afterUndo(logId: String, ctx: Ctx) {
    val store = ctx.store
    val undone = store.any(Tables.log, logId) ?: return
    if (undone.by != By.APP) return
    val setting = aloneKeyOf(undone) ?: return
    // After "No, go on by yourself" the count starts again.
    val goneOn = store.db.daoOf(Tables.ask).many(RoomRawQuery("SELECT * FROM ask WHERE kind = 'REPEATED_UNDO' AND state = 'YES' AND aboutId = ?") {
        it.bindText(1, setting.key)
    }).maxOfOrNull { it.decidedAt ?: 0 }
    val since = maxOf(store.clock.now() - WINDOW_DAYS * DAY_MS, goneOn?.plus(1) ?: 0)
    val repeats = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE undo = 'DONE' AND by = 'APP' AND undoneAt >= ?") { it.bindLong(1, since) })
    if (repeats.count { aloneKeyOf(it)?.key == setting.key } < REPEATS) return
    if (setting.parse(store.get(Tables.setting, setting.key)?.value) != ALONE) return

    val next = if (setting.key in NO_ASK) OFF else ASK
    val title = if (setting.key in NO_ASK) "You undid this twice, so I'll leave it to you." else "You undid this twice, so I'll ask first from now on."
    val back = Action.ChangeSetting(setting.key, setting.write(ALONE))
    store.write(By.APP, Action.ChangeSetting(setting.key, setting.write(next))) {
        did = "Changed: ${setting.label}"
        about = Kind.SETTING to setting.key
        put(Tables.setting, (any(Tables.setting, setting.key) ?: SettingRow(setting.key, "")).copy(value = setting.write(next), deletedAt = null))
        ask(AskKind.REPEATED_UNDO, title, "Undone twice within 30 days", back, about = Kind.SETTING to setting.key, round = logId)
    }
}
