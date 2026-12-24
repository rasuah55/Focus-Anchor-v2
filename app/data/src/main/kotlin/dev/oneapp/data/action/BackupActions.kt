package dev.oneapp.data.action

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Undo
import dev.oneapp.data.work.BackupJob

/** Back up now (N3.2). The line is written after the backup is whole, and there is nothing to undo. */
class BackupActions(private val job: () -> BackupJob) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? {
        if (action !is Action.BackUp) return null
        val made = job().run()
        val line = "Backed up ${count(made.notes, "note")} and ${count(made.photos, "photo")}"
        val log = ctx.store.write(ctx.by, action, ctx.why) { did = line; undo = Undo.NEVER }
        return Outcome("Backed up", log)
    }

    private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
}
