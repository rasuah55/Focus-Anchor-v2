package dev.oneapp.data.action

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.Store

/**
 * Puts one question to me, with the action a yes would run. Returns false when it was asked before, whatever I answered: nothing is asked twice.
 * round = a word that makes it a new question, such as the month. projectId = the project it's for: while that sleeps, the question waits there.
 */
suspend fun Store.Tx.ask(kind: AskKind, title: String, why: String, action: Action, about: Pair<Kind, String>? = null, projectId: String? = null, round: String = ""): Boolean {
    val json = RowJson.encodeToString(Action.serializer(), action)
    val id = Ids.from("ask|$kind|${about?.second}|$round|$json")
    if (any(Tables.ask, id) != null) return false
    val asleep = projectId != null && get(Tables.project, projectId)?.state == ProjectState.ASLEEP
    val days = Settings.askFadeDays.parse(get(Tables.setting, Settings.askFadeDays.key)?.value)
    put(Tables.ask, Ask(id = id, kind = kind, title = title, why = why, action = json, aboutKind = about?.first, aboutId = about?.second, heldBy = projectId.takeIf { asleep },
        state = if (asleep) AskState.HELD else AskState.WAITING, createdAt = now, fadesAt = now + days * DAY_MS))
    return true
}

/** Notes that I used something. The same thing twice on a day counts once. Inside write it is taken back together with the action. */
suspend fun Store.Tx.signal(kind: SignalKind, item: Pair<Kind, String>, topicId: String? = null, sourceId: String? = null, digestId: String? = null) {
    val id = Ids.from("signal|$kind|${item.second}|${now / DAY_MS}")
    if (get(Tables.signal, id) == null) put(Tables.signal, Signal(id = id, at = now, kind = kind, itemKind = item.first, itemId = item.second, topicId = topicId, sourceId = sourceId, digestId = digestId))
}
