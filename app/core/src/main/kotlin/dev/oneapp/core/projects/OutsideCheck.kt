package dev.oneapp.core.projects

import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.DecisionState
import dev.oneapp.core.model.Place
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.text.Words
import java.net.URI

/** One search the outside check sends. decisionId = the decision that leans on it; null for a repository. */
data class OutsideQuery(val place: Place, val text: String, val decisionId: String?)

/** What a project's outside check searches for, and which results count as a change worth telling me about. */
object OutsideCheck {
    private const val MAX_NAMES = 5
    private val CHANGES = listOf(
        "discontinued", "shut down", "shutting down", "end of life", "deprecated", "archived", "removed",
        "price", "pricing", "fee", "release", "version", "launches")
    private val REPO_PATH = Regex("""^/([\w.-]+)/([\w.-]+?)(?:\.git)?(?:/.*)?$""")

    /** Newest standing decisions first; the names they lean on, up to five, each a news search. The repository, if any, is a repository search. Names that must not leave the phone are left out. */
    fun queries(decisions: List<Decision>, repoUrl: String?): List<OutsideQuery> {
        val names = decisions.filter { it.state == DecisionState.STANDS && it.deletedAt == null }
            .sortedByDescending { it.decidedAt }
            .flatMap { d -> d.leansOn.map { it to d.id } }
            .distinctBy { Words.plain(it.first).trim() }
            .take(MAX_NAMES)
        val news = names.mapNotNull { (name, decisionId) -> Outgoing.check(name)?.let { OutsideQuery(Place.NEWS, it, decisionId) } }
        val repo = repoName(repoUrl)?.let { Outgoing.check(it) }?.let { OutsideQuery(Place.REPOS, it, null) }
        return news + listOfNotNull(repo)
    }

    /** True when the title names the thing and says something changed that matters: a shutdown, a price, a release. "Printly sponsors a fair" is not a change. */
    fun isChange(title: String, name: String): Boolean {
        val words = Words.all(title)
        return contains(words, Words.all(name)) && CHANGES.any { contains(words, Words.all(it)) }
    }

    /** "owner/name" for a GitHub address, with or without its scheme; null for anything else. */
    internal fun repoName(url: String?): String? {
        val text = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val full = if (text.contains("://")) text else "https://$text"
        val uri = runCatching { URI(full) }.getOrNull() ?: return null
        if (uri.host?.lowercase()?.removePrefix("www.") != "github.com") return null
        val match = REPO_PATH.find(uri.path ?: return null) ?: return null
        return "${match.groupValues[1]}/${match.groupValues[2]}"
    }

    /** The phrase's words in a row, somewhere in the title's words. */
    private fun contains(words: List<String>, phrase: List<String>): Boolean =
        phrase.isNotEmpty() && (0..words.size - phrase.size).any { i -> words.subList(i, i + phrase.size) == phrase }
}
