package dev.oneapp.core.notes

import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Kind
import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FilingTest {
    private val now = 1_000_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun place(
        title: String,
        id: String = title.lowercase().replace(' ', '-'),
        names: List<String> = emptyList(),
        words: Map<String, Double> = emptyMap(),
        links: Set<String> = emptySet(),
        lastWorkAt: Long = 0L,
    ) = Place(Kind.PROJECT, id, title, names, words, links, lastWorkAt)

    // N1.3, check 1: the sample note goes to Photo book, sure
    @Test fun sampleNoteIsSureForPhotoBook() {
        val places = listOf(place("Photo book"), place("Book club notes"))
        val result = guess("Paper for the photo book: 170 g, matte", emptyList(), places, now)
        assertEquals(Filing.SURE, result.filing)
        assertEquals(listOf("photo-book"), result.targets.map { it.id })
        assertEquals("Mentions Photo book", result.targets[0].why)
        assertEquals(6.0, result.targets[0].score)
    }

    // N1.4, check 1 (the rules part): a note with the words of the place is unsure but filed there
    @Test fun aNoteLikeTheOthersInAPlaceIsUnsureButFiledThere() {
        val printers = place("Photo book", words = mapOf("printer" to 0.6, "ink" to 0.8))
        val result = guess("printer ink cheaper", emptyList(), listOf(printers), now)
        assertEquals(Filing.UNSURE, result.filing)
        assertEquals(listOf("photo-book"), result.targets.map { it.id })
        assertEquals("Reads like other notes in Photo book", result.targets[0].why)
        assertTrue(result.targets[0].score in 2.5..5.0, "cosine scores 0 to 5, here ${result.targets[0].score}")
    }

    @Test fun aNoteWithNothingInCommonIsNowhere() {
        val result = guess("unrelated words here", emptyList(), listOf(place("Photo book", words = mapOf("printer" to 1.0))), now)
        assertEquals(Filing.NOWHERE, result.filing)
        assertEquals(emptyList(), result.targets)
    }

    // Score row 1: title or name stands in the note, word for word and in order: 6
    @Test fun titleOrNameInOrderGivesSixAndTheWhy() {
        assertEquals(6.0, scores("photo book", emptyList(), listOf(place("Photo book")), now)[0].score)
        assertEquals("Mentions Photo book", scores("photo book", emptyList(), listOf(place("Photo book")), now)[0].why)
    }

    @Test fun titleOutOfOrderOrPartlyThereGivesNothing() {
        assertEquals(emptyList(), scores("book photo", emptyList(), listOf(place("Photo book")), now))
        assertEquals(emptyList(), scores("photo and a book", emptyList(), listOf(place("Photo book")), now))
    }

    @Test fun aNameCountsLikeATitle() {
        val result = scores("my photo album", emptyList(), listOf(place("Photo book", names = listOf("photo album"))), now)
        assertEquals(6.0, result[0].score)
        assertEquals("Mentions photo album", result[0].why)
    }

    // Score row 2: the same, a single everyday word: 2.5
    @Test fun aSingleEverydayWordGivesTwoAndAHalf() {
        val result = scores("Garden ideas", emptyList(), listOf(place("Garden")), now)
        assertEquals(2.5, result[0].score)
        assertEquals("Mentions Garden", result[0].why)
    }

    @Test fun everyWordOfTheEverydayListGivesTwoAndAHalf() {
        val words = listOf(
            "home", "work", "book", "garden", "house", "study", "reading", "health", "money", "travel", "food", "music", "video", "photo", "note", "idea",
            "plan", "project", "app", "site", "blog", "school", "family", "car", "trip",
        )
        for (word in words) {
            val title = word.replaceFirstChar { it.uppercase() }
            val result = scores("the $word here", emptyList(), listOf(place(title)), now)
            assertEquals(2.5, result[0].score, word)
            assertEquals("Mentions $title", result[0].why, word)
        }
    }

    // Score row 3: a link in the note is one of the place's links, or lies under its repository link: 5
    @Test fun sameLinkGivesFive() {
        val place = place("Photo book", links = setOf("https://github.com/x/y"))
        val result = scores("see it", listOf("https://github.com/x/y"), listOf(place), now)
        assertEquals(5.0, result[0].score)
        assertEquals("Same link as in Photo book", result[0].why)
    }

    @Test fun linkUnderTheRepositoryLinkCounts() {
        val place = place("Photo book", links = setOf("https://github.com/x/y"))
        assertEquals(5.0, scores("see it", listOf("https://github.com/x/y/issues/3"), listOf(place), now)[0].score)
    }

    @Test fun linkThatOnlyStartsTheSameWayDoesNot() {
        val place = place("Photo book", links = setOf("https://github.com/x/y"))
        assertEquals(emptyList(), scores("see it", listOf("https://github.com/x/yz"), listOf(place), now))
    }

    // Score row 4: cosine times 5, from 0 to 5
    @Test fun cosineOfTheWordsGivesUpToFive() {
        val place = place("Photo book", words = mapOf("printer" to 1.0))
        val result = scores("printer", emptyList(), listOf(place), now)
        assertTrue(abs(result[0].score - 5.0) < 1e-9)
    }

    // Score row 5: worked on in the last 24 hours and above 1 so far: plus 0.5
    @Test fun workedOnInTheLastDayAddsHalfWhenAboveOne() {
        val recent = place("Garden", lastWorkAt = now - 60 * 60 * 1000)
        assertEquals(3.0, scores("Garden ideas", emptyList(), listOf(recent), now)[0].score)
    }

    @Test fun workedOnLongAgoAddsNothing() {
        val old = place("Garden", lastWorkAt = now - day - 1)
        assertEquals(2.5, scores("Garden ideas", emptyList(), listOf(old), now)[0].score)
    }

    @Test fun recentWorkAddsNothingWhenTheScoreIsNotAboveOne() {
        val place = place("Photo book", words = mapOf("printer" to 1.0, "zzz" to 9.0), lastWorkAt = now - 60 * 60 * 1000)
        val score = scores("printer", emptyList(), listOf(place), now)[0].score
        assertTrue(abs(score - 5.0 / kotlin.math.sqrt(82.0)) < 1e-9, "no bonus, got $score")
    }

    // Result rules
    @Test fun bestFromFiveIsSure() {
        assertEquals(Filing.SURE, guess("photo book", emptyList(), listOf(place("Photo book")), now).filing)
    }

    @Test fun bestFromTwoAndAHalfIsUnsureAndStillFiled() {
        val result = guess("Garden ideas", emptyList(), listOf(place("Garden")), now)
        assertEquals(Filing.UNSURE, result.filing)
        assertEquals(listOf("garden"), result.targets.map { it.id })
    }

    @Test fun otherPlacesJoinAtFiveOrMoreAtMostThree() {
        val places = listOf(
            place("Alpha one"), place("Beta two"), place("Gamma three"), place("Delta four"), place("Garden"),
        )
        val result = guess("alpha one beta two gamma three delta four garden", emptyList(), places, now)
        assertEquals(Filing.SURE, result.filing)
        assertEquals(listOf("alpha-one", "beta-two", "gamma-three"), result.targets.map { it.id })
    }

    @Test fun placesBelowFiveDoNotJoinASureNote() {
        val places = listOf(place("Photo book"), place("Garden"))
        val result = guess("photo book garden", emptyList(), places, now)
        assertEquals(listOf("photo-book"), result.targets.map { it.id })
    }

    @Test fun scoresGivesEveryPlaceWithAScoreBestFirstIncludingBelowTwoAndAHalf() {
        val places = listOf(
            place("Garden"),
            place("Photo book"),
            place("Other", words = mapOf("printer" to 1.0)),
            place("Low", words = mapOf("printer" to 1.0, "zzz" to 9.0)),
        )
        val result = scores("photo book then printer", emptyList(), places, now)
        assertEquals(listOf("photo-book", "other", "low"), result.map { it.id })
        assertEquals(6.0, result[0].score)
        assertTrue(result[1].score in 0.0..2.5, "other shares a word but is below 2.5, got ${result[1].score}")
        assertTrue(result[2].score in 0.0..2.5, "places below 2.5 are returned too, got ${result[2].score}")
        assertEquals(result.sortedByDescending { it.score }, result)
    }

    @Test fun noPlacesMeansNowhere() {
        val result = guess("anything", emptyList(), emptyList(), now)
        assertEquals(Filing.NOWHERE, result.filing)
        assertEquals(emptyList(), result.targets)
    }

    // N1.4, check 1: what was moved to a place teaches its words
    @Test fun afterTwoPrinterNotesArePutInPhotoBookAPrinterNoteGoesThere() {
        fun places(moved: List<String>): List<Place> {
            val texts = listOf(listOf("Photo book" to 3) + moved.map { it to 2 }, listOf("Book club notes" to 3))
            return placeWords(texts).zip(listOf("Photo book", "Book club notes")) { words, title -> place(title, words = words) }
        }
        val note = "Compared two printers, the cheaper one is fine"
        assertEquals(Filing.NOWHERE, guess(note, emptyList(), places(emptyList()), now).filing)
        val after = guess(note, emptyList(), places(listOf("The cheaper printer is good", "Compared printers at the shop")), now)
        assertEquals("photo-book", after.targets.first().id)
    }

    @Test fun aPlaceKeepsItsSixtyHeaviestWordsAtLengthOne() {
        val many = (1..80).joinToString(" ") { "w$it" }
        val words = placeWords(listOf(listOf("Heavy" to 3, many to 1)))[0]
        assertEquals(60, words.size)
        assertTrue("heavy" in words)
        assertTrue(abs(words.values.sumOf { it * it } - 1.0) < 1e-9)
    }
}
