package dev.oneapp.data.action

import dev.oneapp.core.action.Action

/** The actions of areas/research.md (R1, R3, R4). Empty until its package is built; NoteActions is the example. Already listed in AppGraph. */
class ResearchActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = null
}
