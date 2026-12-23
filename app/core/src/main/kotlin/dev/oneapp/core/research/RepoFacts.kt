package dev.oneapp.core.research

import dev.oneapp.core.research.search.field
import dev.oneapp.core.research.search.isoMillis
import dev.oneapp.core.research.search.number
import dev.oneapp.core.research.search.obj
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What GitHub says about a repository. name = owner/name; licence = its SPDX id, null when none is given. */
data class RepoInfo(
    val name: String, val description: String?, val stars: Int, val licence: String?, val archived: Boolean, val fork: Boolean,
    val createdAt: Long?, val pushedAt: Long?,
)

/** The card lines for a repository (I1.1). */
object RepoFacts {
    /** Reads GET api.github.com/repos/{owner}/{name}. Null when the text is not a repository. */
    fun read(json: String): RepoInfo? = runCatching {
        val o = Json.parseToJsonElement(json) as? JsonObject ?: return null
        val name = o.field("full_name") ?: return null
        val stars = o.number("stargazers_count")?.toInt() ?: return null
        RepoInfo(
            name = name,
            description = o.field("description"),
            stars = stars,
            licence = o.obj("license")?.field("spdx_id")?.takeUnless { it == "NOASSERTION" },
            archived = (o["archived"] as? JsonPrimitive)?.booleanOrNull == true,
            fork = (o["fork"] as? JsonPrimitive)?.booleanOrNull == true,
            createdAt = o.field("created_at")?.let(::isoMillis),
            pushedAt = o.field("pushed_at")?.let(::isoMillis),
        )
    }.getOrNull()

    /** The care sentence: "Archived.", "Last change 3 days ago." within 90 days, else "Quiet since March." (year added when not this one). Null when the last change is not known. */
    fun careLine(r: RepoInfo, today: LocalDate): String? {
        if (r.archived) return "Archived."
        val pushed = utcDay(r.pushedAt) ?: return null
        val days = ChronoUnit.DAYS.between(pushed, today)
        if (days <= 90) return "Last change ${ago(days)}."
        val month = pushed.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        return "Quiet since $month${if (pushed.year == today.year) "" else " ${pushed.year}"}."
    }

    /** "1,240 stars · MIT licence" or "3 stars · No licence given". */
    fun detail(r: RepoInfo): String =
        "${"%,d".format(Locale.ENGLISH, r.stars)} ${if (r.stars == 1) "star" else "stars"} · ${r.licence?.let { "$it licence" } ?: "No licence given"}"

    private fun ago(days: Long): String = when {
        days <= 0 -> "today"
        days == 1L -> "1 day ago"
        else -> "$days days ago"
    }
}

/** The UTC day of an epoch-millisecond time, or null when there is none. */
internal fun utcDay(millis: Long?): LocalDate? = millis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }

/** "November 2025". */
internal fun monthYear(day: LocalDate): String = "${day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${day.year}"
