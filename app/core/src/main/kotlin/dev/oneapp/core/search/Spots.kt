package dev.oneapp.core.search

import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Where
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
    LOG("Settings and log", "log", "log and status", "status", "recently deleted"),
    QUIET("Quiet hours", "quiet hours", "notifications"),
    ALONE("What it may do alone", "what it may do alone"),
    MONEY("Money limit", "money limit", "money", "spending", "ai and money"),
    BACKUP("Backup and desktop", "back up", "backup", "backup folder", "desktop", "backup and desktop"),
    KEYS("Keys for AI and search", "keys", "services and keys", "api keys"),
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

/** Other words for a place. They only help to find it: "open deepseek" can still be a project of mine. */
private val HINTS = mapOf(
    Spot.SETTINGS to "setting settings preferences options configuration",
    Spot.LOG to "history deleted bin trash",
    Spot.QUIET to "notification notifications alerts",
    Spot.MONEY to "ai model models budget limit cost costs spend",
    Spot.BACKUP to "restore export import folder sync",
    Spot.KEYS to "key keys api token ai web search openrouter deepseek exa tavily brave github mail newsletter password account",
    Spot.FINE to "advanced settings",
)

private fun parts(text: String) = Words.plain(text).split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }

/** Every word I typed begins a word there; from three letters on. */
private fun fits(typed: List<String>, there: List<String>) = typed.isNotEmpty() && typed.all { t -> t.length >= 2 && there.any { it.startsWith(t) } } && typed.any { it.length >= 3 }

/** The places that a line, or the beginning of one, may mean: the one with exactly that name first, three at most. */
fun spotsFor(words: String): List<Spot> {
    val typed = parts(bare(words))
    val near = Spot.entries.filter { s -> s.names.any { fits(typed, parts(it)) } || fits(typed, parts(HINTS[s].orEmpty())) }
    return (listOfNotNull(spotOf(words)) + near).distinct().take(3)
}

/** "key", "api key", "deepseek key": nothing but words for a key. */
fun isKeyWords(line: String): Boolean {
    val typed = parts(bare(line))
    return typed.isNotEmpty() && typed.last() in setOf("key", "keys") && typed.all { it in parts(HINTS.getValue(Spot.KEYS)) }
}

/** The settings on the settings page and under Fine tuning whose own words hold all of a line's, four at most. */
fun settingsFor(words: String): List<Setting<*>> {
    val typed = parts(bare(words))
    return Settings.all.filter { (it.where == Where.STATUS || it.where == Where.FINE) && fits(typed, parts(it.label)) }.sortedBy { it.where }.take(4)
}
