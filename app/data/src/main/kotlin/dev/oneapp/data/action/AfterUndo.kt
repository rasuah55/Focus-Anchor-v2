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
    else -> null
}

private const val ALONE = "alone"
private const val ASK = "ask"
private const val OFF = "off"
/** These two have nothing to ask each time, so a repeated undo turns them off. */
private val NO_ASK = setOf(Settings.aloneFile.key, Settings.aloneRhythm.key)
private const val REPEATS = 2
private const val WINDOW_DAYS = 30L

/**
 * Called after an undo of something the app did alone. When I undo the same kind twice within 30 days, the app stops doing it alone:
 * "ask" (or "off" where asking isn't a choice), with one question that puts "alone" back. My own undos change nothing.
 */
suspend fun afterUndo(logId: String, ctx: Ctx) {
    val store = ctx.store
    val undone = store.any(Tables.log, logId) ?: return
    if (undone.by != By.APP) return
    val setting = aloneKey(RowJson.decodeFromString(Action.serializer(), undone.action)) ?: return
    val since = store.clock.now() - WINDOW_DAYS * DAY_MS
    val repeats = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE undo = 'DONE' AND by = 'APP' AND undoneAt >= ?") { it.bindLong(1, since) })
    val same = repeats.count { aloneKey(RowJson.decodeFromString(Action.serializer(), it.action))?.key == setting.key }
    if (same < REPEATS) return
    if (setting.parse(store.get(Tables.setting, setting.key)?.value) != ALONE) return

    val next = if (setting.key in NO_ASK) OFF else ASK
    val title = if (setting.key in NO_ASK) "You undid this twice, so I'll leave it to you." else "You undid this twice, so I'll ask first from now on."
    val back = Action.ChangeSetting(setting.key, setting.write(ALONE))
    store.write(By.APP, Action.ChangeSetting(setting.key, setting.write(next))) {
        did = "Changed: ${setting.label}"
        about = Kind.SETTING to setting.key
        put(Tables.setting, (any(Tables.setting, setting.key) ?: SettingRow(setting.key, "")).copy(value = setting.write(next), deletedAt = null))
        ask(AskKind.REPEATED_UNDO, title, "Undone twice within 30 days", back, about = Kind.SETTING to setting.key)
    }
}
