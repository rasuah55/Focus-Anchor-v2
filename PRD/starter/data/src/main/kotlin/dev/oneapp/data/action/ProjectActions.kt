package dev.oneapp.data.action

import dev.oneapp.core.action.Action

/** The actions of areas/projects.md (P1 to P3, X1). Empty until its package is built; NoteActions is the example. Already listed in AppGraph. */
class ProjectActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = null
}
