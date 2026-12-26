package dev.oneapp.app.ui.box

import dev.oneapp.data.query.named
import dev.oneapp.core.text.Urls
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.routeTo
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.AnswerSource
import dev.oneapp.core.model.ChatTurn
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.SearchEntry
import dev.oneapp.core.model.Tables
import dev.oneapp.core.search.Spot
import dev.oneapp.core.search.searchEntryOf
import dev.oneapp.core.text.Words
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.today
import dev.oneapp.data.AnswerState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The words and rows of the box: what was found, and an answer with where it comes from. */

internal fun hintFor(place: String?) = if (place == null) PLAIN_HINT else "Add to $place, or ask anything"

/** The title of the project or topic I'm on; other things don't change the box. */
internal suspend fun placeTitle(graph: AppGraph, here: Pair<Kind, String>): String? = when (here.first) {
    Kind.PROJECT -> graph.store.get(Tables.project, here.second)?.title
    Kind.TOPIC -> graph.store.get(Tables.topic, here.second)?.title
    else -> null
}

private val GROUPS = mapOf(
    Kind.NOTE to "Notes", Kind.PROJECT to "Projects", Kind.TOPIC to "Topics", Kind.TASK to "Tasks", Kind.DECISION to "Decisions", Kind.FINDING to "Findings",
    Kind.CHAT_TURN to "Answers", Kind.GOAL to "Goals", Kind.PHOTO to "Photos", Kind.PAGE to "Pages", Kind.SOURCE to "Sources", Kind.STUDY_CARD to "Questions",
    Kind.PROFILE_FACT to "Your profile", Kind.POST_IDEA to "Ideas for posts", Kind.HABIT to "Habits", Kind.STUDY_SUBJECT to "Study",
    Kind.MILESTONE to "Goal steps",
)

/** [hits] come best first; the best sit nearest the thumb, so groups and rows are turned upside down. */
internal suspend fun foundGroups(graph: AppGraph, words: String, hits: List<SearchEntry>): List<FoundGroup> {
    val asked = Words.plain(words).split(' ').filter { it.isNotBlank() && it !in Words.STOP }
    return hits.groupBy { it.kind }.map { (kind, of) ->
        FoundGroup(GROUPS[kind] ?: "Other", of.map { hit ->
            // A note that is only an address goes by its page's title, with the site under it.
            val page = if (hit.kind == Kind.NOTE) graph.db.noteQueries().pageTitlesOf(hit.refId).named(hit.title) else null
            FoundRow(
                title = page?.title ?: hit.title.ifBlank { "A photo" }, line = page?.let { Urls.site(it.url) } ?: matching(hit.body, asked) ?: hit.title.ifBlank { null },
                age = if (hit.at > 0) ageWords(hit.at, graph.clock.now(), graph.clock.zone()) else null, open = opens(graph, hit.kind, hit.refId),
            )
        }.reversed())
    }.reversed()
}

/** The first line that holds one of the words, from a little before the word. */
private fun matching(body: String, words: List<String>): String? {
    val lines = body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val line = lines.firstOrNull { l -> Words.plain(l).let { p -> words.any { it in p } } } ?: return lines.firstOrNull()?.take(LINE_LETTERS)
    val at = Words.plain(line).let { p -> words.map { p.indexOf(it) }.filter { it >= 0 }.min() }.coerceAtMost(line.length)
    if (at <= LEAD_LETTERS) return line.take(LINE_LETTERS)
    val from = line.indexOf(' ', at - LEAD_LETTERS).takeIf { it in 0 until at } ?: (at - LEAD_LETTERS)
    return "…" + line.substring(from).trim().take(LINE_LETTERS)
}

internal suspend fun opens(graph: AppGraph, kind: Kind, id: String): Route? = when (kind) {
    Kind.PHOTO -> graph.store.get(Tables.photo, id)?.let { Route.NoteOf(it.noteId) }
    Kind.PROFILE_FACT -> Route.Profile
    else -> routeTo(kind, id)
}

/** The screen a name stands for. The groups of settings are named as "Log and status" names them. */
internal fun routeOf(spot: Spot, today: LocalDate): Route = when (spot) {
    Spot.TODAY -> Route.Today
    Spot.TASKS -> Route.Tasks
    Spot.NOTES -> Route.Notes
    Spot.PROJECTS -> Route.Projects
    Spot.FOLLOWING -> Route.Following
    Spot.DIGEST -> Route.DigestOf(today.toString())
    Spot.OPPORTUNITIES -> Route.Opportunities
    Spot.SETTINGS, Spot.LOG -> Route.LogStatus()
    Spot.QUIET -> Route.LogStatus("Digest and notifications")
    Spot.ALONE -> Route.LogStatus("What it may do alone")
    Spot.MONEY -> Route.LogStatus("AI and money")
    Spot.BACKUP -> Route.LogStatus("Backup and desktop")
    Spot.KEYS -> Route.LogStatus("Keys for AI and search")
    Spot.PROFILE -> Route.Profile
    Spot.FINE -> Route.FineTuning
    Spot.LIKES -> Route.Likes
}

/** One kept answer. got = what only a fresh answer has: the web search to offer and what else there is. */
internal suspend fun answerCard(graph: AppGraph, turn: ChatTurn, got: AnswerState.Shown?): BoxCard.Answer = BoxCard.Answer(
    turnId = turn.id, question = turn.question, answer = turn.answer, from = turn.sources.map { source(graph, it) },
    findMore = got?.findMore,
    known = got?.known.orEmpty().map { source(graph, AnswerSource(title = it.title, kind = it.kind, id = it.id)) },
    alsoYours = got?.alsoYours.orEmpty().map { source(graph, it) },
)

/** "decision · 29 December 2026" under its title. */
private suspend fun source(graph: AppGraph, source: AnswerSource): FoundRow {
    val kind = source.kind
    val id = source.id
    if (kind == null || id == null) return FoundRow(source.title, null, null, null)
    val at = graph.store.get(Tables.of(kind), id)?.let { searchEntryOf(it) }?.at?.takeIf { it > 0 }
    val day = at?.let { graph.clock.dayOf(it) }
    val date = day?.format(DateTimeFormatter.ofPattern(if (day.year == graph.clock.today().year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
    val word = if (kind == Kind.CHAT_TURN) "answer" else kind.name.lowercase().replace('_', ' ')
    return FoundRow(source.title, listOfNotNull(word, date).joinToString(" · "), null, opens(graph, kind, id))
}

private const val LINE_LETTERS = 90
private const val LEAD_LETTERS = 30
