package dev.oneapp.core.notes

import dev.oneapp.core.text.Urls
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoteWritingTest {
    private fun links(text: String) = blocks(text).flatMap { it.spans }.filterIsInstance<Hyperlink>().map { it.url }

    // RO-N1, check 1
    @Test fun aBareAddressIsALinkWithoutTheFullStop() {
        assertEquals(listOf(Plain("See "), Hyperlink("https://example.com/a", "https://example.com/a"), Plain(". Then call")),
            blocks("See https://example.com/a. Then call").single().spans)
    }

    @Test fun commasBracketsStarsAndMarkdownLinks() {
        assertEquals(listOf("http://a.example/x", "https://b.example/y"), links("(http://a.example/x), https://b.example/y,"))
        assertEquals(listOf("https://c.example/_a_*b"), links("go https://c.example/_a_*b now"))
        assertEquals(listOf("https://d.example"), links("**read https://d.example**"))
        assertEquals(listOf<Span>(Bold("read "), Hyperlink("https://d.example", "https://d.example")), blocks("**read https://d.example**").single().spans)
        assertEquals(listOf(Hyperlink("Printly", "https://printly.example")), blocks("[Printly](https://printly.example)").single().spans)
        assertEquals(emptyList(), links("example.com and https:// alone"))
    }

    @Test fun onlyAnAddressAndTheOrderOfTheText() {
        assertEquals("https://example.com/pots", Urls.only("  https://example.com/pots "))
        assertNull(Urls.only("Look https://example.com/pots"))
        assertNull(Urls.only("https://example.com/pots."))
        assertEquals(listOf("https://b.example", "https://a.example", "https://z.example"),
            Urls.inOrder(listOf("https://z.example", "https://a.example", "https://b.example"), "https://b.example then https://a.example") { it })
    }

    private fun enter(before: String, after: String = ""): Pair<String, Int>? = entered(before + after, before + "\n" + after, before.length + 1)

    // RO-N2, check 6
    @Test fun enterGoesOnWithAListAndEndsItOnAnEmptyLine() {
        assertEquals("- [ ] milk\n- [ ] " to 17, enter("- [ ] milk"))
        assertEquals("- [ ] milk\n" to 11, enter("- [ ] milk\n- [ ] "))
        assertNull(enter("plain wo", "rds"))
    }

    @Test fun enterInListsAndNumbers() {
        assertEquals("- a\n- " to 6, enter("- a"))
        assertEquals("4. a\n5. " to 8, enter("4. a"))
        assertEquals("- [x] a\n- [ ] " to 14, enter("- [x] a"))
        assertEquals("- mi\n- lk\nx" to 7, enter("- mi", "lk\nx"))
        assertEquals("a\n\nb" to 2, enter("a\n- ", "\nb"))
        assertNull(enter("-", " milk"))
        assertNull(enter("", "- milk"))
        assertNull(entered("- a", "- ab", 4))
    }

    @Test fun theEndOfALine() {
        assertEquals(2, lineEnd("ab\ncd\n", 0))
        assertEquals(5, lineEnd("ab\ncd\n", 1))
        assertEquals(6, lineEnd("ab\ncd\n", 2))
        assertEquals(6, lineEnd("ab\ncd\n", 9))
    }
}
