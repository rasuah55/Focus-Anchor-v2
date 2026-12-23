package dev.oneapp.data.work

import dev.oneapp.core.at
import dev.oneapp.core.model.Tables
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.DigestBook
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import java.time.LocalDate
import java.time.LocalTime

/** The night's step "digest" (D5.1): builds the day's digest, and says so when it is later than it should be. bootedAt = when the phone last started. */
class DigestStep(private val store: Store, private val settings: SettingsBook, private val book: DigestBook, private val bootedAt: () -> Long) {
    suspend fun run(day: String) {
        book.build(day, lateLine(day))
    }

    /** Only the day's first digest can be late: a rebuild keeps the line it had (DigestBook). */
    private suspend fun lateLine(day: String): String? {
        if (store.any(Tables.digest, day) != null) return null
        val readyAt = runCatching { LocalTime.parse(settings.get(Settings.digestReadyAt)) }.getOrElse { LocalTime.parse(Settings.digestReadyAt.default) }
        val ready = store.clock.at(LocalDate.parse(day), readyAt)
        if (store.clock.now() <= ready) return null
        val plannedStart = ready - settings.get(Settings.nightLeadMinutes) * MINUTE_MS
        return if (bootedAt() > plannedStart) "Ready a little later today: the phone was off." else "Ready a little later today."
    }
}
