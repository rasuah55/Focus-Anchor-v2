package dev.oneapp.data.action

import dev.oneapp.core.action.Action

/** The actions of areas/topics.md (R2, I5, I6). Empty until its package is built; NoteActions is the example. Already listed in AppGraph. */
class TopicActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = null
}
