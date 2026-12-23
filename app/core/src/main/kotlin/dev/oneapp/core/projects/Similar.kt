package dev.oneapp.core.projects

import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.DecisionState
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.NoteOrigin
import dev.oneapp.core.model.Project
import dev.oneapp.core.notes.Place
import dev.oneapp.core.text.Words
import java.time.Instant
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.sqrt

/** A project like another one, with the cosine of their words. */
data class Like(val place: Place, val cosine: Double)

/** One thing another project taught. note = a sentence of my own note, else a decision or the end reason, written as the line says it. */
data class Lesson(val projectTitle: String, val at: Long, val text: String, val fromNote: Boolean, val cosine: Double)

/** What another project offers as lessons: the project, its place (for its words), its decisions and its notes. */
class Past(val project: Project, val place: Place, val decisions: List<Decision>, val notes: List<Note>)

/** Projects like the one I am in, and what they taught (05-rules.md 2, X2.1). */
object Similar {
    const val AT = 0.25
    private const val MAX_LESSONS = 3
    private val MARKERS = listOf("worked", "didn't work", "doesn't work", "mistake", "learned", "not again")
    private val NOT_MINE = setOf(NoteOrigin.ANSWER, NoteOrigin.FINDING, NoteOrigin.POST_IDEA)

    /** Other projects at a cosine of [AT] or more, most similar first. Any state counts. */
    fun of(project: Place, others: List<Place>): List<Like> =
        others.filter { it.id != project.id }
            .map { Like(it, cosine(project.words, it.words)) }
            .filter { it.cosine >= AT }
            .sortedByDescending { it.cosine }

    /** At most three lessons from projects like [project], most similar first. */
    fun lessons(project: Place, past: List<Past>, now: Long, zone: ZoneId): List<Lesson> {
        val like = of(project, past.map { it.place }).associateBy { it.place.id }
        return past.filter { it.place.id in like }
            .flatMap { p ->
                val cosine = like.getValue(p.place.id).cosine
                val decisions = p.decisions.filter { it.state == DecisionState.STANDS && it.deletedAt == null && !it.reason.isNullOrBlank() }
                    .map { Lesson(p.project.title, it.decidedAt, "chose ${it.choice} because ${it.reason}", false, cosine) }
                val ended = p.project.endReason?.takeIf { it.isNotBlank() }
                    ?.let { listOf(Lesson(p.project.title, p.project.stateSince, it, false, cosine)) }.orEmpty()
                val notes = p.notes.filter { it.deletedAt == null && it.origin !in NOT_MINE }.mapNotNull { n ->
                    Words.sentences(n.text).firstOrNull { s -> MARKERS.any { s.contains(it, ignoreCase = true) } }
                        ?.let { Lesson(p.project.title, n.createdAt, it, true, cosine) }
                }
                decisions + ended + notes
            }
            .sortedWith(compareByDescending<Lesson> { it.cosine }.thenByDescending { it.at })
            .take(MAX_LESSONS)
    }

    /** "Balcony garden, last spring: chose clay pots because plastic cracked." A note's sentence is quoted instead. */
    fun line(l: Lesson, now: Long, zone: ZoneId): String {
        val whenWords = whenWords(l.at, now, zone)
        return if (l.fromNote) "${l.projectTitle}, $whenWords: \"${l.text}\""
        else "${l.projectTitle}, $whenWords: ${l.text.trimEnd('.')}."
    }

    /** Under 60 days as "3 weeks ago"; under a year as "last spring"; older as "in March 2025". */
    private fun whenWords(at: Long, now: Long, zone: ZoneId): String {
        val then = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val here = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(then, here)
        return when {
            days < 60 -> ago(days)
            days < 365 -> "last " + season(then.month)
            else -> "in " + then.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + then.year
        }
    }

    private fun season(m: Month): String = when (m) {
        Month.MARCH, Month.APRIL, Month.MAY -> "spring"
        Month.JUNE, Month.JULY, Month.AUGUST -> "summer"
        Month.SEPTEMBER, Month.OCTOBER, Month.NOVEMBER -> "autumn"
        else -> "winter"
    }
}

/** Cosine of two weighted word lists; 0 when either is empty. */
internal fun cosine(a: Map<String, Double>, b: Map<String, Double>): Double {
    val la = sqrt(a.values.sumOf { it * it })
    val lb = sqrt(b.values.sumOf { it * it })
    if (la == 0.0 || lb == 0.0) return 0.0
    val dot = a.entries.sumOf { (word, w) -> w * (b[word] ?: 0.0) }
    return dot / (la * lb)
}
