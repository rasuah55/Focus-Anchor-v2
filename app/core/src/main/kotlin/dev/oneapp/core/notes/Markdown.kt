package dev.oneapp.core.notes

import dev.oneapp.core.text.Urls

/** A note's simple Markdown: bold, italic, headings, lists, numbered lists, checkboxes and links. Anything else stays plain text. */

sealed interface Span
data class Plain(val text: String) : Span
data class Bold(val text: String) : Span
data class Italic(val text: String) : Span
data class Hyperlink(val text: String, val url: String) : Span

/** One line of a note; line is its 0-based index, the one tick() and apply() count in. */
sealed interface Block {
    val line: Int
    val spans: List<Span>
}
data class Para(override val line: Int, override val spans: List<Span>) : Block
data class Heading(override val line: Int, val level: Int, override val spans: List<Span>) : Block
data class Bullet(override val line: Int, override val spans: List<Span>) : Block
data class Numbered(override val line: Int, val number: Int, override val spans: List<Span>) : Block
data class Checkbox(override val line: Int, val done: Boolean, override val spans: List<Span>) : Block

/** The buttons above the keyboard. */
enum class Button { BOLD, ITALIC, HEADING, LIST, CHECKBOX }

fun blocks(text: String): List<Block> = text.split("\n").mapIndexed { line, t -> block(line, t) }

private val HEADING = Regex("(#{1,6}) (.*)")
private val CHECK = Regex("- \\[([ xX])\\] (.*)")
private val BULLET = Regex("- (.*)")
private val NUMBERED = Regex("(\\d+)\\. (.*)")
private val BOX = Regex("(\\s*- \\[)([ xX])(\\].*)")
private val BOX_PREFIX = Regex("- \\[[ xX]\\] ")
private val INLINE = Regex("""\[([^\]]+)\]\(([^)\s]+)\)|\*\*(?=\S)(.+?)(?<=\S)\*\*|\*(?=\S)(.+?)(?<=\S)\*|(https?://[^\s<>"'\\]+)""")
private val ADDRESS = Regex("""https?://[^\s<>"'\\]+""")

private fun block(line: Int, text: String): Block {
    HEADING.matchEntire(text)?.let { return Heading(line, it.groupValues[1].length, spans(it.groupValues[2])) }
    CHECK.matchEntire(text)?.let { return Checkbox(line, it.groupValues[1] != " ", spans(it.groupValues[2])) }
    BULLET.matchEntire(text)?.let { return Bullet(line, spans(it.groupValues[1])) }
    NUMBERED.matchEntire(text)?.let { m -> m.groupValues[1].toIntOrNull()?.let { return Numbered(line, it, spans(m.groupValues[2])) } }
    return Para(line, spans(text))
}

/** Bold, italic and links, a bare address too; a star with a space beside it is a plain star. */
private fun spans(text: String): List<Span> {
    val out = mutableListOf<Span>()
    var at = 0
    for (m in INLINE.findAll(text)) {
        // What is left of a bare address, such as its full stop, was already taken as plain text.
        if (m.range.first < at) continue
        if (m.range.first > at) out += Plain(text.substring(at, m.range.first))
        val bare = m.groups[5]?.let { Urls.inText(m.value).firstOrNull() }
        when {
            bare != null -> out += Hyperlink(bare, bare)
            m.groups[1] != null -> out += Hyperlink(m.groupValues[1], m.groupValues[2])
            m.groups[3] != null -> out += linked(m.groupValues[3], ::Bold)
            m.groups[4] != null -> out += linked(m.groupValues[4], ::Italic)
            else -> out += Plain(m.value)
        }
        at = if (bare != null) m.range.first + bare.length else m.range.last + 1
    }
    if (at < text.length) out += Plain(text.substring(at))
    return out
}

/** Bold or italic words, with any address among them still a link. */
private fun linked(text: String, style: (String) -> Span): List<Span> {
    val out = mutableListOf<Span>()
    var at = 0
    for (m in ADDRESS.findAll(text)) {
        val link = Urls.inText(m.value).firstOrNull() ?: continue
        if (m.range.first > at) out += style(text.substring(at, m.range.first))
        out += Hyperlink(link, link)
        at = m.range.first + link.length
    }
    if (at < text.length) out += style(text.substring(at))
    return out
}

/** Where line [line] (0-based) of [text] ends: the cursor's place after a tap on it. */
fun lineEnd(text: String, line: Int): Int {
    var end = -1
    repeat(line + 1) {
        end = text.indexOf('\n', end + 1)
        if (end < 0) return text.length
    }
    return end
}

private val MARK = Regex("""^(- \[[ xX]\] |- |(\d{1,9})\. )""")

/**
 * What Enter does in a list. [new] is [old] with a line break just typed before [cursor]. After a list, number or checkbox line
 * the next line gets its mark; on an empty one the mark goes away and the list ends. Null = only the line break, as typed.
 */
fun entered(old: String, new: String, cursor: Int): Pair<String, Int>? {
    if (new.length != old.length + 1 || cursor !in 1..new.length || new[cursor - 1] != '\n') return null
    if (new.removeRange(cursor - 1, cursor) != old) return null
    val start = new.lastIndexOf('\n', cursor - 2).let { if (cursor < 2 || it < 0) 0 else it + 1 }
    val line = new.substring(start, cursor - 1)
    val mark = MARK.find(line) ?: return null
    val rest = new.substring(cursor)
    if (line.substring(mark.value.length).isBlank() && rest.substringBefore('\n').isBlank()) {
        return (new.substring(0, start) + rest.substring(rest.substringBefore('\n').length)) to start
    }
    val next = when {
        mark.groups[2] != null -> "${mark.groupValues[2].toInt() + 1}. "
        mark.value.startsWith("- [") -> "- [ ] "
        else -> "- "
    }
    return (new.substring(0, cursor) + next + rest) to cursor + next.length
}

/** Flips the checkbox on one line; any other text, or a line that is no checkbox, comes back as it was. */
fun tick(text: String, line: Int): String {
    val lines = text.split("\n").toMutableList()
    if (line !in lines.indices) return text
    val m = BOX.matchEntire(lines[line]) ?: return text
    val box = if (m.groupValues[2] == " ") "x" else " "
    lines[line] = m.groupValues[1] + box + m.groupValues[3]
    return lines.joinToString("\n")
}

/**
 * Applies one button to the selection [start, end) and returns the new text with the selection after the change.
 * Only the marks this button adds or removes change; other marks in the text stay as they are.
 */
fun apply(text: String, start: Int, end: Int, button: Button): Pair<String, IntRange> {
    val s = minOf(start, end).coerceIn(0, text.length)
    val e = maxOf(start, end).coerceIn(0, text.length)
    return when (button) {
        Button.BOLD -> wrap(text, s, e, "**")
        Button.ITALIC -> wrap(text, s, e, "*")
        Button.HEADING -> perLine(text, s, e) { HEADING.matchEntire(it)?.groupValues?.get(2) ?: "# $it" }
        Button.LIST -> perLine(text, s, e) {
            when {
                BOX.matches(it) -> it
                it.startsWith("- ") -> it.removePrefix("- ")
                else -> "- $it"
            }
        }
        Button.CHECKBOX -> perLine(text, s, e) {
            if (BOX.matches(it)) it.replaceFirst(BOX_PREFIX, "") else "- [ ] ${it.removePrefix("- ")}"
        }
    }
}

private fun wrap(text: String, s: Int, e: Int, mark: String): Pair<String, IntRange> {
    val out = text.substring(0, s) + mark + text.substring(s, e) + mark + text.substring(e)
    val inner = s + mark.length
    return out to IntRange(inner, e + mark.length - 1)
}

/** Changes every line the selection touches; the selection keeps its text and follows the change. */
private fun perLine(text: String, s: Int, e: Int, change: (String) -> String): Pair<String, IntRange> {
    val ls = text.lastIndexOf('\n', s - 1) + 1
    val le = text.indexOf('\n', e).let { if (it < 0) text.length else it }
    val lines = text.substring(ls, le).split("\n")
    val changed = lines.map(change)
    val out = text.substring(0, ls) + changed.joinToString("\n") + text.substring(le)
    val firstDelta = changed.first().length - lines.first().length
    val totalDelta = out.length - text.length
    // A change at the very start of the selection's line is part of the selection; one after it moves the start.
    val newStart = if (s > ls) (s + firstDelta).coerceIn(ls, out.length) else s
    val newEnd = (e + totalDelta).coerceIn(newStart, out.length)
    return out to IntRange(newStart, newEnd - 1)
}
