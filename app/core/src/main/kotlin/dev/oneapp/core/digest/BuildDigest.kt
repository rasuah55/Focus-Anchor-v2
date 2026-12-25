package dev.oneapp.core.digest

import dev.oneapp.core.model.*
import dev.oneapp.core.research.Weigh
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

private const val TOP_SOON_DAYS = 3L        // a deadline this close goes on top, whatever else
private const val SOON_DAYS = 7L            // a deadline this close is never held back
private const val SOURCE_TOP_MAX = 2        // no third finding of one source on top
private const val OUTSIDE_FROM = 10         // outside my reading starts at ten entries
private const val OUTSIDE_CONFIRMS = 3      // a story from general feeds with this many independent sources
private const val SKIPPED_WEIGHT = -0.15    // topics I usually skip
private const val WEEKLY_DAYS = 7.0         // a plan this long waits for the topic's weekday
private const val DAY_BEFORE = 1L

/** The text of an outside pick (05-rules, 10, step 7). */
const val OUTSIDE_WHY = "Outside your usual reading"

private const val QUIET_LINE = "A quiet day. Nothing new worth your time."
private const val END_LINE = "That's everything for today."

/**
 * Arranges one day's digest (05-rules, 10). Pure: the same input gives the same digest. Nothing that was found is left out:
 * what is not on top is in a section, and what is in a section is counted in its line.
 */
fun build(input: DigestInput): Digest {
    val today = input.day
    val live = input.candidates.filter { isLive(it, input) }
    val ordered = live.sortedWith(BEST)
    val shown = ordered.filter { isShownToday(it, input) }
    val top = pickTop(shown, input)
    val topIds = top.map { it.finding.id }.toSet()
    val rest = shown.filter { it.finding.id !in topIds }
    val marked = outside(rest, shown.size, input)
    val weights = shown.groupBy { placementKey(it, input, marked) }   // with top: the app's order counts everything I found
    val placement = rest.groupBy { placementKey(it, input, marked) }
    val order = sectionOrder(weights, input)
    val sections = order.mapNotNull { key -> if (key == POSTS) postsPart(input) else sectionPart(key, placement[key].orEmpty(), input, marked) }

    val parts = buildList {
        if (top.isNotEmpty()) add(DigestPart("top", "Most important", top.map { entry(it, today, it.returnLine) }, folded = false))
        dayPart(input.dayItems)?.let { add(it) }
        addAll(sections)
        add(DigestPart("end", if (shown.isEmpty()) QUIET_LINE else END_LINE, emptyList(), folded = false))
    }
    return Digest(
        id = today.toString(), kind = DigestKind.DAILY, day = today.toString(), builtAt = input.now,
        standing = standing(live, input, worth = top.count { !Carry.dueSoon(it.finding.deadline, today) }, quiet = shown.isEmpty()), parts = parts,
    )
}

/** Blend first, then id: the order everything is arranged by. */
private val BEST: Comparator<DigestCandidate> = compareByDescending<DigestCandidate> { it.blend }.thenBy { it.finding.id }

/**
 * NEW, not deleted or reported, and not rested. A finding that comes back is in digests again, whatever its form,
 * and an urgent opportunity moves up read or not.
 */
private fun isLive(c: DigestCandidate, input: DigestInput): Boolean {
    val f = c.finding
    if (f.deletedAt != null || f.reportedAt != null) return false
    if (f.id in input.urgentOpportunities) return f.state != FindingState.DISMISSED
    return f.state == FindingState.NEW && (f.form != Form.RESTED || c.returnLine != null)
}

/** Shown today, or held back for its slower rhythm (05-rules, 10, step 2). */
private fun isShownToday(c: DigestCandidate, input: DigestInput): Boolean {
    val f = c.finding
    val today = input.day
    if (c.returnLine != null || c.firstOfTopic || f.id in input.urgentOpportunities) return true
    val days = daysTo(f, today)
    if (f.importance >= Weigh.IMPORTANT || (days != null && days in 0..SOON_DAYS)) return true
    val topic = f.topicId?.let { input.topics[it] } ?: return true
    if (topic.knownDates.any { it == today || it == today.plusDays(DAY_BEFORE) }) return true
    val started = topic.startedOn ?: return true
    val weekly = f.kind == FindingKind.SHIFT || (topic.everyDays ?: 0.0) >= WEEKLY_DAYS
    if (weekly) return releasedOn(found(f, input.zone), started.dayOfWeek, today)
    val every = topic.everyDays?.toLong()?.takeIf { it in 2..6 } ?: return true
    return ChronoUnit.DAYS.between(started, today) % every == 0L
}

/** A weekly thing waits for the topic's weekday after it was found, and at most 7 days. */
private fun releasedOn(found: LocalDate, weekday: java.time.DayOfWeek, today: LocalDate): Boolean {
    var release = found      // found in the night of that weekday: that morning's digest carries it
    while (release.dayOfWeek != weekday) release = release.plusDays(DAY_BEFORE)
    val latest = found.plusDays(WEEKLY_DAYS.toLong())
    return !today.isBefore(minOf(release, latest))
}

/**
 * Top: every deadline within 3 days, then in order until there are `digest.top`; no third of one source, nor a section over its share.
 * The deadlines are never skipped, so there can be more than `digest.top`.
 */
private fun pickTop(shown: List<DigestCandidate>, input: DigestInput): List<DigestCandidate> {
    val top = input.settings.top
    val perSection = max(1, floor(input.settings.topicShareMax * top).toInt())
    val chosen = shown.filter { c -> daysTo(c.finding, input.day)?.let { it in 0..TOP_SOON_DAYS } == true }.toMutableList()
    val bySource = HashMap<String, Int>()
    val bySection = HashMap<String, Int>()
    fun count(c: DigestCandidate) {
        c.sourceId?.let { bySource.merge(it, 1, Int::plus) }
        bySection.merge(placementKey(c, input, emptySet()), 1, Int::plus)
    }
    chosen.forEach(::count)
    val soon = chosen.toSet()
    for (c in shown) {
        if (chosen.size >= top) break
        if (c in soon || effective(c) == Form.ONE_LINE) continue
        if (c.sourceId?.let { (bySource[it] ?: 0) >= SOURCE_TOP_MAX } == true) continue
        if ((bySection[placementKey(c, input, emptySet())] ?: 0) >= perSection) continue
        chosen += c
        count(c)
    }
    return chosen
}

/** Outside my usual reading: round(share × entries), and at least one from ten. The first unfitted stories, then the best of each topic I usually skip. */
private fun outside(rest: List<DigestCandidate>, shownCount: Int, input: DigestInput): Set<String> {
    val share = input.settings.outsideShare
    val count = if (share <= 0.0 || shownCount < OUTSIDE_FROM) 0 else max(1, (share * shownCount).roundToInt())
    if (count == 0) return emptySet()
    val unfitted = rest.filter { it.finding.topicId == null && !it.picked && it.finding.confirms >= OUTSIDE_CONFIRMS }
    val skipped = rest.filter { c -> c.finding.topicId?.let { input.topics[it]?.weight }?.let { it < SKIPPED_WEIGHT } == true }
        .distinctBy { it.finding.topicId }
    return (unfitted + skipped).take(count).map { it.finding.id }.toSet()
}

private fun outsideWhy(c: DigestCandidate, marked: Set<String>): String? = if (c.finding.id in marked) OUTSIDE_WHY else null

/** The section a finding is in: an urgent opportunity, else its area or topic, else what I picked, else everything else. */
private fun sectionKey(c: DigestCandidate, input: DigestInput): String {
    if (c.finding.id in input.urgentOpportunities) return "opportunities"
    val topic = c.finding.topicId
    if (topic != null) return input.topics[topic]?.areaId ?: topic
    return if (c.picked) "picked" else "other"
}

private fun placementKey(c: DigestCandidate, input: DigestInput, marked: Set<String>): String =
    if (c.finding.id in marked) "other" else sectionKey(c, input)

/** App order: the sum of the three best blends in each section, most first; ideas for posts and everything else last. My order (digest.sectionOrder) moves the sections it lists into their places. */
private fun sectionOrder(weights: Map<String, List<DigestCandidate>>, input: DigestInput): List<String> {
    val sums = weights.mapValues { (_, members) -> members.map { it.blend }.sortedDescending().take(3).sum() }
    val main = sums.keys.filter { it != OTHER }.sortedWith(compareByDescending<String> { sums.getValue(it) }.thenBy { it })
    val app = main + listOfNotNull(if (input.posts != null) POSTS else null) + listOfNotNull(if (sums.containsKey(OTHER)) OTHER else null)
    val listed = input.settings.sectionOrder.filter { it in app }.distinct()
    val out = app.toMutableList()
    app.indices.filter { app[it] in listed }.zip(listed).forEach { (slot, key) -> out[slot] = key }
    return out
}

/** The ideas for posts, as their area made them; only whether it starts open is mine to set. */
private fun postsPart(input: DigestInput): DigestPart? = input.posts?.copy(folded = POSTS !in input.settings.sectionsOpen)

private const val POSTS = "posts"
private const val OTHER = "other"

/** One section: the new ones in full, then two-line ones, then one line per topic (a topic's ones in one group line). */
private fun sectionPart(key: String, members: List<DigestCandidate>, input: DigestInput, marked: Set<String>): DigestPart? {
    if (members.isEmpty()) return null
    val urgent = input.urgentOpportunities
    val sorted = members.sortedWith(compareBy<DigestCandidate> { if (it.finding.id in urgent) 0 else 1 }.then(BEST))
    val entries = sectionEntries(sorted, input, marked)
    val count = entries.sumOf { 1 + it.groupIds.size }
    return DigestPart(key, "${sectionName(key, input)} · $count", entries, folded = key !in input.settings.sectionsOpen)
}

private fun sectionEntries(members: List<DigestCandidate>, input: DigestInput, marked: Set<String>): List<DigestEntry> {
    val today = input.day
    val full = members.filter { effective(it) == Form.FULL }
    val two = members.filter { effective(it) == Form.TWO_LINES }
    val ones = members.filter { effective(it) == Form.ONE_LINE }
    // A deadline is never folded into a group line, and a marked outside pick keeps its own line and mark.
    val byTopic = ones.filter { groupable(it, marked) }.groupBy { it.finding.topicId!! }
    val out = mutableListOf<DigestEntry>()
    full.forEach { out += entry(it, today, it.returnLine ?: outsideWhy(it, marked)) }
    two.forEach { out += entry(it, today, outsideWhy(it, marked)) }
    val grouped = mutableSetOf<String>()
    for (c in ones) {
        val topic = c.finding.topicId
        val group = topic?.takeIf { groupable(c, marked) }?.let { byTopic[it] }?.takeIf { it.size >= 2 }
        when {
            group == null -> out += entry(c, today, outsideWhy(c, marked))
            grouped.add(topic!!) -> out += groupEntry(group, input.topics[topic], topic)
        }
    }
    return out
}

private fun groupable(c: DigestCandidate, marked: Set<String>): Boolean =
    c.finding.topicId != null && c.finding.deadline == null && c.finding.id !in marked

/** A group's first finding is the entry; the others are its groupIds. The line is "Six more on gold, mostly about …". */
private fun groupEntry(group: List<DigestCandidate>, topic: DigestTopic?, topicId: String): DigestEntry {
    val word = topic?.mustFirst ?: topic?.title ?: topicId
    return DigestEntry(
        Kind.FINDING, group[0].finding.id, Form.ONE_LINE, Carry.groupLine(group.size, word, group.map { it.finding.title }),
        groupIds = group.drop(1).map { it.finding.id },
    )
}

/** What a finding shows: a skipped one that comes back is in full; a rested one that moves up again in one line; the rest as the form says. */
private fun effective(c: DigestCandidate): Form = when {
    c.returnLine != null -> Form.FULL
    c.finding.form == Form.RESTED -> Form.ONE_LINE
    else -> c.finding.form
}

private fun entry(c: DigestCandidate, today: LocalDate, why: String?): DigestEntry {
    val form = effective(c)
    return DigestEntry(Kind.FINDING, c.finding.id, form, Shorten.line(c.finding, form, today), why)
}

/** "Your day": the next steps in one line, then the due, planned, reminder, check-back and running ones. Left out when empty. */
private fun dayPart(items: List<DayItem>): DigestPart? {
    if (items.isEmpty()) return null
    val lines = items.map { DigestEntry(it.kind, it.id, Form.ONE_LINE, dayLine(it)) }
    return DigestPart("today", "Your day", lines, folded = false)
}

/** One line of "Your day", as the night writes it and as the screens show it live. */
fun dayLine(it: DayItem): String = when (it.label) {
    DayLabel.NEXT -> "Next: ${it.text}"
    DayLabel.DUE_TODAY -> "Due today: ${it.text}"
    DayLabel.PLANNED_TODAY -> "Planned today: ${it.text}"
    DayLabel.REMINDER -> "Reminder ${it.at}: ${it.text}"
    DayLabel.CHECK_BACK -> "Check back: ${it.text}"
    DayLabel.RUNNING -> "Running: ${it.text}"
}

private fun sectionName(key: String, input: DigestInput): String = when (key) {
    "picked" -> "Picked by you"
    "opportunities" -> "Opportunities"
    "posts" -> "Ideas for posts"
    "other" -> "Everything else"
    else -> input.topics[key]?.title ?: key
}

/** Every open deadline as it is now, the same ones Today counts: urgent = today or tomorrow. Carry writes the three sentences. */
private fun standing(live: List<DigestCandidate>, input: DigestInput, worth: Int, quiet: Boolean): String {
    val dates = input.deadlines ?: live.mapNotNull { it.finding.deadline }
    val days = dates.mapNotNull { daysTo(it, input.day)?.toInt() }
    val urgent = days.count { it in 0..1 }
    return Carry.standing(urgent, days, input.links, input.asks, input.day, worth, quiet)
}

private fun daysTo(f: Finding, today: LocalDate): Long? = f.deadline?.let { daysTo(it, today) }

private fun daysTo(date: String, today: LocalDate): Long? = runCatching { today.until(LocalDate.parse(date), ChronoUnit.DAYS) }.getOrNull()

private fun found(f: Finding, zone: java.time.ZoneId): LocalDate = Instant.ofEpochMilli(f.foundAt).atZone(zone).toLocalDate()
