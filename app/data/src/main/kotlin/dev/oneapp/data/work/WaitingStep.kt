package dev.oneapp.data.work

import dev.oneapp.data.AiDesk
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.fadeQuestions
import java.time.LocalDate

/**
 * The night's step "waiting" (S1.5): questions that waited too long fade, then the day before's AI line is written. Both are kept
 * from doing anything twice, so a second run of the night changes nothing.
 */
class WaitingStep(private val store: Store, private val settings: SettingsBook, private val aiDesk: AiDesk) {
    suspend fun run(day: String) {
        fadeQuestions(store, settings)
        aiDesk.dayLine(LocalDate.parse(day).minusDays(1).toString())
    }
}
