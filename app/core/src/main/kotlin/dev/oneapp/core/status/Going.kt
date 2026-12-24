package dev.oneapp.core.status

import java.time.LocalDate

/**
 * What going() counts. A list that is empty, or a count that is null, means nothing to count yet: that line says "Not counted yet", never a 0.
 * openedDays: days the app was opened (status "opened"). digestDays: days a digest was read. missedDeadlines: important deadlines that passed unshown.
 * backMinutes: minutes from opening a project to the next thing done in it. waitingYes: questions waiting for a yes now.
 */
data class GoingFacts(
    val openedDays: List<LocalDate>,
    val digestDays: List<LocalDate>,
    val missedDeadlines: Int?,
    val backMinutes: List<Int>,
    val waitingYes: Int?,
)

private const val WINDOW_DAYS = 30L
private const val MIDDLE_OF = 10

/** "How it's going": four short lines, in the order of the sheet. */
fun going(f: GoingFacts, today: LocalDate): List<String> {
    val window = today.minusDays(WINDOW_DAYS - 1)..today
    val opened = f.openedDays.filter { it in window }.distinct().size
    val digests = f.digestDays.filter { it in window }.distinct().size
    val back = f.backMinutes.takeLast(MIDDLE_OF).sorted()
    return listOf(
        if (f.openedDays.isEmpty()) NOT_COUNTED else "Opened on $opened of the last 30 days",
        if (f.digestDays.isEmpty() || f.missedDeadlines == null) NOT_COUNTED
        else "Digests read on $digests of the last 30 days. Important deadlines missed: ${f.missedDeadlines}",
        if (back.isEmpty()) NOT_COUNTED else "Back into a project in ${back[back.size / 2]} minutes",
        f.waitingYes?.let { "Waiting for your yes now: $it" } ?: NOT_COUNTED,
    )
}

const val NOT_COUNTED = "Not counted yet"
