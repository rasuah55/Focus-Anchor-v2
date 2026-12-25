package dev.oneapp.core.research

/** What **Look now** says while it works and afterwards (R1.3). Kept in one status row: the topic asked for, empty for all, and the line. */
object LookWords {
    const val ID = "look"
    const val RUNNING = "Looking now. You can leave."
    const val FAILED = "Couldn't look just now. I'll try again tonight."
    private const val RUNNING_MS = 15 * 60_000L
    private const val SAID_MS = 60 * 60_000L

    fun row(topicId: String?, line: String): String = "${topicId.orEmpty()}\n$line"

    /** "Found 3 new things about gold.", "Nothing new about gold.", or the line for a look that found nothing because it couldn't look. */
    fun after(found: Int, subject: String?, answered: Boolean): String {
        val about = subject?.let { " about $it" }.orEmpty()
        return when {
            found == 1 -> "Found 1 new thing$about."
            found > 1 -> "Found $found new things$about."
            answered -> "Nothing new$about."
            else -> FAILED
        }
    }

    /** The topic ("" = all) and the line to show, or null when the row is too old to say anything. */
    fun shown(detail: String?, at: Long, now: Long): Pair<String, String>? {
        val (topic, line) = detail?.split('\n', limit = 2)?.takeIf { it.size == 2 } ?: return null
        return (topic to line).takeIf { now - at < if (line == RUNNING) RUNNING_MS else SAID_MS }
    }
}
