package dev.oneapp.core.digest

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.core.model.Digest
import dev.oneapp.core.model.DigestEntry
import dev.oneapp.core.model.DigestKind
import dev.oneapp.core.model.DigestPart
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Form
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.LogEntry
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.text.Words
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A task or an opportunity with its deadline (YYYY-MM-DD), for "Closing soon". */
data class CatchUpDue(val kind: Kind, val id: String, val title: String, val deadline: String)

/**
 * What a catch-up is made of. The night fills it from the database: the NEW findings, the tasks and opportunities with deadlines,
 * the topics' titles, the app's log. items = catchUp.items. lastOpenedAt = when a digest or catch-up was last opened.
 */
data class CatchUpInput(
    val today: LocalDate,
    val now: Long,
    val lastOpenedAt: Long,
    val items: Int,
    val due: List<CatchUpDue> = emptyList(),
    val findings: List<Finding> = emptyList(),
    val topics: Map<String, String> = emptyMap(),       // topic id -> its title
    val storyOf: Map<String, String> = emptyMap(),      // finding id -> its story; a finding without one is its own story
    val log: List<LogEntry> = emptyList(),
)

private const val CLOSING_DAYS = 7L
private const val CLOSING_MAX = 4
private const val TOPIC_LINES = 6
private const val AWAY_LINES = 3
private const val MOSTLY_MIN = 2
private const val WELCOME = "Welcome back. Here's what mattered."
private const val END = "That's all. Today's digest will be here tomorrow morning."

/** Away long enough for a catch-up: at least `after` days from the last opened digest to today. */
fun away(lastOpened: LocalDate, today: LocalDate, after: Int): Boolean = ChronoUnit.DAYS.between(lastOpened, today) >= after

/**
 * The catch-up that replaces the day's digest after a long time away (05-rules, 12). Id "back-<day>".
 * Closing soon (at most 4 and at most items), what mattered (one per story, so that both together make at most items), the rest by topic, and what the app did.
 */
fun catchUp(input: CatchUpInput): Digest {
    val closing = closing(input)
    val news = input.findings.filter { it.state == FindingState.NEW && it.deletedAt == null && it.reportedAt == null && it.foundAt >= input.lastOpenedAt }
    val closingIds = closing.map { it.id }.toSet()
    val mattered = mattered(news.filter { it.id !in closingIds }, input, (input.items - closing.size).coerceAtLeast(0))
    val matteredIds = mattered.map { it.id }.toSet()
    val topics = topicLines(news.filter { it.id !in matteredIds && it.id !in closingIds }, input.topics)
    val away = appLines(input.log.filter { it.at >= input.lastOpenedAt })
    val parts = listOf(
        DigestPart("closing", "Closing soon", closing),
        DigestPart("mattered", "What mattered", mattered.map { DigestEntry(Kind.FINDING, it.id, Form.ONE_LINE, it.title) }),
        DigestPart("topics", "The rest, by topic", topics),
        DigestPart("away", "While you were away", away),
    ).filter { it.entries.isNotEmpty() } + DigestPart("end", END, emptyList(), folded = false)
    return Digest(
        id = "back-${input.today}", kind = DigestKind.CATCH_UP, day = input.today.toString(), builtAt = input.now,
        standing = WELCOME, notice = null, parts = parts,
    )
}

/** Tasks and opportunities due today to 7 days ahead, the soonest first, at most 4 and at most items. */
private fun closing(input: CatchUpInput): List<DigestEntry> {
    val soon = input.due.mapNotNull { d ->
        val days = days(d.deadline, input.today) ?: return@mapNotNull null
        if (days !in 0..CLOSING_DAYS) null else d to days
    }
    return soon.sortedWith(compareBy({ it.second }, { it.first.id }))
        .take(minOf(CLOSING_MAX, input.items))
        .map { (d, _) -> DigestEntry(d.kind, d.id, Form.ONE_LINE, d.title, why = "closes " + Shorten.dayWords(d.deadline, input.today)) }
}

/** The most important finding of each story, so that no story is told twice. */
private fun mattered(news: List<Finding>, input: CatchUpInput, room: Int): List<Finding> =
    news.sortedWith(compareByDescending<Finding> { it.importance }.thenBy { it.id })
        .distinctBy { input.storyOf[it.id] ?: it.id }
        .take(room)

/** One line per topic with news, most news first; past the sixth one line: "And N quieter topics", which holds the rest. */
private fun topicLines(rest: List<Finding>, titles: Map<String, String>): List<DigestEntry> {
    val groups = rest.groupBy { it.topicId.orEmpty() }.entries
        .sortedWith(compareByDescending<Map.Entry<String, List<Finding>>> { it.value.size }.thenBy { it.key })
    val lines = groups.take(TOPIC_LINES).map { (key, found) ->
        val title = if (key.isEmpty()) "Your sources" else titles[key] ?: key
        val about = if (found.size >= MOSTLY_MIN) Carry.mostly(found.map { it.title }, Words.of(title).toSet())?.let { ", mostly about $it" } else null
        DigestEntry(Kind.TOPIC, key, Form.ONE_LINE, "$title · ${found.size} new${about.orEmpty()}")
    }
    val quieter = groups.drop(TOPIC_LINES)
    if (quieter.isEmpty()) return lines
    val n = quieter.size
    return lines + DigestEntry(Kind.TOPIC, "", Form.ONE_LINE, "And $n quieter ${if (n == 1) "topic" else "topics"}", groupIds = quieter.map { it.key })
}

/** At most 3 of the app's own, not undone, lines: projects put to sleep, topics resumed. The newest first. */
private fun appLines(log: List<LogEntry>): List<DigestEntry> =
    log.filter { it.by == By.APP && tellsOfAway(it) && it.undoneAt == null && it.deletedAt == null }
        .sortedWith(compareByDescending<LogEntry> { it.at }.thenBy { it.id })
        .take(AWAY_LINES)
        .map { DigestEntry(Kind.LOG, it.id, Form.ONE_LINE, it.did) }

/** A project put to sleep or woken, or a topic taken up again. The log keeps each line's action as JSON. */
private fun tellsOfAway(line: LogEntry): Boolean {
    val action = runCatching { RowJson.decodeFromString(Action.serializer(), line.action) }.getOrNull()
    return action is Action.SetProjectState || action is Action.ResumeTopic
}

private fun days(iso: String, today: LocalDate): Long? = runCatching { today.until(LocalDate.parse(iso), ChronoUnit.DAYS) }.getOrNull()
