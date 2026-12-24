package dev.oneapp.data.action

import dev.oneapp.core.action.Action

/** The actions of areas/notes.md (N3). Empty until its package is built; NoteActions is the example. Already listed in AppGraph. */
class BackupActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = null
}
