package dev.oneapp.core.research

import dev.oneapp.core.model.Topic
import dev.oneapp.core.text.Words

/** A phrase that comes up in the things I read and wrote, and fits no topic yet. */
data class Found(val phrase: String, val count: Int)

/** Suggests one new area now and then, from what I wrote and read (I5.1). */
object Suggest {
    private const val MIN_THINGS = 5
    private val WORD = Regex("""[\p{L}\p{N}]+""")

    /** A phrase of 2 or 3 words with no stop word, in at least 5 things, fitting no topic (a stopped one too) and not asked before. */
    fun of(things: List<String>, topics: List<Topic>, asked: List<String>): Found? {
        val counts = HashMap<String, Int>()
        val shown = HashMap<String, String>()
        for (thing in things) {
            for ((key, text) in phrasesOf(thing).distinctBy { it.first }) {
                counts[key] = (counts[key] ?: 0) + 1
                shown.putIfAbsent(key, text)
            }
        }
        val askedKeys = asked.map { keyOf(it) }.toSet()
        val topicWords = topics.map { t -> (listOf(t.title, t.sentence) + t.plan.lookFor + t.plan.queries.map { it.text }).flatMap { Words.of(it) }.toSet() }
        return counts.entries
            .filter { it.value >= MIN_THINGS && it.key !in askedKeys }
            .filter { entry -> topicWords.none { Words.has(it, shown.getValue(entry.key)) } }
            .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenBy { shown.getValue(it.key).split(' ').size })
            ?.let { Found(shown.getValue(it.key), it.value) }
    }

    /** Runs of 2 or 3 words with no stop word and no number: (key of stems, words as written). */
    private fun phrasesOf(thing: String): List<Pair<String, String>> {
        val raw = WORD.findAll(Words.plain(thing)).map { it.value }.toList()
        val out = mutableListOf<Pair<String, String>>()
        for (n in 2..3) {
            for (i in 0..raw.size - n) {
                val run = raw.subList(i, i + n)
                if (run.any { it in Words.STOP || it.length < 2 || it.any(Char::isDigit) }) continue
                out += run.joinToString(" ") { Words.stem(it) } to run.joinToString(" ")
            }
        }
        return out
    }

    private fun keyOf(phrase: String): String = Words.all(phrase).joinToString(" ")
}
