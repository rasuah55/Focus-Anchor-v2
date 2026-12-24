package dev.oneapp.data.action

import dev.oneapp.core.action.Action

/** The actions of areas/channels.md (I7, I8). Empty until its package is built; NoteActions is the example. Already listed in AppGraph. */
class SourceActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = null
}
