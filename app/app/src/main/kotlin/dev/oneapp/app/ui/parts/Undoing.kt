package dev.oneapp.app.ui.parts

import dev.oneapp.core.action.Action
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The line that says what was just done. logId: what Undo takes back; null = no button. project = whose timer it stopped: **Add a line** for it. */
data class UndoState(val line: String, val logId: String?, val project: String? = null)

/** Runs a screen's actions and keeps what was just done for the line with Undo: 6 seconds, or until the next one. */
class Undoing(private val scope: CoroutineScope, private val send: suspend (Action) -> Outcome) {
    val line = MutableStateFlow<UndoState?>(null)
    private var fading: Job? = null

    /** Null when it couldn't be done; the line then says why. */
    suspend fun run(action: Action): Outcome? = run(action, send)

    /** The same, sent another way: a reason goes along with "Not for me". */
    suspend fun run(action: Action, send: suspend (Action) -> Outcome): Outcome? {
        val out = try { send(action) } catch (e: CantDo) { show(UndoState(e.message!!, null)); return null }
        // Nothing to say, or nothing changed: the line that is there stays.
        // Taking it back says so, with no button: the line it replaces offers what is done already.
        if (out.line.isNotBlank() && (out.logId != null || action is Action.UndoEntry)) show(UndoState(out.line, out.logId, out.project))
        return out
    }

    private fun show(new: UndoState) {
        line.value = new
        fading?.cancel()
        fading = scope.launch { delay(6_000); line.value = null }
    }
}
