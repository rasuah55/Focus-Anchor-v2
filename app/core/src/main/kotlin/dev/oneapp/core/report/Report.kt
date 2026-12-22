package dev.oneapp.core.report

import dev.oneapp.core.model.Status
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * What the report is made from. Only the allowed shapes of text get out: an id from the list of parts, a detail that is "HTTP 401" or an exception's
 * simple name, a model name. Anything else is left out, so no note, key, address or title can reach the report by accident.
 */
class ReportFacts(
    val madeAt: Long,
    val appVersion: String, val appCode: Int, val dataVersion: Int,
    val phone: String, val android: String,
    val model: String?,
    val statuses: List<Status>,
)

private const val FAULTS_SHOWN = 20
private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
private val PART_ID = Regex("net|night|feeds|backup|desktop|ai|mail|search:[a-z]+")
private val DETAIL = Regex("HTTP \\d{3}|[A-Z][A-Za-z0-9]*(Exception|Error)")
private val CLASS = Regex("[A-Z][A-Za-z0-9]*")          // a fault's detail is written by fault() alone: a class's simple name
private val MODEL = Regex("[a-z0-9./-]+")
private val PLACE = Regex("[A-Za-z0-9_]+\\.kt:\\d+")

/** The text of "Make a report": what works, what doesn't, and the newest faults (20 at most). */
fun report(f: ReportFacts, zone: ZoneId): String {
    val faults = f.statuses.filter { it.id.startsWith("fault:") }.sortedByDescending { it.at }.take(FAULTS_SHOWN)
    val broken = f.statuses.filter { !it.ok && !it.id.startsWith("fault:") && PART_ID.matches(it.id) }.sortedBy { it.id }
    return buildString {
        appendLine("One app report")
        appendLine("Made: ${time(f.madeAt, zone)}")
        appendLine("App: ${f.appVersion} (${f.appCode}), data version ${f.dataVersion}")
        appendLine("Phone: ${f.phone}, Android ${f.android}")
        appendLine("Model: ${f.model?.takeIf { MODEL.matches(it) } ?: "not known"}")
        appendLine("Not working:")
        if (broken.isEmpty()) appendLine("- nothing")
        for (s in broken) {
            val last = s.lastOkAt?.let { "last worked ${time(it, zone)}" } ?: "never worked"
            val detail = s.detail?.takeIf { DETAIL.matches(it) }?.let { ", $it" }.orEmpty()
            appendLine("- ${s.id}, $last, ${times(s.fails)}$detail")
        }
        appendLine("Last faults:")
        if (faults.isEmpty()) appendLine("- nothing")
        for (s in faults) {
            val place = s.id.removePrefix("fault:").takeIf { PLACE.matches(it) } ?: "unknown"
            val what = s.detail?.takeIf { CLASS.matches(it) } ?: "unknown"
            appendLine("- ${time(s.at, zone)}, ${times(s.fails)}, $what at $place")
        }
        append("Find the cause at these places, fix it and add a test.")
    }
}

private fun time(at: Long, zone: ZoneId): String = Instant.ofEpochMilli(at).atZone(zone).format(TIME)

private fun times(n: Int) = if (n == 1) "1 time" else "$n times"
