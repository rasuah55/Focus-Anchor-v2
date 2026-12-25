package dev.oneapp.core.assistant

import dev.oneapp.core.search.Spot

/** A line about my day, about the app itself, or naming a place in it. Answered by rules: no AI, no cost. */
sealed interface About {
    data class Day(val ask: DayAsk) : About
    data class Help(val groups: List<HelpGroup>) : About
    data object TooMuch : About
    /** A screen, or else a thing of mine. */
    data class Open(val spot: Spot?, val thing: Named?) : About
}

enum class DayAsk { NEXT, DUE_TODAY, DUE_TOMORROW, DUE_WEEK, NEW, TASKS, REMINDERS }

/** Examples by what I want to do; a tap puts one into the box. words = what in "how do I …" picks the group. */
enum class HelpGroup(val title: String, val examples: List<String>, val words: List<String>) {
    REMIND("Be reminded", listOf("remind me on Friday to call Asha", "set a timer for 10 minutes"), listOf("remind", "reminded", "reminder", "reminders", "timer")),
    UNDO("Undo", listOf("undo that", "bring back printer notes"), listOf("undo", "delete", "deleted", "bring", "restore")),
    FOLLOW("Follow something", listOf("follow small language models", "pause gold for two weeks", "unfollow gold"),
        listOf("follow", "following", "unfollow", "topic", "topics", "pause", "source", "sources")),
    PLAN("Plan", listOf("new project: Audio diary", "new task: order paper", "buy soil tomorrow"), listOf("plan", "task", "tasks", "project", "projects", "goal", "habit")),
    KEEP("Keep something", listOf("Paper for the photo book: 170 g, matte", "add a task to buy milk"), listOf("keep", "save", "note", "notes", "photo", "link")),
    FIND("Find", listOf("find printers", "what did I decide about paper?", "what's due this week", "quiet hours"), listOf("find", "search", "ask")),
}

private fun rx(p: String) = Regex("^(?:$p)$", RegexOption.IGNORE_CASE)

private val DAY_LINES = listOf(
    rx("""what (?:should|do) i (?:need to )?do(?: now| next| today)?|what(?:'s| is) next""") to DayAsk.NEXT,
    rx("""what(?:'s| is) due today""") to DayAsk.DUE_TODAY,
    rx("""what(?:'s| is) due tomorrow""") to DayAsk.DUE_TOMORROW,
    rx("""what(?:'s| is) due(?: this week)?""") to DayAsk.DUE_WEEK,
    rx("""what did i miss|what(?:'s| is) new""") to DayAsk.NEW,
    rx("""(?:(?:show|list)(?: me)? )?my tasks""") to DayAsk.TASKS,
    rx("""(?:(?:show|list)(?: me)? )?my reminders""") to DayAsk.REMINDERS,
)
private val HELP_ALL = rx("""help|what can (?:you|i) do(?: here)?|what can i type|how does this work""")
private val HOW = rx("""how (?:do|can) i (.+)""")
private val TOO_MUCH = rx("""(?:(?:this|it)(?: is|'s) )?(?:all )?(?:too much|overwhelming)|(?:there(?: are|'s| is) )?(?:just )?too many things""")

/** [said] is the line without its end marks and its "please". A "how do I" that names nothing of the app's is a question about my things. */
internal fun aboutLine(said: String): About? {
    DAY_LINES.firstOrNull { it.first.matches(said) }?.let { return About.Day(it.second) }
    if (HELP_ALL.matches(said)) return About.Help(HelpGroup.entries)
    if (TOO_MUCH.matches(said)) return About.TooMuch
    val words = HOW.find(said)?.groupValues?.get(1)?.lowercase()?.split(Regex("""[^\p{L}]+""")) ?: return null
    return HelpGroup.entries.firstOrNull { g -> words.any { it in g.words } }?.let { About.Help(listOf(it)) }
}
