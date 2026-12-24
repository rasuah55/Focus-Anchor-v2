package dev.oneapp.data.action

import dev.oneapp.core.action.Action

/** The actions of areas/assistant.md (S1.5, S3, U1, settings). Empty until its package is built; NoteActions is the example. Already listed in AppGraph. */
class AppActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = null
}
