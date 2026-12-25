package dev.oneapp.data

import androidx.room.withTransaction
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.digest.Carry
import dev.oneapp.core.digest.Return
import dev.oneapp.core.digest.away
import dev.oneapp.core.digest.build
import dev.oneapp.core.digest.catchUp
import dev.oneapp.core.digest.returns
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Facts
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** logId = the returns' log entry, which Undo takes back. brought = how many came back. */
class Built(val logId: String?, val brought: Int)

private const val BACK = "Back because"
private const val AI_GROUPS = 12
private const val AI_WORDS = 16

/**
 * Makes a day's digest (D1.1, D2.1, D5.1, S1.2). Everything that moves a finding on happens in one transaction with the day's row,
 * so a crash leaves all of it or none of it, and running it again shrinks nothing twice.
 */
class DigestBook(
    private val store: Store,
    private val ideasPart: suspend (lastDigestAt: Long) -> DigestPart? = { null },
    private val ai: AiDesk? = null,
) {
    private val settings = SettingsBook(store)

    /** notice = why it is late, when it is; kept when a rebuild has none. Does nothing when the day's digest was opened or a later day exists. */
    suspend fun build(day: String, notice: String? = null): Built {
        val today = LocalDate.parse(day)
        var lastAt = 0L
        store.quiet { lastAt = lastBefore(day)?.builtAt ?: 0 }
        val ideas = ideasPart(lastAt)           // asked outside the transaction: it may take its time
        // Looked at inside the transaction: of two builds at once only one is the first, so the same words are paid for once.
        var first = false
        val built = store.db.withTransaction {
            first = store.any(Tables.digest, day) == null
            make(today, notice, ideas)
        }
        if (built != null && first) reword(day)
        return built ?: Built(null, 0)
    }

    private suspend fun make(today: LocalDate, notice: String?, ideas: DigestPart?): Built? {
        val day = today.toString()
        val old = store.any(Tables.digest, day)
        if (old != null && (old.openedAt != null || old.deletedAt != null)) return null
        var later = false
        store.quiet { later = many(Tables.digest, "SELECT * FROM digest WHERE kind = 'DAILY' AND day > ?", day).isNotEmpty() }
        if (later) return null

        val urgent = store.db.opportunityQueries().urgent(day, urgentUntil(today)).first().toSet()
        var since: Pair<LocalDate, Long>? = null
        store.quiet { since = awaySince(store.clock.zone()) }
        val gone = since?.takeIf { away(it.first, today, settings.get(Settings.catchUpAfterDays)) }
        var returned = emptyList<Return>()
        store.quiet {
            val g = gather(today, urgent)
            weighAgain(g)
            if (old == null) shrink(day)
        }
        // Only a new day brings things back, and nothing comes back while I am away.
        if (old == null && gone == null) returned = rest(today, urgent)
        val logId = if (returned.isEmpty()) null else bringBack(day, returned)
        save(today, urgent, old, notice, ideas, returned)
        if (gone != null) saveCatchUp(today, urgent, gone.second)
        return Built(logId, returned.size)
    }

    /** The last digest before this day: what was in it and is still NEW moves on, if that digest was opened. */
    private suspend fun Store.Tx.shrink(day: String) {
        val last = lastBefore(day) ?: return
        for (id in last.findingIds()) {
            val f = get(Tables.finding, id) ?: continue
            put(Tables.finding, Carry.after(f, last.openedAt != null))
        }
    }

    private suspend fun Store.Tx.lastBefore(day: String): Digest? =
        many(Tables.digest, "SELECT * FROM digest WHERE kind = 'DAILY' AND day < ? AND deletedAt IS NULL ORDER BY day DESC LIMIT 1", day).firstOrNull()

    /**
     * Picks what comes back and leaves it rested, with the return counted. The write after it shows it in full,
     * so that Undo leaves it rested.
     */
    private suspend fun rest(today: LocalDate, urgent: Set<String>): List<Return> {
        var picked = emptyList<Return>()
        val lookback = settings.get(Settings.skippedLookbackDays)
        val soon = settings.get(Settings.deadlineSoonDays)
        val most = settings.get(Settings.returnsMax)
        store.quiet {
            val g = gather(today, urgent)
            val skipped = g.findings.filter { it.state == FindingState.NEW && (it.form == Form.ONE_LINE || it.form == Form.RESTED) }
            picked = returns(skipped, g.returnFacts(skipped, store.clock.zone(), lookback, soon, most), today)
            val byId = skipped.associateBy { it.id }
            picked.forEach { r -> byId.getValue(r.id).let { put(Tables.finding, it.copy(form = Form.RESTED, cameBack = it.cameBack + 1)) } }
        }
        return picked
    }

    private suspend fun bringBack(day: String, returned: List<Return>): String? {
        val titles = returned.mapNotNull { store.get(Tables.finding, it.id)?.title }.joinToString(", ")
        return store.write(By.APP, Action.BuildDigest(day), why = titles) {
            did = "Brought back ${returned.size} ${if (returned.size == 1) "thing" else "things"} I'd skipped"
            for (r in returned) get(Tables.finding, r.id)?.let { put(Tables.finding, it.copy(form = Form.FULL)) }
        }
    }

    private suspend fun save(today: LocalDate, urgent: Set<String>, old: Digest?, notice: String?, ideas: DigestPart?, returned: List<Return>) {
        val chosen = settings.digest()
        store.quiet {
            val g = gather(today, urgent)
            // A rebuild keeps what came back this morning, unless it was undone and rests again.
            val kept = old?.parts.orEmpty().flatMap { it.entries }.filter { it.why?.startsWith(BACK) == true }
                .filter { e -> g.findings.any { it.id == e.id && it.form == Form.FULL } }.associate { it.id to it.why!! }
            val lines = kept + returned.associate { it.id to listOfNotNull(it.line, it.news).joinToString("\n") }
            val input = digestInput(g, store.clock.zone(), chosen, lines, old?.findingIds().orEmpty()).copy(posts = ideas)
            val made = build(input)
            val row = made.copy(notice = notice ?: old?.notice, parts = keepLines(made.parts, old))
            put(Tables.digest, row)
            for (id in row.findingIds()) get(Tables.finding, id)?.let { put(Tables.finding, it.copy(lastShownAt = now)) }
        }
    }

    /** A group that is the same as before keeps the line it had, so a rebuild reads the same and asks AI nothing twice. */
    private fun keepLines(parts: List<DigestPart>, old: Digest?): List<DigestPart> {
        val before = old?.parts.orEmpty().flatMap { it.entries }.filter { it.groupIds.isNotEmpty() }.associate { (it.id to it.groupIds) to it.line }
        return parts.map { p -> p.copy(entries = p.entries.map { e -> before[e.id to e.groupIds]?.let { e.copy(line = it) } ?: e }) }
    }

    /** Away: the catch-up stands in for the day's digest. The newer bins the older; one I opened today is left as it is. */
    private suspend fun saveCatchUp(today: LocalDate, urgent: Set<String>, since: Long) {
        val items = settings.get(Settings.catchUpItems)
        store.quiet {
            val made = catchUp(catchUpInput(gather(today, urgent), since, items))
            if (get(Tables.digest, made.id)?.openedAt != null) return@quiet
            many(Tables.digest, "SELECT * FROM digest WHERE kind = 'CATCH_UP' AND id != ? AND deletedAt IS NULL", made.id).forEach { bin(Tables.digest, it) }
            put(Tables.digest, made)
        }
    }

    /** group_lines only rewords the group lines, after the digest is safe. Never for sensitive topics; a doubtful line is not taken. */
    private suspend fun reword(day: String) {
        val desk = ai ?: return
        val digest = store.get(Tables.digest, day) ?: return
        val sensitivity = Sensitivity(store.db)
        val groups = digest.parts.filter { it.key != "posts" }.flatMap { it.entries }
            .filter { e -> e.groupIds.isNotEmpty() && e.kind == Kind.FINDING }
            .filter { e -> (listOf(e.id) + e.groupIds).none { sensitivity.of(Kind.FINDING, it) } }
            .take(AI_GROUPS)
        if (groups.isEmpty()) return
        val headlines = groups.map { e -> (listOf(e.id) + e.groupIds).mapNotNull { store.get(Tables.finding, it)?.title } }
        val input = headlines.withIndex().joinToString("\n\n") { (i, titles) -> "Group ${i + 1}:\n" + titles.joinToString("\n") { "- $it" } }
        val lines = desk.ask(Jobs.groupLines, input, group = "digest:$day")?.lines?.takeIf { it.size == groups.size } ?: return
        val better = groups.indices.filter { fits(lines[it], headlines[it], groups[it].line.substringBefore(' ')) }.associate { groups[it].id to lines[it].trim().trimEnd('.') }
        store.quiet {
            val now = get(Tables.digest, day)?.takeIf { it.openedAt == null } ?: return@quiet
            put(Tables.digest, now.copy(parts = now.parts.map { p -> p.copy(entries = p.entries.map { e -> better[e.id]?.let { e.copy(line = it) } ?: e }) }))
        }
    }

    /** count = the first word of the rules' line, "Six": a line that counts differently is not true. */
    private fun fits(line: String, headlines: List<String>, count: String): Boolean {
        val known = headlines.flatMap(Facts::numbers).toSet()
        return line.split(' ').any { it.equals(count, ignoreCase = true) } && line.isNotBlank() && "http" !in line && line.trim().split(' ').size <= AI_WORDS && Facts.numbers(line).all { it in known }
    }

    private fun Digest.findingIds(): Set<String> =
        parts.flatMap { it.entries }.filter { it.kind == Kind.FINDING }.flatMap { listOf(it.id) + it.groupIds }.toSet()
}
