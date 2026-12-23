package dev.oneapp.core.status

import java.time.LocalDate

/**
 * What going() counts. openedDays = the days the app was opened, digestDays = the days a digest was opened, backMinutes = each time
 * I got back into a project, oldest first. missedDeadlines and waitingForYes are counts as they stand today.
 */
data class GoingFacts(
    val openedDays: List<LocalDate>,
    val digestDays: List<LocalDate>,
    val backMinutes: List<Int>,
    val missedDeadlines: Int,
    val waitingForYes: Int,
)

private const val WINDOW = 30
private const val KEPT_DAYS = 60
private const val BACK_SAMPLES = 10

/** "How it's going": the four counts, in the order of the sheet. A count with nothing behind it yet says "Not counted yet". */
fun going(f: GoingFacts, today: LocalDate): List<String> {
    val since = today.minusDays(WINDOW - 1L)
    fun inWindow(d: LocalDate) = !d.isBefore(since) && !d.isAfter(today)
    val lines = mutableListOf<String>()

    lines += if (f.openedDays.isEmpty()) "Not counted yet"
    else "Opened on ${f.openedDays.distinct().count(::inWindow)} of the last $WINDOW days"

    lines += if (f.digestDays.isEmpty()) "Not counted yet"
    else "Digests read on ${f.digestDays.distinct().count(::inWindow)} of the last $WINDOW days. Important deadlines missed: ${f.missedDeadlines}"

    val samples = f.backMinutes.takeLast(BACK_SAMPLES).sorted()
    lines += if (samples.isEmpty()) "Not counted yet" else "Back into a project in ${samples[samples.size / 2]} minutes"

    lines += "Waiting for your yes now: ${f.waitingForYes}"
    return lines
}

/** The status "opened": the days the app was opened, ISO dates separated by commas, the last 60 days only. */
fun openedDetail(previous: String?, today: LocalDate): String {
    val since = today.minusDays(KEPT_DAYS - 1L)
    return (openedDays(previous) + today).distinct().filter { !it.isBefore(since) && !it.isAfter(today) }.sorted().joinToString(",")
}

/** The days in the status "opened". Anything that is not a date is left out. */
fun openedDays(detail: String?): List<LocalDate> =
    detail.orEmpty().split(',').mapNotNull { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }
