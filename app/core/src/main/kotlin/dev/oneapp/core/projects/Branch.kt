package dev.oneapp.core.projects

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Project
import dev.oneapp.core.text.Words

/**
 * A phrase that a growing project's notes keep returning to. phrase = its words, stemmed and lower case, the same from night to
 * night; words = as I wrote them most often, for the question and the new name; noteIds = the notes that say it, newest first.
 */
data class Branch(val phrase: String, val words: String, val noteIds: List<String>)

private const val RECENT_DAYS = 60L
private const val RECENT_MIN = 8
private const val SHARE_MIN_PERCENT = 25
private const val SHARE_MAX_PERCENT = 70
private val TOKEN = Regex("""[\p{L}\p{M}\p{N}]+""")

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
    val written = HashMap<String, MutableList<String>>()
    for (note in live) {
        val phrases = phrasesOf(tokens(note.text))
        phrases.forEach { (phrase, words) -> written.getOrPut(phrase) { mutableListOf() } += words }
        phrases.map { it.first }.distinct().forEach { byPhrase.getOrPut(it) { mutableListOf() } += note }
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
    val words = written.getValue(best.key).groupingBy { it }.eachCount().maxBy { it.value }.key
    return Branch(best.key, words.replaceFirstChar { it.uppercase() }, best.value.sortedByDescending { it.createdAt }.map { it.id })
}

/** Digits and words under three letters are never a branch: "2025", "go" and "ox" are noise. Chinese and Japanese pairs pass. */
private fun countsAsWord(word: String): Boolean = !word.all { it.isDigit() } && !(word.length < 3 && word.all { it in 'a'..'z' })

/** The words that count, each as its stem and as written. */
private fun tokens(text: String): List<Pair<String, String>> = TOKEN.findAll(text).flatMap { m ->
    val stems = Words.of(m.value)
    stems.filter(::countsAsWord).map { it to if (stems.size == 1) m.value else it }
}.toList()

/** Each word alone, and each pair of neighbouring words as "first second", as stems and as written. */
private fun phrasesOf(words: List<Pair<String, String>>): List<Pair<String, String>> =
    words + words.zipWithNext { a, b -> "${a.first} ${b.first}" to "${a.second} ${b.second}" }
