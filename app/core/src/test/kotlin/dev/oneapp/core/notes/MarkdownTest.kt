package dev.oneapp.core.notes

import org.junit.Test
import kotlin.test.assertEquals

class MarkdownTest {
    // N1.6, check 1: the second box flips and nothing else changes
    @Test fun tickingTheSecondBoxFlipsOnlyThatBox() {
        assertEquals("- [ ] a\n- [x] b", tick("- [ ] a\n- [ ] b", 1))
    }

    @Test fun tickingAgainUnticks() {
        assertEquals("- [ ] a\n- [ ] b", tick(tick("- [ ] a\n- [ ] b", 1), 1))
        assertEquals("- [ ] a\n- [ ] b", tick("- [x] a\n- [ ] b", 0))
    }

    @Test fun tickingALineThatIsNoBoxOrNoLineChangesNothing() {
        assertEquals("plain\n- [ ] b", tick("plain\n- [ ] b", 0))
        assertEquals("- [ ] a", tick("- [ ] a", 5))
        assertEquals("- [ ] a", tick("- [ ] a", -1))
    }

    @Test fun textNamesItsKindsOfLines() {
        assertEquals(
            listOf(
                Heading(0, 1, listOf(Plain("Trip"))),
                Bullet(1, listOf(Plain("packing"))),
                Numbered(2, 3, listOf(Plain("tickets"))),
                Checkbox(3, false, listOf(Plain("book hotel"))),
                Checkbox(4, true, listOf(Plain("call mum"))),
                Para(5, listOf(Plain("just words"))),
            ),
            blocks("# Trip\n- packing\n3. tickets\n- [ ] book hotel\n- [x] call mum\njust words"),
        )
    }

    @Test fun headingsNeedASpaceAndLevelsOneToSix() {
        assertEquals(Heading(0, 6, listOf(Plain("six"))), blocks("###### six")[0])
        assertEquals(Para(0, listOf(Plain("#tag"))), blocks("#tag")[0])
        assertEquals(Para(0, listOf(Plain("####### seven"))), blocks("####### seven")[0])
    }

    @Test fun boldItalicAndLinksAreShown() {
        assertEquals(
            listOf(Plain("a "), Bold("bold"), Plain(" and "), Italic("slanted"), Plain(" "), Hyperlink("site", "https://example.com/x")),
            blocks("a **bold** and *slanted* [site](https://example.com/x)")[0].spans,
        )
    }

    // N1.6, check of the sheet: a lone star stays plain
    @Test fun aStarWithASpaceBesideItStaysPlain() {
        assertEquals(listOf(Para(0, listOf(Plain("a * b")))), blocks("a * b"))
        assertEquals(listOf(Para(0, listOf(Plain("a *b")))), blocks("a *b"))
    }

    @Test fun unknownMarksStayAsTheyAre() {
        assertEquals(listOf(Para(0, listOf(Plain("~~gone~~ and <b>x</b> [no link]")))), blocks("~~gone~~ and <b>x</b> [no link]"))
    }

    @Test fun bulletWithoutTextAndNumbersThatAreTooLargeStayPlainOrEmpty() {
        assertEquals(Bullet(0, emptyList()), blocks("- ")[0])
        assertEquals(Para(0, listOf(Plain("99999999999999. big"))), blocks("99999999999999. big")[0])
    }

    @Test fun boldWrapsTheSelectionAndKeepsItSelected() {
        assertEquals("**photo book**" to IntRange(2, 11), apply("photo book", 0, 10, Button.BOLD))
    }

    @Test fun italicWrapsTheSelection() {
        assertEquals("a *b* c" to IntRange(3, 3), apply("a b c", 2, 3, Button.ITALIC))
    }

    @Test fun emptySelectionGivesAPairOfMarksWithTheCaretBetween() {
        assertEquals("photo** book" to IntRange(6, 5), apply("photo book", 5, 5, Button.ITALIC))
    }

    @Test fun headingPrefixesTheLinesTouched() {
        assertEquals("one\n# two" to IntRange(4, 8), apply("one\ntwo", 4, 7, Button.HEADING))
    }

    @Test fun headingTogglesOff() {
        assertEquals("one\ntwo" to IntRange(0, 2), apply("# one\ntwo", 2, 5, Button.HEADING))
    }

    @Test fun listAndCheckboxPrefixLines() {
        assertEquals("- buy paper" to IntRange(0, 10), apply("buy paper", 0, 9, Button.LIST))
        assertEquals("- [ ] buy paper" to IntRange(0, 14), apply("buy paper", 0, 9, Button.CHECKBOX))
    }

    @Test fun checkboxRemovesItsBoxAndTurnsAListItemIntoABox() {
        assertEquals("buy paper" to IntRange(0, 8), apply("- [ ] buy paper", 0, 15, Button.CHECKBOX))
        assertEquals("- [ ] buy paper" to IntRange(0, 14), apply("- buy paper", 0, 11, Button.CHECKBOX))
    }

    @Test fun listRemovesItsDashAndLeavesABoxAlone() {
        assertEquals("buy paper" to IntRange(0, 8), apply("- buy paper", 0, 11, Button.LIST))
        assertEquals("- [ ] buy paper" to IntRange(0, 14), apply("- [ ] buy paper", 0, 15, Button.LIST))
    }

    @Test fun applyKeepsUnknownMarksInTheText() {
        assertEquals("**~~x~~**" to IntRange(2, 6), apply("~~x~~", 0, 5, Button.BOLD))
    }

    @Test fun headingTakesADeeperHeadingOff() {
        assertEquals("two" to IntRange(0, 2), apply("## two", 0, 6, Button.HEADING))
    }
}
