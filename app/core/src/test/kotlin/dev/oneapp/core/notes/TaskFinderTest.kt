package dev.oneapp.core.notes

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TaskFinderTest {
    @Test fun unticketedCheckboxLinesAreTasks() {
        assertEquals(listOf("buy paper", "call the printer"), taskLines("- [ ] buy paper\n- [ ] call the printer"))
    }

    @Test fun aTickedLineIsNoTask() {
        assertEquals(emptyList(), taskLines("- [x] buy paper"))
        assertEquals(emptyList(), taskLines("- [X] buy paper"))
        assertEquals(listOf("call mum"), taskLines("- [x] buy paper\n- [ ] call mum"))
    }

    @Test fun taskPartsOfKindsOfAreTasks() {
        assertEquals(listOf("order paper", "call mum"), taskLines("order paper, finished the intro\ncall mum"))
        assertEquals(listOf("need to pay the bill"), taskLines("need to pay the bill"))
    }

    @Test fun repeatsAreDroppedAndAtMostFiveAreKept() {
        assertEquals(listOf("buy paper"), taskLines("buy paper\n- [ ] buy paper"))
        val many = (1..8).joinToString("\n") { "- [ ] task $it" }
        assertEquals((1..5).map { "task $it" }, taskLines(many))
    }

    @Test fun nothingToDoGivesNoTasks() {
        assertEquals(emptyList(), taskLines("the photos look nice"))
        assertEquals(emptyList(), taskLines(""))
    }

    @Test fun sourceLinksAreChannelsShowsPodcastsAndFrontPages() {
        assertTrue(isSourceLink("https://www.youtube.com/@ChannelName"))
        assertTrue(isSourceLink("https://www.youtube.com/channel/UC123"))
        assertTrue(isSourceLink("https://www.youtube.com/c/Name"))
        assertTrue(isSourceLink("https://open.spotify.com/show/abc"))
        assertTrue(isSourceLink("https://podcasts.apple.com/us/podcast/some-show/id123"))
        assertTrue(isSourceLink("https://example.com/"))
        assertTrue(isSourceLink("https://example.com"))
        assertTrue(isSourceLink("https://www.youtube.com/"))
    }

    @Test fun pagesInsideASourceAreNotSourceLinks() {
        assertFalse(isSourceLink("https://www.youtube.com/watch?v=abc"))
        assertFalse(isSourceLink("https://open.spotify.com/episode/xyz"))
        assertFalse(isSourceLink("https://example.com/post/1"))
        assertFalse(isSourceLink("not a link"))
        assertFalse(isSourceLink("mailto:someone@example.com"))
    }

    @Test fun aHeadingIsNoTaskAndABulletCanBeOne() {
        assertEquals(listOf("need to call Mia"), taskLines("# Plan for Monday\n- need to call Mia"))
    }

    @Test fun aPageChosenByItsQueryIsNoFrontPageButTrackingIsIgnored() {
        assertFalse(isSourceLink("https://example.com/?p=12"))
        assertTrue(isSourceLink("https://example.com/?utm_source=x"))
    }
}
