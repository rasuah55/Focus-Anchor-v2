package dev.oneapp.core.notes

import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Kind
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import kotlin.math.ln
import kotlin.math.sqrt

/** A project or topic a note can be filed under. words are the place's weighted words, scaled so their squares add up to 1. */
data class Place(val kind: Kind, val id: String, val title: String, val names: List<String>, val words: Map<String, Double>, val links: Set<String>, val lastWorkAt: Long)

data class Target(val kind: Kind, val id: String, val score: Double, val why: String)

/** filing = SURE, UNSURE or NOWHERE. */
data class Guess(val targets: List<Target>, val filing: Filing)

private val EVERYDAY = listOf(
    "home", "work", "book", "garden", "house", "study", "reading", "health", "money", "travel", "food", "music", "video", "photo", "note", "idea",
    "plan", "project", "app", "site", "blog", "school", "family", "car", "trip",
).flatMap { Words.all(it) }.toSet()

private const val DAY_MS = 24L * 60 * 60 * 1000
private const val NAME_POINTS = 6.0
private const val EVERYDAY_POINTS = 2.5
private const val LINK_POINTS = 5.0
private const val COSINE_POINTS = 5.0
private const val RECENT_POINTS = 0.5
private const val RECENT_ABOVE = 1.0
private const val PLACE_WORDS = 60
private const val SURE_AT = 5.0
private const val UNSURE_AT = 2.5
private const val MAX_TARGETS = 3

/**
 * The words of each place, for [Place.words]. A place is its texts, each with how much its words count: title and names 3,
 * purpose, plan, decisions and notes I put there 2, notes the app filed there 1. The result is in the order of [places].
 */
fun placeWords(places: List<List<Pair<String, Int>>>): List<Map<String, Double>> {
    val counts = places.map { texts ->
        texts.flatMap { (text, times) -> Words.of(text).map { it to times } }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
    }
    val having = counts.flatMap { it.keys }.groupingBy { it }.eachCount()
    return counts.map { own ->
        val raw = own.mapValues { (word, count) -> count * ln(1.0 + places.size.toDouble() / having.getValue(word)) }
        unit(raw.entries.sortedByDescending { it.value }.take(PLACE_WORDS).associate { it.key to it.value })
    }
}

/** Scaled so the squares add up to 1. */
private fun unit(weights: Map<String, Double>): Map<String, Double> {
    val length = sqrt(weights.values.sumOf { it * it })
    return if (length == 0.0) emptyMap() else weights.mapValues { it.value / length }
}

/** The note as the scores need it: its words in order, its links canonical, its weighted words. */
private class Note(val tokens: List<String>, val links: List<String>, val words: Map<String, Double>)

/** Where a note goes by rules alone. Best score 5 or more is SURE; 2.5 or more is UNSURE and still filed there; below is NOWHERE. */
fun guess(text: String, links: List<String>, places: List<Place>, now: Long): Guess {
    val ranked = scores(text, links, places, now)
    val best = ranked.firstOrNull()
    if (best == null || best.score < UNSURE_AT) return Guess(emptyList(), Filing.NOWHERE)
    val others = ranked.drop(1).filter { it.score >= SURE_AT }
    return Guess((listOf(best) + others).take(MAX_TARGETS), if (best.score >= SURE_AT) Filing.SURE else Filing.UNSURE)
}

/** Every place with a score above 0, best first. Places below 2.5 are included. */
fun scores(text: String, links: List<String>, places: List<Place>, now: Long): List<Target> {
    val note = Note(Words.all(text), links.map { Urls.canonical(it) }, weigh(Words.of(text), places))
    return places.mapNotNull { scoreOf(it, note, now) }.sortedByDescending { it.score }
}

private fun scoreOf(place: Place, note: Note, now: Long): Target? {
    val name = nameHit(place, note.tokens)
    val nameScore = name?.first ?: 0.0
    val linkScore = if (linkHit(place, note.links)) LINK_POINTS else 0.0
    val cosineScore = cosine(note.words, place.words) * COSINE_POINTS
    var score = nameScore + linkScore + cosineScore
    if (score > RECENT_ABOVE && now - place.lastWorkAt in 0..DAY_MS) score += RECENT_POINTS
    if (score <= 0.0) return null
    val why = when {
        name != null && nameScore >= linkScore && nameScore >= cosineScore -> name.second
        linkScore > 0.0 && linkScore >= cosineScore -> "Same link as in ${place.title}"
        else -> "Reads like other notes in ${place.title}"
    }
    return Target(place.kind, place.id, score, why)
}

/** The highest of the title and names that stands in the note, word for word and in order; a single everyday word is worth less. */
private fun nameHit(place: Place, tokens: List<String>): Pair<Double, String>? =
    (listOf(place.title) + place.names).mapNotNull { phrase ->
        val run = Words.all(phrase)
        if (run.isEmpty() || !tokens.containsRun(run)) null
        else (if (run.size == 1 && run[0] in EVERYDAY) EVERYDAY_POINTS else NAME_POINTS) to "Mentions $phrase"
    }.maxByOrNull { it.first }

private fun List<String>.containsRun(run: List<String>): Boolean = (0..size - run.size).any { i -> run.indices.all { this[i + it] == run[it] } }

/** A link in the note is one of the place's links, or lies under a repository link of the place (the link followed by "/"). */
private fun linkHit(place: Place, noteLinks: List<String>): Boolean {
    val own = place.links.filter { it.isNotBlank() }
    return noteLinks.any { nl -> own.any { pl -> nl == pl || nl.startsWith("$pl/") } }
}

/** The note's words, each weighted by count × ln(1 + places ÷ places that have the word), scaled to length 1. */
private fun weigh(words: List<String>, places: List<Place>): Map<String, Double> {
    val total = places.size.coerceAtLeast(1)
    val counts = words.groupingBy { it }.eachCount()
    val raw = counts.mapValues { (word, count) ->
        val having = places.count { word in it.words }.coerceAtLeast(1)
        count * ln(1.0 + total.toDouble() / having)
    }
    return unit(raw)
}

/** Cosine of two weighted word lists; 0 when either is empty. */
private fun cosine(a: Map<String, Double>, b: Map<String, Double>): Double {
    val la = sqrt(a.values.sumOf { it * it })
    val lb = sqrt(b.values.sumOf { it * it })
    if (la == 0.0 || lb == 0.0) return 0.0
    val dot = a.entries.sumOf { (word, w) -> w * (b[word] ?: 0.0) }
    return dot / (la * lb)
}
