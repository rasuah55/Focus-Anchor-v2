package dev.oneapp.core.notes

import dev.oneapp.core.model.UpdateKind
import dev.oneapp.core.text.Urls
import java.net.URI

private const val MAX_TASKS = 5

/** The tasks a note offers: its unticked checkboxes and the task parts of its lines, no repeats, five at most. A ticked line is never a task. */
fun taskLines(text: String): List<String> =
    text.split("\n").flatMap { lineTasks(it.trim()) }.distinct().take(MAX_TASKS)

private fun lineTasks(line: String): List<String> = when {
    line.startsWith("- [x]", ignoreCase = true) || line.startsWith("#") -> emptyList()
    else -> {
        val parts = if (line.startsWith("- [ ]")) listOf(line) else kindsOf(line.removePrefix("- ")).filter { it.first == UpdateKind.TASK }.map { it.second }
        parts.map { it.removePrefix("- [ ]").trim() }.filter { it.isNotEmpty() }
    }
}

/** A link to a whole source (a channel, a show, a podcast, a front page), not to one piece of it. */
fun isSourceLink(url: String): Boolean {
    val uri = runCatching { URI(Urls.canonical(url)) }.getOrNull() ?: return false
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return false
    val path = uri.path.orEmpty()
    if (path.isEmpty() || path == "/") return uri.rawQuery == null
    return when (host) {
        "youtube.com", "m.youtube.com" -> listOf("/@", "/channel/", "/c/").any { path.startsWith(it) }
        "open.spotify.com", "spotify.com" -> path.startsWith("/show/")
        "podcasts.apple.com" -> true
        else -> false
    }
}
