package dev.oneapp.core.tasks

import dev.oneapp.core.model.NoteOrigin
import java.time.LocalDate

/** When a task is made without asking me: only from what I typed myself, and only where I allowed it. */
object AutoTask {
    /** ADD = make it now; OFFER = ask me first; NOTHING = leave it alone. */
    enum class Result { ADD, OFFER, NOTHING }

    /**
     * date = the fixed date in the text, null when there is none. alone = my setting alone.addTasks: "alone", "ask" or "off".
     * What was brought over from Keep or FocusAnchor never makes a task, and neither does a date that has passed.
     */
    fun decide(date: LocalDate?, today: LocalDate, autoTasks: Boolean, alone: String, origin: NoteOrigin): Result = when {
        origin == NoteOrigin.KEEP || origin == NoteOrigin.FOCUSANCHOR -> Result.NOTHING
        date != null && date.isBefore(today) -> Result.NOTHING
        origin != NoteOrigin.TYPED -> Result.OFFER
        date != null -> when {
            autoTasks || alone == "alone" -> Result.ADD
            alone == "ask" -> Result.OFFER
            else -> Result.NOTHING
        }
        autoTasks -> Result.ADD
        else -> Result.OFFER
    }
}
