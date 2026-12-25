package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.ai.PostDraft
import dev.oneapp.core.model.*
import dev.oneapp.core.money.For
import dev.oneapp.core.money.Level
import dev.oneapp.core.posts.Draft
import dev.oneapp.core.posts.Likes
import dev.oneapp.core.posts.Material
import dev.oneapp.core.posts.MaterialType
import dev.oneapp.core.posts.Past
import dev.oneapp.core.posts.PostLikes
import dev.oneapp.core.posts.Places
import dev.oneapp.core.posts.Urgent
import dev.oneapp.core.posts.byRules
import dev.oneapp.core.posts.ok
import dev.oneapp.core.posts.traits
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.link
import dev.oneapp.data.action.seedPlaces
import dev.oneapp.data.query.PostMaterial
import java.time.LocalDate

/** The ideas one run made, the log line of its one write (null when it made none), and the ideas already waiting that rest on the same material. */
data class MadeIdeas(val ids: List<String>, val logId: String?, val open: List<String> = emptyList())

/**
 * Makes ideas for posts (A1.1, A1.4): gathers the material, makes ideas by rules, lets AI improve on them where it may be asked,
 * keeps what is allowed, places and times each one, and writes them with their links in one go.
 * Nothing is ever published or looked up here.
 */
class PostMaker(
    private val store: Store, private val clock: AppClock, private val ai: AiDesk, private val money: MoneyBook, private val settings: SettingsBook,
) {
    private val db = store.db
    private val material = PostMaterial(db, clock)

    /** [about] = a project, topic or words to build on; null = the week's ideas. By.APP is the night, which asks no AI at Level.TIGHT. */
    suspend fun make(about: String?, by: By): MadeIdeas {
        seedPlaces(store)
        val now = clock.now()
        val today = clock.today()
        val since = now - (if (about == null) WEEK_DAYS else QUARTER_DAYS) * DAY_MS
        val gathered = material.gather(since, about)
        val places = read(Tables.postPlace, "SELECT * FROM post_place WHERE deletedAt IS NULL").filter { it.on }.sortedBy { it.position }
        val ideas = read(Tables.postIdea, "SELECT * FROM post_idea WHERE deletedAt IS NULL")
        val likes = PostLikes.of(ideas, now)
        val subjectDays = settings.get(Settings.postSubjectDays)
        val links = read(Tables.link, "SELECT * FROM link WHERE role = 'BASED_ON' AND deletedAt IS NULL").groupBy { it.fromId }
        val past = ideas.map { idea -> Past(idea, links[idea.id].orEmpty().map { it.toId }) }
        val asked = gathered.map { it.id }.toSet()
        val open = past.filter { p -> p.idea.state == PostIdeaState.NEW && p.basedOn.any { it in asked } }.map { it.idea.id }

        val level = money.now().level
        val askAi = gathered.isNotEmpty() && !(by == By.APP && level == Level.TIGHT)
        // A used idea's subject is left out of what AI is told when a source of it has since been marked sensitive.
        val usedSince = ideas.filter { it.state == PostIdeaState.USED && (it.decidedAt ?: it.createdAt) >= now - subjectDays * DAY_MS }
            .filter { idea -> links[idea.id].orEmpty().none { material.isSensitive(it.toKind, it.toId) } }
        val fromAi = if (askAi) askedAi(gathered, places, usedSince.map { it.subject }, by) else emptyList()
        // An AI idea takes the place of the rule ideas that share one of its sources.
        val shared = fromAi.flatMap { c -> c.draft.basedOn.map { it.second } }.toSet()
        val rules = byRules(gathered, today).filter { d -> d.basedOn.none { it.second in shared } }.map { Cand(it) }

        val chosen = (fromAi + rules).distinctBy { it.draft.id }
            .filter { ok(it.draft, past, today, subjectDays) }
            .take(MAX_IDEAS)
        if (chosen.isEmpty()) return MadeIdeas(emptyList(), null, open)

        val built = chosen.map { build(it, gathered, places, likes, now, today) }
        val line = if (built.size == 1) "Came up with 1 idea for posts" else "Came up with ${built.size} ideas for posts"
        val log = store.write(by, Action.SuggestPosts(about)) {
            did = line
            for (b in built) {
                put(Tables.postIdea, b.idea)
                for (source in b.sources) link(Kind.POST_IDEA to b.idea.id, source, LinkRole.BASED_ON, by)
            }
        }
        return MadeIdeas(built.map { it.idea.id }, log, open)
    }

    /** A draft, with what AI said about it when AI wrote it. */
    private class Cand(val draft: Draft, val ai: PostDraft? = null, val aiFits: List<PostFit> = emptyList())

    private class Built(val idea: PostIdea, val sources: List<Pair<Kind, String>>)

    private suspend fun askedAi(gathered: List<Material>, places: List<PostPlace>, used: List<String>, by: By): List<Cand> {
        val input = buildString {
            appendLine("MATERIAL")
            gathered.forEachIndexed { i, m -> appendLine(materialLine(i + 1, m)) }
            appendLine()
            appendLine("PLACES")
            places.forEachIndexed { i, p -> appendLine("${i + 1}. ${p.name} · ${p.format} · ${p.shape}") }
            appendLine()
            appendLine("USED")
            used.forEach { appendLine("- $it") }
        }
        // Asked by me, the AI may use what the money has left, down to TIGHT; the night uses the usual share.
        val answer = ai.ask(Jobs.postIdeas, input, group = GROUP, what = if (by == By.APP) null else For.MINE) ?: return emptyList()
        return answer.ideas.mapNotNull { fromAi(it, gathered, places) }
    }

    /** One numbered line of MATERIAL. A finding's text is from outside, so it goes in marked. */
    private fun materialLine(n: Int, m: Material): String {
        val project = m.project?.let { " (project: $it)" }.orEmpty()
        return when (m.type) {
            MaterialType.FINDING -> "$n. Finding, from ${m.sources} source(s):\n" +
                AiRequest.outside(n, m.text.lineSequence().firstOrNull().orEmpty(), m.text.substringAfter('\n', ""))
            MaterialType.DECISION -> "$n. Decision: ${m.text}" + m.reason?.let { "; reason: $it" }.orEmpty() +
                m.rejected?.let { "; instead of: $it" }.orEmpty() + project
            MaterialType.NOTE_PROGRESS -> "$n. Progress: ${m.text}$project"
            MaterialType.NOTE_PROBLEM -> "$n. Problem: ${m.text}$project"
            MaterialType.TASK_DONE -> "$n. Finished ${m.kind.name.lowercase()}: ${m.text}$project"
            MaterialType.OLD_IDEA -> "$n. Old note: ${m.text}"
        }
    }

    /** Keeps an AI idea only when it names sources that exist and every number in it is in them. */
    private fun fromAi(p: PostDraft, gathered: List<Material>, places: List<PostPlace>): Cand? {
        val picked = p.basedOn.distinct().filter { it in 1..gathered.size }.map { gathered[it - 1] }
        if (picked.isEmpty()) return null
        val point = cut(p.point, POINT_WORDS)
        val whyNow = cut(p.whyNow, WHY_WORDS)
        val subject = p.subject.trim().split(SPACES).take(SUBJECT_WORDS).joinToString(" ")
        if (point.isEmpty() || subject.isEmpty()) return null
        val inSources = Facts.numbers(picked.joinToString(" ") { it.text })
        if (Facts.numbers("$point $whyNow").any { it !in inSources }) return null
        val oneSource = picked.any { it.type == MaterialType.FINDING && it.sources == 1 } && Facts.numbers(point).isNotEmpty()
        val draft = Draft(
            type = "ai", point = point, whyNow = whyNow,
            missing = p.missing?.trim()?.takeIf { it.isNotEmpty() } ?: if (oneSource) MISSING_ONE else null,
            basedOn = picked.map { it.kind to it.id }, fields = picked.mapNotNull { it.field }.distinct(), subject = subject,
        )
        val fits = p.fits.mapNotNull { f -> places.getOrNull(f.place - 1)?.let { PostFit(it.id, cut(f.angle, ANGLE_WORDS), f.shape.trim()) } }
        return Cand(draft, p, fits.take(MAX_FITS))
    }

    private fun build(c: Cand, gathered: List<Material>, places: List<PostPlace>, likes: Likes, now: Long, today: LocalDate): Built {
        val d = c.draft
        val sources = gathered.filter { (it.kind to it.id) in d.basedOn }
        val texts = listOf(d.point) + sources.map { it.text }
        val number = Facts.numbers(sources.joinToString(" ") { it.text }).firstOrNull()
        val rule = Urgent.of(
            text = texts.joinToString(" "),
            dates = texts.flatMap { Facts.dates(it, today) } + sources.mapNotNull { it.deadline },
            newsAt = sources.mapNotNull { it.publishedAt }.maxOrNull(),
            findingNumber = sources.any { it.type == MaterialType.FINDING && Facts.numbers(it.text).isNotEmpty() },
            now = now, today = today,
        )
        // With AI, the more urgent of its answer and the rules' counts; on a tie, the rules'.
        val (urgency, toWait) = if (c.ai != null && c.ai.urgency.ordinal < rule.first.ordinal) c.ai.urgency to c.ai.toWait else rule
        val fits = c.aiFits.ifEmpty { Places.fit(traits(d, gathered), number, Words.of(d.subject).toSet(), places, likes) }
        val idea = PostIdea(
            id = d.id, point = d.point, whyNow = d.whyNow, missing = d.missing, fits = fits, urgency = urgency, toWait = toWait,
            fields = d.fields, subject = d.subject, state = PostIdeaState.NEW, by = if (c.ai != null) WroteBy.AI else WroteBy.RULES, createdAt = now,
        )
        return Built(idea, d.basedOn)
    }

    private suspend fun <T : KeptRow> read(table: Table<T>, sql: String): List<T> = db.daoOf(table).many(RoomRawQuery(sql))

    private companion object {
        const val MAX_IDEAS = 8
        const val MAX_FITS = 4
        const val POINT_WORDS = 30
        const val WHY_WORDS = 15
        const val ANGLE_WORDS = 15
        const val SUBJECT_WORDS = 3
        const val WEEK_DAYS = 7
        const val QUARTER_DAYS = 90
        const val GROUP = "posts"
        const val MISSING_ONE = "Only one source so far: check the number."
        val SENTENCE = Regex("(?<=[.!?])\\s+")
        val SPACES = Regex("\\s+")
    }
}

/** At most [max] words: whole sentences while they fit; otherwise the first words, ending with "…". */
private fun cut(text: String, max: Int): String {
    val clean = text.trim().replace(Regex("\\s+"), " ")
    if (clean.split(" ").size <= max) return clean
    var kept = ""
    for (sentence in clean.split(Regex("(?<=[.!?])\\s+"))) {
        val next = if (kept.isEmpty()) sentence else "$kept $sentence"
        if (next.split(" ").size > max) break
        kept = next
    }
    if (kept.isNotEmpty()) return kept
    return clean.split(" ").take(max).joinToString(" ").trimEnd(',', ';', ':') + "\u2026"
}
