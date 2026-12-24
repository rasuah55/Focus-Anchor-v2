package dev.oneapp.core.status

import java.time.LocalDate

private const val KEPT_DAYS = 60L

/** The status "opened": the days the app was opened, ISO dates separated by commas, the last 60 days only. */
fun openedDetail(previous: String?, today: LocalDate): String {
    val since = today.minusDays(KEPT_DAYS - 1)
    return (openedDays(previous) + today).distinct().filter { it in since..today }.sorted().joinToString(",")
}

/** The days in the status "opened". Anything that is not a date is left out. */
fun openedDays(detail: String?): List<LocalDate> =
    detail.orEmpty().split(',').mapNotNull { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }
