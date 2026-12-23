package dev.oneapp.core.posts

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Words
import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlacesTest {
    private val now = 1_000_000_000_000L

    private fun near(expected: Double, actual: Double) = assertTrue(abs(expected - actual) < 1e-9, "expected $expected but was $actual")

    @Test fun startingRowsAreInTableOrderAndTheNewsletterIsOff() {
        assertEquals(
            listOf("place-substack", "place-medium", "place-video", "place-tweet", "place-thread", "place-threads", "place-instagram", "place-newsletter", "place-linkedin"),
            Places.STARTING.map { it.id })
        assertEquals((0..8).toList(), Places.STARTING.map { it.position })
        assertEquals(listOf("essay", "story", "Reels, TikTok, Shorts", "tweet", "thread", "post", "carousel", "private issue", "post"), Places.STARTING.map { it.format })
        assertEquals(listOf(true, true, true, true, true, true, true, false, true), Places.STARTING.map { it.on })
        assertEquals(listOf("steps", "story", "opinion"), Places.STARTING[0].needs)
    }

    /** A2.1, 1: number and steps give thread, essay, video, carousel in that order. */
    @Test fun numberAndStepsGiveThreadEssayVideoCarousel() {
        val fits = Places.fit(setOf("number", "steps"), "40%", emptySet(), Places.STARTING, Likes())
        assertEquals(
            listOf(
                PostFit("place-thread", "Go through the steps, one per post.", "4 to 10 posts"),
                PostFit("place-substack", "The whole argument, starting with why it matters to you.", "800 to 1,500 words"),
                PostFit("place-video", "Open on 40%.", "20 to 60 seconds"),
                PostFit("place-instagram", "One step per slide, the takeaway last.", "4 to 10 slides"),
            ), fits)
    }

    /** A2.1, 2: opinion alone gives tweet and Threads (2) above essay and Medium (1); LinkedIn is not ahead of them. */
    @Test fun opinionAloneRanksTweetAndThreadsAboveEssayAndMedium() {
        val fits = Places.fit(setOf("opinion"), null, emptySet(), Places.STARTING, Likes())
        assertEquals(
            listOf(
                PostFit("place-tweet", "The one claim, on its own.", "under 280 characters"),
                PostFit("place-threads", "Say it casually and end with a question.", "under 500 characters"),
                PostFit("place-substack", "The whole argument, starting with why it matters to you.", "800 to 1,500 words"),
                PostFit("place-medium", "Name the problem in the headline.", "about 1,600 words"),
            ), fits)
        assertFalse(fits.any { it.placeId == "place-linkedin" })
    }

    @Test fun shortVideoOpensOnTheQuestionWhenThereIsNoNumber() {
        val fits = Places.fit(setOf("number", "picture", "story"), null, emptySet(), Places.STARTING, Likes())
        assertTrue(PostFit("place-video", "Open on the question.", "20 to 60 seconds") in fits)
    }

    @Test fun aSwitchedOffPlaceIsNeverListed() {
        val fits = Places.fit(setOf("story", "opinion"), null, emptySet(), Places.STARTING, Likes())
        assertTrue(fits.isNotEmpty())
        assertFalse(fits.any { it.placeId == "place-newsletter" })
    }

    @Test fun nothingFitsGivesTheTweetOnlyWhenTheTweetIsOn() {
        assertEquals(listOf(PostFit("place-tweet", "The one claim, on its own.", "under 280 characters")),
            Places.fit(emptySet(), null, emptySet(), Places.STARTING, Likes()))
        val tweetOff = Places.STARTING.map { if (it.id == "place-tweet") it.copy(on = false) else it }
        assertEquals(emptyList(), Places.fit(emptySet(), null, emptySet(), tweetOff, Likes()))
        assertEquals(emptyList(), Places.fit(emptySet(), null, emptySet(), emptyList(), Likes()))
    }

    /** A2.2, 1: a second X thread with subjects "plants" takes a balcony idea and not a tax one. */
    @Test fun aPlaceWithSubjectsTakesOnlyIdeasOnThoseSubjects() {
        val balcony = PostPlace(id = "x-balcony", name = "X", format = "thread", account = "balcony", subjects = listOf("plants"),
            shape = "4 to 10 posts", needs = listOf("steps", "number"), position = 9)
        val places = Places.STARTING + balcony
        val balconyFits = Places.fit(setOf("steps", "number"), null, Words.of("Balcony plants, watering in summer").toSet(), places, Likes())
        assertTrue(PostFit("x-balcony", "Go through the steps, one per post.", "4 to 10 posts") in balconyFits)
        val taxFits = Places.fit(setOf("steps", "number"), null, Words.of("Tax on mutual funds").toSet(), places, Likes())
        assertFalse(taxFits.any { it.placeId == "x-balcony" })
        assertTrue(taxFits.any { it.placeId == "place-thread" })
    }

    /** A1.3, 4: two used ideas on X and one turned down on Medium put X above Medium at equal fit. */
    @Test fun usedOnXAndTurnedDownOnMediumPutXAboveMedium() {
        fun idea(id: String, placeId: String, state: PostIdeaState) = PostIdea(id = id, point = "p", whyNow = "w", subject = "s-$id",
            fits = listOf(PostFit(placeId, "a", "b")), state = state, createdAt = now)
        val likes = PostLikes.of(listOf(
            idea("u1", "place-thread", PostIdeaState.USED),
            idea("u2", "place-thread", PostIdeaState.USED),
            idea("t1", "place-medium", PostIdeaState.TURNED_DOWN),
        ), now)
        // Thread: steps 2 + number 1. Medium: story 2 + steps 1. Both 3 before likes.
        val fits = Places.fit(setOf("steps", "number", "story"), null, emptySet(), Places.STARTING, likes).map { it.placeId }
        assertTrue("place-medium" in fits)
        assertTrue(fits.indexOf("place-thread") < fits.indexOf("place-medium"))
    }

    @Test fun likesWeighAUsedIdeaFreshThenHalveEvery45Days() {
        val fresh = PostIdea(id = "a", point = "p", whyNow = "w", subject = "plants", fits = listOf(PostFit("place-thread", "x", "y")),
            state = PostIdeaState.USED, createdAt = now)
        val likes = PostLikes.of(listOf(fresh), now)
        near(6.0 / 14.0, likes.subjects.getValue("plants"))
        near(6.0 / 14.0, likes.places.getValue("place-thread"))
        near(6.0 / 14.0, likes.shapes.getValue("y"))

        val old = fresh.copy(id = "b", state = PostIdeaState.KEPT, decidedAt = now - 45 * DAY_MS)
        near(1.5 / 9.5, PostLikes.of(listOf(old), now).subjects.getValue("plants"))
    }

    @Test fun aNewIdeaAndAFadedOneWeighLittleOrNothing() {
        val new = PostIdea(id = "n", point = "p", whyNow = "w", subject = "plants", createdAt = now)
        assertTrue(PostLikes.of(listOf(new), now).subjects.isEmpty())
        val faded = new.copy(id = "f", state = PostIdeaState.FADED)
        near(-0.4 / 8.4, PostLikes.of(listOf(faded), now).subjects.getValue("plants"))
    }
}
