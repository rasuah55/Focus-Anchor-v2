package dev.oneapp.core.mail

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SplitIssueTest {
    private fun split(html: String) = SplitIssue.split(SplitIssue.clean(html))
    private fun visibleWords(s: String) = s.replace(Regex("""!?\[([^\]]*)\]\([^)]*\)"""), "$1").split(Regex("""\s+""")).count { it.isNotBlank() }

    // I8.2 passes when 1: three h2 headings, each with a paragraph and a link
    @Test fun threeHeadingsMakeThreeItems() {
        val parts = split("""
            <html><body>
            <h2>Gold climbs again</h2>
            <p>The central bank bought more gold this month, the second time this year. <a href="https://news.example/gold">Read the full story</a></p>
            <h2>Chips get cheaper</h2>
            <p>Memory prices fell for a fourth month running in the market for phones. <a href="https://news.example/chips">Details here</a></p>
            <h2>A new camera app</h2>
            <p>The camera app adds photo sorting by faces and places. <a href="https://apps.example/camera">Try it</a></p>
            </body></html>""")
        assertEquals(listOf("Gold climbs again", "Chips get cheaper", "A new camera app"), parts.map { it.title })
        assertEquals(listOf("https://news.example/gold", "https://news.example/chips", "https://apps.example/camera"), parts.map { it.link })
        assertEquals(listOf(false, false, false), parts.map { it.sponsored })
    }

    // I8.2 passes when 2: no headings, parts divided by two hr: 3 items
    @Test fun twoRulesMakeThreeItems() {
        val parts = split("""
            <p>First item about the rupee and the central bank's plans for this year.</p><hr>
            <p>Second item about a new museum opening in Delhi next spring. <a href="https://culture.example/museum">Tickets</a></p><hr>
            <p>Third item about running shoes that cost less than a dinner out. <a href="https://shoes.example/x">Look</a></p>
            """)
        assertEquals(3, parts.size)
        assertEquals("First item about the rupee and the central bank's plans for this year.", parts[0].title)
        assertEquals("https://culture.example/museum", parts[1].link)
        assertFalse(parts.any { it.text.contains("<hr") || it.text.contains("---") })
    }

    // I8.2 passes when 3: a list of 5 lines, each starting with a link and having 15 words: 5 items
    @Test fun fiveLinkedListLinesMakeFiveItems() {
        val tail = (1..12).joinToString(" ") { "w$it" }
        val html = "<ul>" + (1..5).joinToString("") { "<li><a href=\"https://site.example/$it\">Story $it headline</a> $tail</li>" } + "</ul>"
        val parts = split(html)
        assertEquals(5, parts.size)
        assertEquals((1..5).map { "https://site.example/$it" }, parts.map { it.link })
        assertEquals((1..5).map { "Story $it headline $tail" }, parts.map { it.title })
    }

    // I8.2 passes when 4: a 900-word letter with one heading: 1 item (the caller then asks split_issue)
    @Test fun longLetterWithOneHeadingStaysOneItem() {
        val paragraphs = (1..30).map { i ->
            "Paragraph $i of the letter says what the plan means for the team this year, with some detail on point $i of the plan, " +
                "and it links to <a href=\"https://letter.example/p$i\">the notes for point $i</a> for anyone who wants more to read."
        }
        val html = "<h2>Letter from the editor</h2>" + paragraphs.joinToString("") { "<p>$it</p>" }
        val blocks = SplitIssue.clean(html)
        val parts = SplitIssue.split(blocks)

        assertTrue(blocks.sumOf { visibleWords(it.text) } >= 900, "the letter is at least 900 words")
        assertEquals(1, parts.size)
        assertEquals("Letter from the editor", parts[0].title)
        assertEquals("https://letter.example/p1", parts[0].link)
        for (i in 1..30) {
            assertTrue(parts[0].text.contains("Paragraph $i of the letter says"), "paragraph $i kept")
            assertTrue(parts[0].text.contains("[the notes for point $i](https://letter.example/p$i)"), "link $i kept")
        }
    }

    @Test fun longLetterWithSeveralHeadingsKeepsEverySentenceAndLink() {
        val html = """
            <p><a href="https://mail.example/view">View this email in your browser</a></p>
            <p>You can unsubscribe at any time.</p>
            <h2>Monetary policy</h2>
            <p>The central bank kept rates steady in December. Officials said inflation is cooling slowly across the country.
            <a href="https://news.example/policy">Read the statement</a> for the exact wording of the decision.</p>
            <p><img src="https://t.example/open.gif" width="1" height="1"></p>
            <p><img src="https://img.example/chart.png" alt="Chart"></p>
            <h2>Markets</h2>
            <p>Shares rose by 2 percent on Monday after the bank said it would watch prices. Bonds were flat.
            <a href="https://news.example/markets">Full market report</a> has the sector numbers.</p>
            <p><a href="https://twitter.com/intent/tweet?text=x">Share on X</a></p>
            <h2>Travel</h2>
            <p>Flights to the hill stations will cost less from March, the airline said in a short note to agents.
            <a href="https://travel.example/flights">Compare fares</a> before you book a ticket for the spring.</p>
            <p><a href="https://travel.example/unsub">Unsubscribe</a> or manage your preferences here.</p>
            """
        val blocks = SplitIssue.clean(html)
        val parts = SplitIssue.split(blocks)
        val all = parts.joinToString("\n") { it.text }

        assertEquals(listOf("Monetary policy", "Markets", "Travel"), parts.map { it.title })
        assertEquals(listOf("https://news.example/policy", "https://news.example/markets", "https://travel.example/flights"), parts.map { it.link })
        assertTrue(all.contains("The central bank kept rates steady in December. Officials said inflation is cooling slowly across the country."))
        assertTrue(all.contains("[Read the statement](https://news.example/policy) for the exact wording of the decision."))
        assertTrue(all.contains("[Full market report](https://news.example/markets) has the sector numbers."))
        assertTrue(all.contains("[Compare fares](https://travel.example/flights) before you book a ticket for the spring."))
        assertTrue(all.contains("![Chart](https://img.example/chart.png)"), "picture kept as its address")
        assertTrue(blocks.any { it.text == "You can unsubscribe at any time." }, "a short line stays in the issue, though it is no item")
        assertFalse(all.contains("View this email"), "view in browser is dropped")
        assertFalse(all.contains("travel.example/unsub"), "footer from the last third is cut")
        assertFalse(all.contains("manage your preferences"), "footer from the last third is cut")
        assertFalse(all.contains("open.gif"), "1-pixel picture is dropped")
    }

    @Test fun unsubscribeInTheFirstThirdDoesNotCutTheIssue() {
        val blocks = SplitIssue.clean(
            "<p>You can unsubscribe at any time.</p><h2>One</h2><p>Words here about one thing that happened in the market today and yesterday.</p>" +
                "<h2>Two</h2><p>Words here about another thing that happened in the market today and yesterday.</p><h2>Three</h2><p>Last item text goes here with enough words to stand alone as an item.</p>",
        )
        assertEquals(7, blocks.size)
        assertEquals(3, SplitIssue.split(blocks).size)
    }

    @Test fun hiddenTextAndScriptsAreDropped() {
        val blocks = SplitIssue.clean(
            "<div style=\"display:none\">Secret preheader text</div><script>var x = 1;</script><form><input value=\"secret\"></form>" +
                "<h2>Real heading</h2><p>The real text of the item is here for the reader.</p>",
        )
        val text = blocks.joinToString(" ") { it.text }
        assertFalse(text.contains("Secret"))
        assertFalse(text.contains("var x"))
        assertEquals(listOf(Block.Kind.HEADING, Block.Kind.PARAGRAPH), blocks.map { it.kind })
    }

    @Test fun sponsoredPartIsFlaggedNotDropped() {
        val parts = split("<h2>Partner content: a bank's new card</h2><p>The card gives points on every fuel purchase you make this year.</p>" +
            "<h2>Gold climbs again</h2><p>The central bank bought more gold this month, the second time in a year.</p>")
        assertEquals(listOf(true, false), parts.map { it.sponsored })
    }

    @Test fun shortLeadingLineJoinsTheFirstItemSoNothingIsLost() {
        val parts = split("<p>Good morning from the desk.</p><h2>Gold climbs</h2><p>The central bank bought more gold this month. " +
            "<a href=\"https://news.example/gold\">Read it</a></p>")
        assertEquals(1, parts.size)
        assertEquals("Gold climbs", parts[0].title)
        assertEquals("https://news.example/gold", parts[0].link)
        assertTrue(parts[0].text.startsWith("Good morning from the desk."))
    }

    @Test fun plainTextMailIsCutAtItsRule() {
        val parts = split("Hello all, here is the week.\n\nFirst story here with a link https://a.example/1 and more words to read.\n\n---\n\n" +
            "Second story words words https://b.example/2 more words to read today.")
        assertEquals(listOf("https://a.example/1", "https://b.example/2"), parts.map { it.link })
    }

    @Test fun pictureAndTrackingPixelHandledAsSpecified() {
        val blocks = SplitIssue.clean("<p>Text about money and markets for everyone.<img src=\"https://t.example/pixel.gif\" width=\"1\" height=\"1\"></p>")
        assertEquals("Text about money and markets for everyone.", blocks.single().text)
    }

    @Test fun issueWithNoStructureStaysWhole() {
        val parts = split("<p>Only one plain paragraph of text with a link <a href=\"https://x.example/a\">here</a> in the middle of it all.</p>")
        assertEquals(1, parts.size)
        assertEquals("https://x.example/a", parts[0].link)
    }

    private val long = (1..4).joinToString("") { "<p>Paragraph $it of a long letter that goes on about one thing only, at some length.</p>" }

    @Test fun oneHeadingInTheMiddleOfALetterDoesNotCutIt() {
        val part = split("$long<h2>And one more thought</h2>$long").single()
        assertTrue(part.text.startsWith("Paragraph 1") && part.text.contains("And one more thought"))
    }

    @Test fun oneLinkedParagraphInALetterDoesNotCutIt() {
        val linked = "<p><a href=\"https://x.example/1\">This book</a> is the one that I have been reading for all of the last month or so.</p>"
        assertEquals(1, split(long + linked + long).size)
    }

    @Test fun aWholeIssueIsNeverSponsored() {
        assertFalse(split("<p>This issue is sponsored by a bank.</p>$long").single().sponsored)
    }

    @Test fun aMastheadAndALabelAreNoItemsButTheLabelMarksTheOneBelow() {
        val story = "<p>The central bank bought more gold this month, the second time in a year.</p>"
        val parts = split("<h1>The Daily</h1><h2>Gold climbs</h2>$story<h2>Sponsored</h2><h2>A new card</h2>$story")
        assertEquals(listOf("Gold climbs" to false, "A new card" to true), parts.map { it.title to it.sponsored })
    }

    @Test fun headingsInsideAWrapperAreStillHeadings() {
        val story = "<p>The central bank bought more gold this month, the second time in a year.</p>"
        assertEquals(listOf("One", "Two"), split("<font><h2>One</h2>$story<h2>Two</h2>$story</font>").map { it.title })
    }
}
