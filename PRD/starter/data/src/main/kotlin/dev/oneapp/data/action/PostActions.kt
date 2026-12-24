package dev.oneapp.data.action

import dev.oneapp.core.action.Action

/** The actions of areas/posts.md (A1, A2). Empty until its package is built; NoteActions is the example. Already listed in AppGraph. */
class PostActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = null
}
