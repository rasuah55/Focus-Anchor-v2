package dev.oneapp.core.mail

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** One block of an issue in reading order. `text` is Markdown: a link keeps its address, a picture its source. `startsWithLink` is true when the block opens with a link. */
data class Block(val kind: Kind, val text: String, val links: List<String>, val startsWithLink: Boolean = false) {
    enum class Kind { HEADING, RULE, LIST, PARAGRAPH }
}

/** One item of an issue. `text` holds all of its blocks in Markdown, so every link and picture of the issue stays in one part. */
data class IssuePart(val title: String, val text: String, val link: String?, val sponsored: Boolean)

/**
 * Cuts a newsletter issue into its items. A wrong cut is worse than none, so an issue that can't be cut cleanly stays one part.
 * Words are never rewritten: the only text left out is what the rules below name (hidden text, forms, tracking pixels, "view in browser", the footer).
 */
object SplitIssue {
    private val BLOCK_SELECTOR = "address, article, aside, blockquote, body, caption, center, dd, div, dl, dt, fieldset, figcaption, figure, footer, h1, h2, h3, h4, h5, h6, header, hgroup, hr, li, main, nav, ol, p, pre, section, table, tbody, td, tfoot, th, thead, tr, ul"
    private val BLOCK_TAGS = BLOCK_SELECTOR.split(", ").toSet()
    private val HEADING_TAGS = setOf("h1", "h2", "h3", "h4")
    private val BOLD_TAGS = setOf("b", "strong")
    private val ITEM_KINDS = setOf(Block.Kind.LIST, Block.Kind.PARAGRAPH)
    private val TAG_IN_TEXT = Regex("""<\s*/?\s*(html|body|p|div|br|a|table|td|span|h[1-6]|li|ul|ol|hr|img|b|strong|tr)\b""", RegexOption.IGNORE_CASE)
    private val HIDDEN = Regex("""display\s*:\s*none|visibility\s*:\s*hidden""", RegexOption.IGNORE_CASE)
    private val ONE_PIXEL = Regex("""(width|height)\s*:\s*0?1px""", RegexOption.IGNORE_CASE)
    private val VIEW_IN_BROWSER = Regex("""view (this (email|issue|newsletter) )?in (your )?browser\.?""", RegexOption.IGNORE_CASE)
    private val UNSUBSCRIBE = Regex("""unsubscribe|manage your preferences|you are receiving this""", RegexOption.IGNORE_CASE)
    private val SHARING = Regex("""/share(/|\?|$)|sharer|intent/(tweet|post)|mailto:\?|whatsapp\.com|pinterest\.com|reddit\.com/submit""", RegexOption.IGNORE_CASE)
    private val SPONSORED = Regex("""sponsor|advertisement|partner content""", RegexOption.IGNORE_CASE)
    private val BARE_URL = Regex("""https?://[^\s<>"']+""")
    private val RULE_LINE = Regex("""(?:[-=_*] *){3,}""")
    private val SPACES = Regex("""\s+""")
    private val PARAGRAPHS = Regex("""\r?\n\s*\r?\n""")
    private val IMAGE = Regex("""!\[([^\]]*)\]\([^)]*\)""")
    private val LINK = Regex("""\[((?:\\.|[^\]])*)\]\([^)]*\)""")
    private val ESCAPED = Regex("""\\([\[\]])""")

    /**
     * The blocks of an issue in reading order, without what is not the issue: hidden text, scripts, forms, 1-pixel pictures,
     * "view in browser", and everything from the first unsubscribe line in the last third on.
     */
    fun clean(html: String): List<Block> {
        val all = if (TAG_IN_TEXT.containsMatchIn(html)) fromHtml(html) else fromText(html)
        val kept = all.filterNot { VIEW_IN_BROWSER.matches(visible(it.text).trim()) }
        val cut = kept.indices.firstOrNull { it * 3 >= kept.size * 2 && UNSUBSCRIBE.containsMatchIn(visible(kept[it].text)) }
        return if (cut == null) kept else kept.subList(0, cut)
    }

    /**
     * The items of an issue, in order. Cut before headings; if that leaves fewer than 2 parts, at rules; if still fewer, before each list
     * line or paragraph that starts with a link and has 15 words or more. A single heading or a single such line is no sign of items.
     * An issue that can't be cut stays one part with everything in it. In a cut issue, a part under 12 words with no link is no item
     * (the page keeps the whole issue).
     */
    fun split(blocks: List<Block>): List<IssuePart> {
        val ways = sequenceOf(
            { if (blocks.count { it.kind == Block.Kind.HEADING } < 2) emptyList() else cutBefore(blocks) { it.kind == Block.Kind.HEADING } },
            { cutAtRules(blocks) },
            { if (blocks.count(::startsItem) < 2) emptyList() else cutBefore(blocks, ::startsItem) },
        )
        val groups = ways.map { way -> way().map { g -> g.filterNot { it.kind == Block.Kind.RULE } }.filter { it.isNotEmpty() } }
            .firstOrNull { cut -> cut.count { !small(it) } >= 2 }
        if (groups != null) return parts(groups)
        val all = blocks.filterNot { it.kind == Block.Kind.RULE }
        // Never "sponsored": that would leave a whole issue without a card because one sponsor is thanked in it.
        return if (all.isEmpty()) emptyList() else listOf(part(all, sponsored = false))
    }

    private fun startsItem(b: Block) = b.startsWithLink && b.kind in ITEM_KINDS && words(b.text) >= 15

    /** A short "Sponsored" label above an item is no item of its own, but it still marks the one below it. */
    private fun parts(groups: List<List<Block>>): List<IssuePart> {
        var labelled = false
        return groups.mapNotNull { g ->
            val top = g.first()
            val body = g.firstOrNull { it.kind != Block.Kind.HEADING }
            val says = listOfNotNull(top, body).any { SPONSORED.containsMatchIn(visible(it.text)) }
            if (small(g)) {
                labelled = labelled || says
                null
            } else {
                part(g, sponsored = says || labelled).also { labelled = false }
            }
        }
    }

    private fun cutBefore(blocks: List<Block>, starts: (Block) -> Boolean): List<List<Block>> {
        val groups = mutableListOf<MutableList<Block>>()
        for (b in blocks) {
            if (groups.isEmpty() || (starts(b) && groups.last().isNotEmpty())) groups.add(mutableListOf())
            groups.last().add(b)
        }
        return groups
    }

    private fun cutAtRules(blocks: List<Block>): List<List<Block>> {
        val groups = mutableListOf<MutableList<Block>>(mutableListOf())
        for (b in blocks) {
            if (b.kind == Block.Kind.RULE) {
                if (groups.last().isNotEmpty()) groups.add(mutableListOf())
            } else {
                groups.last().add(b)
            }
        }
        return groups.filter { it.isNotEmpty() }
    }

    private fun small(g: List<Block>) = linkOf(g) == null && g.sumOf { words(it.text) } < 12

    private fun part(g: List<Block>, sponsored: Boolean): IssuePart {
        val text = g.joinToString("\n\n") { it.text }
        val heading = g.firstOrNull { it.kind == Block.Kind.HEADING }
        val title = heading?.let { visible(it.text) } ?: visible(text).take(90).trim()
        return IssuePart(title, text, linkOf(g), sponsored)
    }

    private fun linkOf(g: List<Block>): String? = g.asSequence().flatMap { it.links.asSequence() }.firstOrNull { !SHARING.containsMatchIn(it) }

    private fun words(md: String) = visible(md).split(SPACES).count { it.isNotBlank() }

    /** The visible text of Markdown: link and picture addresses removed, their words kept. */
    private fun visible(md: String): String = md.replace(IMAGE, "$1").replace(LINK, "$1").replace(ESCAPED, "$1")

    private fun fromText(raw: String): List<Block> = raw.split(PARAGRAPHS).mapNotNull { para ->
        val text = para.replace(SPACES, " ").trim()
        when {
            text.isEmpty() -> null
            RULE_LINE.matches(text) -> Block(Block.Kind.RULE, "", emptyList())
            else -> {
                val urls = BARE_URL.findAll(text).map { it.value.trimEnd('.', ',', ';', ':', '!', '?', ')') }.toList()
                Block(Block.Kind.PARAGRAPH, escape(text), urls, startsWithLink = BARE_URL.find(text)?.range?.first == 0)
            }
        }
    }

    private fun fromHtml(html: String): List<Block> {
        val body = Jsoup.parse(html).body()
        body.select("script, style, form, input, button, select, textarea").remove()
        body.select("[hidden], [style]").filter { it.hasAttr("hidden") || HIDDEN.containsMatchIn(it.attr("style")) }.forEach { it.remove() }
        body.select("img").filter { onePixel(it) }.forEach { it.remove() }
        return mutableListOf<Block>().also { walk(body, it) }
    }

    private fun onePixel(img: Element) = listOf("width", "height").any { img.attr(it).trim().removeSuffix("px") == "1" } || ONE_PIXEL.containsMatchIn(img.attr("style"))

    /** Inline content between block elements becomes one block; a block with block inside it is walked; a block with only inline content is one block. */
    private fun walk(parent: Element, out: MutableList<Block>) {
        val run = mutableListOf<Node>()
        for (node in parent.childNodes()) {
            if (node !is Element || !holdsBlocks(node)) {
                run += node
                continue
            }
            add(run, null, out)
            run.clear()
            when {
                node.tagName() == "hr" -> out += Block(Block.Kind.RULE, "", emptyList())
                node.select(BLOCK_SELECTOR).any { it !== node } -> walk(node, out)
                else -> add(node.childNodes(), forced(node.tagName()), out)
            }
        }
        add(run, null, out)
    }

    /** A block, or a wrapper such as <font> or <span> around blocks. A link around blocks stays one, so its address isn't lost. */
    private fun holdsBlocks(e: Element) = e.tagName() in BLOCK_TAGS || (e.tagName() != "a" && e.select(BLOCK_SELECTOR).isNotEmpty())

    private fun forced(tag: String): Block.Kind? = when (tag) {
        in HEADING_TAGS -> Block.Kind.HEADING
        "li" -> Block.Kind.LIST
        else -> null
    }

    private fun add(nodes: List<Node>, forced: Block.Kind?, out: MutableList<Block>) {
        val text = md(nodes).replace(SPACES, " ").trim()
        if (text.isEmpty()) return
        val kind = forced ?: if (boldLine(nodes)) Block.Kind.HEADING else Block.Kind.PARAGRAPH
        out += Block(kind, text, links(nodes), startsWithLink(nodes))
    }

    /** A line in bold, under 90 letters, is a heading. */
    private fun boldLine(nodes: List<Node>): Boolean {
        val texts = nodes.flatMap(::textsOf).filter { it.text().isNotBlank() }
        return texts.isNotEmpty() && texts.all(::isBold) && texts.sumOf { t -> t.text().count { it.isLetter() } } < 90
    }

    private fun textsOf(n: Node): List<TextNode> = if (n is TextNode) listOf(n) else n.childNodes().flatMap(::textsOf)

    private fun isBold(t: TextNode): Boolean {
        var p: Node? = t.parentNode()
        while (p != null) {
            if (p is Element && p.tagName() in BOLD_TAGS) return true
            p = p.parentNode()
        }
        return false
    }

    private fun startsWithLink(nodes: List<Node>): Boolean {
        val first = nodes.firstOrNull { !(it is TextNode && it.isBlank) } ?: return false
        return first is Element && first.tagName() == "a" && usable(first.attr("href"))
    }

    private fun md(nodes: List<Node>): String = nodes.joinToString("") { md(it) }

    private fun md(n: Node): String = when {
        n is TextNode -> escape(n.wholeText)
        n !is Element -> ""
        n.tagName() == "br" -> " "
        n.tagName() == "img" -> n.attr("src").trim().let { if (it.isEmpty()) "" else "![${escape(n.attr("alt"))}](${address(it)})" }
        n.tagName() == "a" && usable(n.attr("href")) -> "[${md(n.childNodes())}](${address(n.attr("href"))})"
        n.tagName() in BLOCK_TAGS -> " ${md(n.childNodes())} "
        else -> md(n.childNodes())
    }

    private fun links(nodes: List<Node>): List<String> = nodes.flatMap { n ->
        if (n !is Element) emptyList() else (if (n.tagName() == "a" && usable(n.attr("href"))) listOf(address(n.attr("href"))) else emptyList()) + links(n.childNodes())
    }

    private fun usable(href: String?): Boolean {
        val h = href?.trim().orEmpty()
        return h.isNotEmpty() && !h.startsWith("#") && !h.startsWith("javascript:", ignoreCase = true)
    }

    /** Brackets and spaces in an address would break the Markdown around it. */
    private fun address(s: String) = s.trim().replace(" ", "%20").replace("(", "%28").replace(")", "%29")

    private fun escape(s: String) = s.replace("[", "\\[").replace("]", "\\]")
}
