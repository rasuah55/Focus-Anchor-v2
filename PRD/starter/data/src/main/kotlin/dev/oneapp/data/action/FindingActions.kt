package dev.oneapp.data.action

import dev.oneapp.core.action.Action

/** The actions of areas/digest.md (D, L). Empty until its package is built; NoteActions is the example. Already listed in AppGraph. */
class FindingActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = null
}
