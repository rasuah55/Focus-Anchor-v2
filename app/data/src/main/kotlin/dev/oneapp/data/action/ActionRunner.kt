package dev.oneapp.data.action

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.data.Store

/** What happened. line = in my words, for the message with the Undo button. logId = what Undo takes back; null = nothing changed. ids = the rows made. */
/** project = the project whose timer this stopped, with time counted: its line can be written now. */
data class Outcome(val line: String, val logId: String? = null, val ids: List<String> = emptyList(), val project: String? = null)

/** Thrown when something can't be done. The message is shown as it is: "That note is gone." */
class CantDo(message: String) : Exception(message)

class Ctx(val store: Store, val by: By, val why: String?)

/** One per area, in a file of its own. Returns null when the action belongs to another area. */
fun interface ActionHandler { suspend fun run(action: Action, ctx: Ctx): Outcome? }

/** The one door for buttons, rules and the in-app AI. */
class ActionRunner(private val store: Store, private val handlers: List<ActionHandler>) {
    suspend fun run(action: Action, by: By = By.ME, why: String? = null): Outcome = store.saving {
        // A handler reads before it writes: both happen before a restore, or both after it.
        val ctx = Ctx(store, by, why)
        handlers.firstNotNullOfOrNull { it.run(action, ctx) } ?: error("No handler for ${action::class.simpleName}")
    }
}
