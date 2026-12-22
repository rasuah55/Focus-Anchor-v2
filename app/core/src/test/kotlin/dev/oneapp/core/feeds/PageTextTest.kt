package dev.oneapp.core.feeds

import dev.oneapp.core.TestClock
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PageTextTest {
    private val clock = TestClock()                 // 2027-01-04 07:30 in India, which is 02:00 UTC
    private val url = "https://news.example.com/gold"
    private val hindi = "यह एक परीक्षण वाक्य है, जो हिंदी में लिखा गया है।"
    private val japanese = "今日は金の価格が上がりました。市場の人々は来年も上がると考えています。"

    private fun read(html: String) = PageText.of(html, url, clock)
    private fun page(head: String = "", body: String = "") = "<html><head>$head</head><body>$body</body></html>"
    private fun sentence(tag: String, length: Int = 100) = "$tag " + "x".repeat(length - tag.length - 1)
    private fun utc(text: String) = Instant.parse(text).toEpochMilli()

    // JSON-LD

    @Test fun jsonLdArraysAndGraphsAreFlattenedAndOnlyLdJsonIsRead() {
        val html = page(body = """
            <script type="application/ld+json">[{"@type":"NewsArticle"},{"@graph":[{"@type":"WebPage"},{"@type":"Person"}]}]</script>
            <script type="text/javascript">{"@type":"Ignored"}</script>
            <script type="application/ld+json">{"@type": broken</script>""")
        assertEquals(listOf("NewsArticle", "WebPage", "Person"), read(html).jsonLd.map { it["@type"]!!.jsonPrimitive.content })
    }

    @Test fun brokenJsonLdIsSkipped() = assertTrue(read(page(head = """<script type="application/ld+json">[[[</script>""")).jsonLd.isEmpty())

    // Title

    @Test fun ogTitleComesFirst() =
        assertEquals("Gold rises", read(page(head = """<meta property="og:title" content="Gold rises"><title>Other | Daily</title>""", body = "<h1>Head</h1>")).title)

    @Test fun headlineFromJsonLdComesBeforeThePageTitle() =
        assertEquals("Gold up", read(page(head = """<script type="application/ld+json">{"headline":"Gold up"}</script><title>Other | Daily</title>""")).title)

    @Test fun titleReadsHeadlineAndDateTogether() {
        val r = read(page(head = """<script type="application/ld+json">{"headline":"Gold up","datePublished":"2027-01-04"}</script><title>Gold up | Daily</title>"""))
        assertEquals("Gold up", r.title)
        assertEquals(utc("2027-01-04T00:00:00Z"), r.publishedAt)
    }

    @Test fun titleLosesTheSiteNameAfterAPipe() = assertEquals("Gold up", read(page(head = "<title>Gold up | Daily</title>")).title)

    @Test fun titleLosesTheSiteNameAfterADash() = assertEquals("Gold up", read(page(head = "<title>Gold up - Daily</title>")).title)

    @Test fun titleLosesOnlyTheLastSiteName() = assertEquals("Gold up - Daily", read(page(head = "<title>Gold up - Daily | Site</title>")).title)

    @Test fun h1IsTheLastTitleFallback() = assertEquals("Gold up", read(page(body = "<h1>Gold up</h1>")).title)

    @Test fun blankOgTitleIsSkipped() = assertEquals("Gold up", read(page(head = """<meta property="og:title" content="   "><title>Gold up</title>""")).title)

    // Date

    @Test fun publishedTimeFromEachMetaNameAndFromTimeElements() {
        val expected = utc("2027-01-03T04:30:00Z")
        val metas = listOf(
            """<meta property="article:published_time" content="2027-01-03T10:00:00+05:30">""",
            """<meta name="date" content="2027-01-03T04:30:00Z">""",
            """<meta name="pubdate" content="2027-01-03T04:30:00Z">""",
            """<meta name="publish-date" content="2027-01-03T04:30:00Z">""",
            """<meta name="dc.date" content="2027-01-03T04:30:00Z">""",
        )
        for (tag in metas) assertEquals(expected, read(page(head = tag)).publishedAt, tag)
        assertEquals(expected, read(page(body = """<time datetime="2027-01-03T04:30:00Z">3 Jan</time>""")).publishedAt)
    }

    @Test fun plainDateIsMidnightUtc() = assertEquals(utc("2027-01-03T00:00:00Z"), read(page(head = """<meta name="date" content="2027-01-03">""")).publishedAt)

    @Test fun dateMoreThanADayAheadIsNull() = assertNull(read(page(head = """<meta property="article:published_time" content="2027-01-06T02:00:01Z">""")).publishedAt)

    @Test fun dateExactlyADayAheadIsKept() =
        assertEquals(utc("2027-01-05T02:00:00Z"), read(page(head = """<meta property="article:published_time" content="2027-01-05T02:00:00Z">""")).publishedAt)

    @Test fun unreadableDateIsSkippedForTheNextOne() =
        assertEquals(utc("2027-01-03T00:00:00Z"), read(page(head = """<meta name="date" content="soon"><meta name="pubdate" content="2027-01-03">""")).publishedAt)

    // Author

    @Test fun authorNameFromJsonLd() =
        assertEquals("Asha Rao", read(page(head = """<script type="application/ld+json">{"author":{"@type":"Person","name":"Asha Rao"}}</script>""")).author)

    @Test fun authorFromMetaName() = assertEquals("Asha Rao", read(page(head = """<meta name="author" content="Asha Rao">""")).author)

    @Test fun authorFromRelAuthorLink() = assertEquals("Asha Rao", read(page(body = """<a rel="author" href="/a">Asha Rao</a>""")).author)

    // Language

    @Test fun htmlLangGivesTheLanguageAndTheTextIsKept() {
        val r = read("<html lang=\"hi-IN\"><head></head><body><p>$hindi</p></body></html>")
        assertEquals("hi", r.language)
        assertEquals(hindi, r.text)
    }

    @Test fun ogLocaleIsUsedWhenThereIsNoLang() = assertEquals("hi", read(page(head = """<meta property="og:locale" content="hi_IN">""")).language)

    @Test fun kanaMeansJapaneseAndDevanagariHindi() {
        assertEquals("ja", read(page(body = "<p>$japanese</p>")).language)
        assertEquals("hi", read(page(body = "<p>$hindi</p>")).language)
    }

    @Test fun otherTextIsEnglish() = assertEquals("en", read(page(body = "<p>${sentence("e")}</p>")).language)

    // Paywall

    @Test fun isAccessibleForFreeFalseIsAPaywall() {
        assertTrue(read(page(head = """<script type="application/ld+json">{"isAccessibleForFree":false}</script>""", body = "<p>${sentence("p1")}</p>")).paywall)
        assertFalse(read(page(head = """<script type="application/ld+json">{"isAccessibleForFree":true}</script>""")).paywall)
    }

    @Test fun paywallClassOrIdIsAPaywall() {
        assertTrue(read(page(body = """<div class="site-paywall">x</div>""")).paywall)
        assertTrue(read(page(body = """<div id="paywall-box">x</div>""")).paywall)
    }

    @Test fun subscribePhrasesOnAShortPageArePaywalls() {
        for (phrase in listOf("Subscribe to continue", "Subscribe to read", "To continue reading")) {
            assertTrue(read(page(body = "<p>$phrase to see the rest.</p>")).paywall, phrase)
        }
    }

    @Test fun subscribePhraseIsNoPaywallFromAPageOf1500CharactersOrMore() {
        fun withLength(n: Int) = "subscribe to read " + "x".repeat(n - 18)
        assertTrue(read(page(body = "<p>${withLength(1499)}</p>")).paywall)
        assertFalse(read(page(body = "<p>${withLength(1500)}</p>")).paywall)
    }

    @Test fun ordinaryPageIsNoPaywall() = assertFalse(read(page(body = "<p>${sentence("p1")}</p>")).paywall)

    // Main text

    @Test fun navigationIsLeftOutAndTheArticleParagraphsAreKept() {
        val html = page(body = """<nav><a href="/">Home</a><p>${sentence("menu")}</p></nav><article><p>${sentence("p1")}</p><p>${sentence("p2")}</p><p>${sentence("p3")}</p></article>""")
        assertEquals(listOf(sentence("p1"), sentence("p2"), sentence("p3")).joinToString("\n\n"), read(html).text)
    }

    @Test fun commentsBlockBesideTheArticleIsLeftOut() {
        val comments = (1..10).joinToString("") { "<p>${sentence("c$it")}</p>" }
        val article = (1..3).joinToString("") { "<p>${sentence("a$it")}</p>" }
        assertEquals((1..3).joinToString("\n\n") { sentence("a$it") }, read(page(body = """<div class="comments">$comments</div><div>$article</div>""")).text)
    }

    @Test fun onlyBlocksOf25CharactersOrMoreScore() {
        val shortBlocks = (1..5).joinToString("") { "<p>${"s".repeat(24)}</p>" }
        assertEquals(sentence("b"), read(page(body = "<div>$shortBlocks</div><div><p>${sentence("b")}</p></div>")).text)
        val exactly25 = (1..5).joinToString("") { "<p>${"t".repeat(25)}</p>" }
        assertEquals((1..5).joinToString("\n\n") { "t".repeat(25) }, read(page(body = "<div>$exactly25</div><div><p>${sentence("b")}</p></div>")).text)
    }

    @Test fun commasCountAsScoreIncludingIdeographicOnes() {
        val plain = "<div><p>${sentence("b")}</p></div>"
        assertEquals("x,".repeat(50), read(page(body = plain + "<div><p>${"x,".repeat(50)}</p></div>")).text)
        assertEquals("，、".repeat(50), read(page(body = plain + "<div><p>${"，、".repeat(50)}</p></div>")).text)
    }

    @Test fun lengthAddsAtMostThreePoints() {
        val long = "<div><p>${"x".repeat(1000)}</p></div>"
        val three = "<div>" + (1..3).joinToString("") { "<p>${sentence("t$it")}</p>" } + "</div>"
        assertEquals((1..3).joinToString("\n\n") { sentence("t$it") }, read(page(body = long + three)).text)
    }

    @Test fun containersWhoseTextIsMostlyLinksLoseTheirScore() {
        val linked = "<div><p><a href=\"/x\">${sentence("l")}</a></p></div>"
        val plain = "<div><p>${sentence("b")}</p></div>"
        assertEquals(sentence("b"), read(page(body = linked + plain)).text)
    }

    @Test fun paragraphsThatAreMostlyLinksAreSkipped() {
        val html = page(body = """<article><p>${sentence("p1", 250)}</p><p><a href="/x">${sentence("link", 100)}</a> more</p></article>""")
        assertEquals(sentence("p1", 250), read(html).text)
    }

    @Test fun headingsListsQuotesAndCodeAreJoinedInOrder() {
        val html = page(body = """<article><h2>Heading two</h2><p>${sentence("p", 250)}</p><h3>Heading three</h3><ul><li>Item one</li></ul><blockquote>A quote</blockquote><pre>let x = 1</pre><h4>Heading four</h4></article>""")
        assertEquals(listOf("Heading two", sentence("p", 250), "Heading three", "Item one", "A quote", "let x = 1", "Heading four").joinToString("\n\n"), read(html).text)
    }

    @Test fun shortPagesFallBackToTheArticleThenToTheDescription() {
        assertEquals("Short article text here.", read(page(head = """<meta property="og:description" content="Desc">""", body = "<article>Short article text here.</article>")).text)
        assertEquals("A longer description of the page", read(page(head = """<meta property="og:description" content="A longer description of the page">""", body = "<article>Hi.</article>")).text)
    }

    @Test fun descriptionIsNotUsedWhenTheTextIsLongEnough() {
        val html = page(head = """<meta property="og:description" content="Desc">""", body = "<article><p>${sentence("p", 250)}</p></article>")
        assertEquals(sentence("p", 250), read(html).text)
    }

    @Test fun emptyPageWithBrokenJsonLdAndADescriptionGivesTheDescription() {
        val html = page(head = """<meta property="og:description" content="Short"><script type="application/ld+json">{broken</script>""", body = "<div></div>")
        assertEquals("Short", read(html).text)
    }

    @Test fun removedTagsNeverReachTheText() {
        val noise = listOf(
            "<script>SCRIPT</script>", "<style>STYLE</style>", "<noscript>NOSCRIPT</noscript>", "<nav>NAV</nav>", "<aside>ASIDE</aside>",
            "<footer>FOOT</footer>", "<header>HEAD</header>", "<form>FORM</form>", "<iframe>FRAME</iframe>", "<svg><text>SVG</text></svg>",
            "<button>BUTTON</button>", "<div hidden>HIDDEN</div>", "<div aria-hidden=\"true\">ARIA</div>",
        )
        assertEquals(sentence("keep"), read(page(body = "<article>${noise.joinToString("")}<p>${sentence("keep")}</p></article>")).text)
    }

    @Test fun noiseBlocksByClassOrIdAreLeftOut() {
        val words = listOf("comment", "sidebar", "share", "related", "promo", "advert", "cookie", "newsletter", "breadcrumb", "footer", "menu", "paywall")
        val noise = words.joinToString("") { w ->
            """<div class="x-$w"><p>${sentence("c-$w")}</p></div><div id="$w-y"><p>${sentence("i-$w")}</p></div>"""
        }
        assertEquals(sentence("keep"), read(page(body = "<article>$noise<p>${sentence("keep")}</p></article>")).text)
    }

    @Test fun articleMainAndBodyAreNeverRemovedByTheirNames() {
        assertEquals(sentence("a"), read("""<html><body class="menu"><article class="related"><p>${sentence("a")}</p></article></body></html>""").text)
        assertEquals(sentence("m"), read("""<html><body><main id="cookie-main"><p>${sentence("m")}</p></main></body></html>""").text)
    }

    @Test fun textIsCutAt200000Characters() =
        assertEquals(200_000, read(page(body = "<article><p>${"x".repeat(250_000)}</p></article>")).text.length)

    @Test fun brokenInputNeverThrows() {
        for (html in listOf("", "<<<>>>{{{ ]]", "<script type=\"application/ld+json\">[[[</script><p>")) {
            val r = read(html)
            assertNull(r.title, html)
            assertNull(r.publishedAt, html)
            assertEquals("", r.text, html)
        }
    }

    @Test fun aDateWithoutAZoneIsReadAsUtcAndAPageWithoutLettersHasNoLanguage() {
        val page = PageText.of("<meta name=\"date\" content=\"2020-01-04T10:00:00\"><p>123</p>", "https://a.example/x")
        assertEquals(1578132000000, page.publishedAt)
        assertNull(page.language)
    }
}
