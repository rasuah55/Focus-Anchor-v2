package dev.oneapp.core.projects

import dev.oneapp.core.model.Fact
import dev.oneapp.core.notes.Place
import dev.oneapp.core.notes.guess
import dev.oneapp.core.text.Words

/** A finding as the guess reads it: its title, what and names as text, its links, and the topic it was found for. */
class FindingForGuess(val id: String, val text: String, val links: List<String>, val topicId: String?)

/** A project a finding may help: its place, the names its standing decisions lean on, and the topics its plan looks in. */
class LinkCandidate(val place: Place, val leansOn: List<String>, val planTopics: Set<String>)

/** A suggested link: the project, its score (3 or more) and the one line why. */
data class LinkSuggestion(val projectId: String, val score: Double, val why: String)

/** Suggests a finding for projects (05-rules.md 14): the score of filing it there, plus 6 for a name a decision leans on, plus 3 for its plan. */
object LinkGuess {
    private const val SUGGEST_AT = 3.0
    private const val LEANS_POINTS = 6.0
    private const val PLAN_POINTS = 3.0

    /** Best first. skip = projects this finding is already linked to in any state, declined and faded ones included. */
    fun suggest(finding: FindingForGuess, candidates: List<LinkCandidate>, skip: Set<String>, now: Long): List<LinkSuggestion> =
        candidates.filter { it.place.id !in skip }
            .mapNotNull { score(finding, it, now) }
            .sortedByDescending { it.score }

    private fun score(f: FindingForGuess, c: LinkCandidate, now: Long): LinkSuggestion? {
        val base = guess(f.text, f.links, listOf(c.place), now).targets.firstOrNull()
        val leans = c.leansOn.firstOrNull { leansOnHit(it, f) }
        val plan = f.topicId != null && f.topicId in c.planTopics
        val score = (base?.score ?: 0.0) + (if (leans != null) LEANS_POINTS else 0.0) + (if (plan) PLAN_POINTS else 0.0)
        if (score < SUGGEST_AT) return null
        val why = when {
            leans != null -> "Touches your choice of $leans"
            base != null -> base.why
            else -> "Found for ${c.place.title}'s plan"
        }
        return LinkSuggestion(c.place.id, score, why)
    }

    /** The first fact that holds one of these names (the project's title, its other names, what it leans on), for the row under why. */
    fun matchedFact(facts: List<Fact>, names: List<String>): String? =
        facts.firstOrNull { fact -> names.any { name -> Words.all(name).let { it.isNotEmpty() && containsRun(Words.all(fact.text), it) } } }?.text

    /** The name stands in the finding's text word for word and in order, or one of its links contains the name. */
    private fun leansOnHit(name: String, f: FindingForGuess): Boolean {
        val run = Words.all(name)
        if (run.isNotEmpty() && containsRun(Words.all(f.text), run)) return true
        return name.isNotBlank() && f.links.any { it.contains(name, ignoreCase = true) }
    }

    private fun containsRun(tokens: List<String>, run: List<String>): Boolean =
        (0..tokens.size - run.size).any { i -> run.indices.all { tokens[i + it] == run[it] } }
}
