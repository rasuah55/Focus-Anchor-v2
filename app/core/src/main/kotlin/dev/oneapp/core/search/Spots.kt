package dev.oneapp.core.search

import dev.oneapp.core.text.Words

/** The screens and groups of settings that have a name I may type. title = what its row says; names = what I may call it. */
enum class Spot(val title: String, vararg val names: String) {
    TODAY("Today", "today"),
    TASKS("Tasks", "tasks", "task list"),
    NOTES("Notes", "notes"),
    PROJECTS("Projects", "projects"),
    FOLLOWING("Following", "following", "topics"),
    DIGEST("Today's digest", "digest", "today's digest"),
    OPPORTUNITIES("Opportunities", "opportunities"),
    SETTINGS("Settings", "settings"),
    LOG("Log and status", "log", "log and status", "status", "recently deleted"),
    QUIET("Quiet hours", "quiet hours", "notifications"),
    ALONE("What it may do alone", "what it may do alone"),
    MONEY("Money limit", "money limit", "money", "spending", "ai and money"),
    BACKUP("Backup and desktop", "back up", "backup", "backup folder", "desktop", "backup and desktop"),
    KEYS("Services and keys", "keys", "services and keys", "api keys"),
    PROFILE("My profile", "profile"),
    FINE("Fine tuning", "fine tuning"),
    LIKES("What it thinks I like", "likes", "what it thinks i like"),
}

private val SPARE = Regex("""^(?:(?:the|my)\s+)+""")

private fun bare(text: String) = Words.plain(text).replace('’', '\'').replace(Regex("""\s+"""), " ").trim().trimEnd('.', '!').replace(SPARE, "")

/** The place whose name is exactly these words, "the" and "my" aside; null when they say anything more. */
fun spotOf(words: String): Spot? {
    val said = bare(words)
    return Spot.entries.firstOrNull { said in it.names }
}
