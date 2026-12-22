package dev.oneapp.core.projects

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Project
import dev.oneapp.core.text.Words

/** A phrase that a growing project's notes keep returning to. phrase = its words, stemmed and lower case; noteIds = the notes that say it, newest first. */
data class Branch(val phrase: String, val noteIds: List<String>)

private const val RECENT_DAYS = 60L
private const val RECENT_MIN = 8
private const val SHARE_MIN_PERCENT = 25
private const val SHARE_MAX_PERCENT = 70

/**
 * The side branch the notes of [project] keep talking about, or null. A word or a pair of neighbouring words qualifies when
 * [splitNotes] notes or more say it, 25% to 70% of all the notes do, and 8 of them are from the last 60 days. Its words must
 * not all be in the project's title, names or purpose. Pairs win over single words; then the more notes, then alphabetical.
 */
fun branch(project: Project, notes: List<Note>, splitNotes: Int, now: Long): Branch? {
    val live = notes.filter { it.deletedAt == null }
    if (live.isEmpty()) return null
    val own = Words.of((listOf(project.title, project.purpose.orEmpty()) + project.names).joinToString(" ")).toSet()
    val byPhrase = HashMap<String, MutableList<Note>>()
    for (note in live) for (phrase in phrasesOf(Words.of(note.text).filter(::countsAsWord))) {
        byPhrase.getOrPut(phrase) { mutableListOf() } += note
    }
    val recentFrom = now - RECENT_DAYS * DAY_MS
    val fits = byPhrase.filter { (phrase, hits) ->
        phrase.split(' ').any { it !in own } &&
            hits.size >= splitNotes &&
            hits.size * 100 in live.size * SHARE_MIN_PERCENT..live.size * SHARE_MAX_PERCENT &&
            hits.count { it.createdAt >= recentFrom } >= RECENT_MIN
    }
    val best = fits.entries.sortedWith(
        compareByDescending<Map.Entry<String, List<Note>>> { ' ' in it.key }
            .thenByDescending { it.value.size }
            .thenBy { it.key }).firstOrNull() ?: return null
    return Branch(best.key, best.value.sortedByDescending { it.createdAt }.map { it.id })
}

/** Digits and words under three letters are never a branch: "2025", "go" and "ox" are noise. Chinese and Japanese pairs pass. */
private fun countsAsWord(word: String): Boolean = !word.all { it.isDigit() } && !(word.length < 3 && word.all { it in 'a'..'z' })

/** Each word alone, and each pair of neighbouring words as "first second". */
private fun phrasesOf(words: List<String>): Set<String> = words.toSet() + words.zipWithNext { a, b -> "$a $b" }
