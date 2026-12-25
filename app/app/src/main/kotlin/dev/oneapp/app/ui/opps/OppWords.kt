package dev.oneapp.app.ui.opps

import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.calendarEvent
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.Condition
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.OppState
import dev.oneapp.core.model.Verdict
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.query.OppRow
import dev.oneapp.data.query.Sensitivity
import dev.oneapp.data.query.opportunitiesQuery
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The one way an opportunity becomes a card's words, the same on every screen. */

private const val RED_DAYS = 3L

/** Days from today to [day]; null when there is no day. */
internal fun days(day: String?, today: LocalDate): Long? =
    day?.let { runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(it)) }.getOrNull() }

/** "Friday", "1 February", "tomorrow". */
private fun dayText(day: String, today: LocalDate): String = Shorten.dayWords(day, today).removePrefix("on ")

/** One opportunity's card, or null when there is none for that finding. */
suspend fun oppCard(graph: AppGraph, id: String): OppItem? {
    val queries = graph.db.opportunityQueries()
    val today = graph.clock.today()
    val row = queries.matching(opportunitiesQuery(Filter(), today, graph.clock.zone(), id)).first().firstOrNull() ?: return null
    val mine = queries.lines().first().filter { it.findingId == id }.map { it.text }
    return oppItem(row, today, graph.clock.zone(), mine, Sensitivity(graph.db).of(Kind.FINDING, id))
}

/** What a tap on the card asks to be done; null for what only moves the screen. */
fun oppAction(event: OppEvent): Action? = when (event) {
    is OppEvent.Set -> Action.SetOpportunity(event.id, event.state)
    is OppEvent.AddLine -> Action.AddNote(event.text, aboutKind = Kind.FINDING, aboutId = event.id)
    is OppEvent.MakeProject -> Action.AddProject(event.title, madeFromKind = Kind.FINDING, madeFromId = event.id)
    is OppEvent.MakeGoal -> Action.AddGoal(event.title, madeFromKind = Kind.FINDING, madeFromId = event.id)
    is OppEvent.Follow -> Action.FollowSource("https://${Urls.site(event.url)}")
    else -> null
}

internal fun oppItem(r: OppRow, today: LocalDate, zone: ZoneId, mine: List<String>, sensitive: Boolean): OppItem {
    val left = days(r.deadline, today)?.takeIf { it >= 0 }
    // The deadline's words, stored when the page was read, also carry its time.
    val closes = if (left == null) null else r.deadlineWords ?: ("closes " + dayText(r.deadline!!, today))
    val red = left != null && left <= RED_DAYS
    val place = r.where ?: if (r.remote == true) "Online" else null
    // Work that wants money to apply is a warning, whatever else it says.
    val careful = if (r.oppKind == OppKind.WORK && r.cost != null) "Be careful: it asks for a fee to apply." else null
    val stateWord = when (r.state) { OppState.INTERESTED -> "Interested"; OppState.IN_PROGRESS -> "On it"; else -> null }
    val kindWord = if (r.oppKind == OppKind.GAP) "To build for" else null
    // What I'm on is never closed by its date; the card only says that the date has gone.
    val over = r.deadline?.takeIf { r.state == OppState.IN_PROGRESS && (days(it, today) ?: 0) < 0 }?.let { "Applications closed on ${fullDay(it, today)}." }
    return OppItem(
        id = r.id, title = r.title, kind = r.oppKind, state = r.state,
        line = listOfNotNull(r.payInr ?: r.pay ?: place, over ?: closes.takeIf { !red }).joinToString(" · ").takeIf { it.isNotEmpty() },
        muted = listOfNotNull(careful ?: qualify(r.conditions), stateWord, kindWord).joinToString(" · ").takeIf { it.isNotEmpty() },
        urgent = closes.takeIf { red },
        what = r.what.takeIf { it.isNotBlank() }, facts = facts(r, today, place) + listOfNotNull(r.whyMe),
        asked = r.conditions.map { Asked("${verdictWords(it.verdict)}: ${it.text}", it.why) },
        needed = r.needs.map { need -> need.text + need.by?.let { " · by " + dayText(it, today) }.orEmpty() },
        missing = missing(r.unknown), url = r.url, mine = mine,
        wasOn = r.state == OppState.CLOSED && r.wasMine,
        calendar = calendar(r, zone, place, sensitive),
    )
}

/** An event goes in at its start and place; anything else with a deadline, all day on it, as the task it would be. */
private fun calendar(r: OppRow, zone: ZoneId, place: String?, sensitive: Boolean) = when {
    r.oppKind == OppKind.EVENT && r.startsOn != null -> calendarEvent(r.title, r.startsOn, r.startsAt, zone, place, r.url, sensitive)
    r.deadline != null -> {
        val doing = when (r.oppKind) { OppKind.WORK, OppKind.FUNDING -> "Apply for"; OppKind.EVENT -> "Register for"; OppKind.GAP -> "Look into" }
        calendarEvent("$doing ${r.title}", r.deadline, null, zone, null, r.url, sensitive)
    }
    else -> calendarEvent(r.title, r.startsOn, null, zone, place, r.url, sensitive)
}

/** "12 March", with the year when it isn't this one. */
private fun fullDay(day: String, today: LocalDate): String {
    val d = LocalDate.parse(day)
    return d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
}

/** The lines of an open card that depend on its kind; only what is known. */
private fun facts(r: OppRow, today: LocalDate, place: String?): List<String> = listOfNotNull(
    if (r.oppKind == OppKind.EVENT) {
        // Online, the time is already mine; say so.
        val time = r.startsAt?.let { if (r.remote == true) "$it your time" else it }
        listOfNotNull(r.startsOn?.let { dayText(it, today) }, time, place).joinToString(", ").takeIf { it.isNotEmpty() }
    } else null,
    r.deadline?.takeIf { r.oppKind == OppKind.FUNDING && (days(it, today) ?: -1) >= 0 }?.let { "Apply by " + dayText(it, today) },
    (r.payInr ?: r.pay)?.let { "Pays $it" },
    (r.costInr ?: r.cost)?.let { "Costs $it" },
    if (r.oppKind == OppKind.WORK && r.conditions.isNotEmpty()) meets(r.conditions) else null,
)

private fun meets(conditions: List<Condition>): String {
    val short = conditions.filter { it.verdict == Verdict.SHORT }
    val met = "You meet ${conditions.count { it.verdict == Verdict.MET }} of ${conditions.size}."
    return if (short.isEmpty()) met else "$met Short of: ${short.joinToString { it.text }}."
}

private fun verdictWords(verdict: Verdict) = when (verdict) {
    Verdict.MET -> "You meet this"
    Verdict.SHORT -> "Short of this"
    Verdict.UNKNOWN -> "Not sure"
}

/** "Couldn't find out: pay, cost and deadline." */
private fun missing(unknown: List<String>): String? {
    if (unknown.isEmpty()) return null
    val list = if (unknown.size == 1) unknown[0] else unknown.dropLast(1).joinToString() + " and " + unknown.last()
    return "Couldn't find out: $list."
}

/** "You qualify", "Check: 2 things", or "Short of: …" from the verdicts. null when no condition is known. */
private fun qualify(conditions: List<Condition>): String? {
    val short = conditions.filter { it.verdict == Verdict.SHORT }
    val unknown = conditions.count { it.verdict == Verdict.UNKNOWN }
    return when {
        conditions.isEmpty() -> null
        short.isNotEmpty() -> "Short of: " + short.joinToString { it.text }
        unknown == 0 -> "You qualify"
        else -> "Check: $unknown ${if (unknown == 1) "thing" else "things"}"
    }
}
