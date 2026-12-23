package dev.oneapp.core.posts

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.DigestEntry
import dev.oneapp.core.model.Form
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.PostIdea
import dev.oneapp.core.model.PostIdeaState
import dev.oneapp.core.model.Urgency
import dev.oneapp.core.text.Words
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IdeasTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 23)   // a Wednesday
    private val now = today.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun mat(
        kind: Kind, id: String, type: MaterialType, text: String, daysAgo: Long = 1,
        field: String? = "Photo book", projectId: String? = "photo-book", project: String? = "Photo book",
        reason: String? = null, rejected: String? = null, sources: Int = 1, photos: Boolean = false,
        deadline: LocalDate? = null, publishedAt: Long? = null,
    ) = Material(kind, id, type, text, today.minusDays(daysAgo), field, projectId, project, reason, rejected, null, sources, photos, deadline, publishedAt)

    private fun decision(id: String, choice: String, reason: String?, rejected: String? = null, daysAgo: Long = 2) =
        mat(Kind.DECISION, id, MaterialType.DECISION, choice, daysAgo, reason = reason, rejected = rejected)

    private fun note(id: String, type: MaterialType, text: String, daysAgo: Long = 1, projectId: String? = "photo-book") =
        mat(Kind.NOTE, id, type, text, daysAgo, projectId = projectId)

    private fun task(id: String, text: String, daysAgo: Long = 1) = mat(Kind.TASK, id, MaterialType.TASK_DONE, text, daysAgo)

    private fun finding(
        id: String, text: String, daysAgo: Long = 2, sources: Int = 1, deadline: LocalDate? = null, publishedAt: Long? = null,
    ) = mat(
        Kind.FINDING, id, MaterialType.FINDING, text, daysAgo, field = "Research", projectId = null, project = null,
        sources = sources, deadline = deadline, publishedAt = publishedAt,
    )

    private fun oneOf(type: String, material: List<Material>): Draft = byRules(material, today, zone).single { it.type == type }

    /** A made-up week: 2 decisions with reasons, 1 solved problem, 2 finished tasks, 1 saved finding saying "40%". */
    private fun week() = listOf(
        decision("d1", "Printly", "matte paper is cheaper", rejected = "Inkhouse", daysAgo = 2),
        decision("d2", "the 6x8 size", "it fits the frame", rejected = "the 8x10 size", daysAgo = 3),
        note("p1", MaterialType.NOTE_PROBLEM, "the export drops the last page", daysAgo = 5),
        note("p2", MaterialType.NOTE_PROGRESS, "the export works now after the fix", daysAgo = 4),
        task("t1", "the cover proof"),
        task("t2", "the sample box"),
        finding("f1", "Photo books sell 40% more in December\nA survey of 2,000 buyers.", daysAgo = 2),
    )

    // A1.1 · "a made-up week gives at least 5 ideas by rules, each with a source, a place and an urgency"
    @Test fun aMadeUpWeekGivesAtLeastFiveIdeasEachWithSourcePlaceAndUrgency() {
        val week = week()
        val ideas = byRules(week, today, zone)
        assertTrue(ideas.size >= 5, "only ${ideas.size} ideas")
        assertEquals(ideas.size, ideas.map { it.id }.distinct().size)
        assertEquals(listOf("decision", "decision", "solved", "finished", "finished", "number"), ideas.take(6).map { it.type })
        for (draft in ideas) {
            assertTrue(draft.basedOn.isNotEmpty(), "no source for ${draft.point}")
            val fits = Places.fit(traits(draft, week), null, Words.of(draft.subject).toSet(), Places.STARTING, Likes())
            assertTrue(fits.isNotEmpty(), "no place for ${draft.point}")
            val urgency: Pair<Urgency, String?> = Urgent.of(draft.point, emptyList(), null, draft.type == "number", now, today)
            assertNotNull(urgency.first)
        }
    }

    // A1.1 · "a decision in Photo book 'Printly instead of Inkhouse', reason 'matte paper is cheaper', gives the decision sentence"
    @Test fun aDecisionGivesTheDecisionSentence() {
        val ideas = byRules(listOf(decision("d", "Printly", "matte paper is cheaper", rejected = "Inkhouse")), today, zone)
        assertEquals(1, ideas.size)
        assertEquals(
            "You decided Printly instead of Inkhouse because matte paper is cheaper. Someone choosing between them would like to know.",
            ideas.single().point,
        )
        assertEquals("decision", ideas.single().type)
        assertEquals(listOf(Kind.DECISION to "d"), ideas.single().basedOn)
    }

    @Test fun aDecisionWithNothingRejectedLeavesInstead() {
        assertEquals(
            "You decided Printly because matte paper is cheaper. Someone choosing between them would like to know.",
            oneOf("decision", listOf(decision("d", "Printly", "matte paper is cheaper"))).point,
        )
    }

    @Test fun aDecisionNeedsANonBlankReason() {
        assertTrue(byRules(listOf(decision("d", "Printly", null)), today, zone).isEmpty())
        assertTrue(byRules(listOf(decision("d", "Printly", "   ")), today, zone).isEmpty())
    }

    // A1.1 · "an empty week gives no ideas and no log line"
    @Test fun anEmptyWeekGivesNoIdeas() {
        assertTrue(byRules(emptyList(), today, zone).isEmpty())
    }

    // A1.1 · "running twice adds nothing"
    @Test fun runningTwiceAddsNothing() {
        val week = week()
        val first = byRules(week, today, zone)
        assertEquals(first, byRules(week, today, zone))
        val saved = first.map { Past(PostIdea(id = it.id, point = it.point, whyNow = it.whyNow, subject = it.subject, createdAt = 0L), it.basedOn.map { b -> b.second }) }
        assertTrue(first.none { ok(it, saved, today, 30, zone) })
    }

    @Test fun aSolvedProblemNeedsProgressInTheSameProjectOnTheSameDayOrLater() {
        val problem = note("p", MaterialType.NOTE_PROBLEM, "the export drops the last page", daysAgo = 5)
        val fix = note("f", MaterialType.NOTE_PROGRESS, "the export works now after the fix", daysAgo = 4)
        val solved = oneOf("solved", listOf(problem, fix))
        assertEquals("You got past this: the export drops the last page. How you did it could save someone an evening.", solved.point)
        assertEquals(listOf(Kind.NOTE to "p", Kind.NOTE to "f"), solved.basedOn)

        assertTrue(byRules(listOf(problem, note("f", MaterialType.NOTE_PROGRESS, "works now", daysAgo = 4, projectId = "other")), today, zone).none { it.type == "solved" })
        assertTrue(byRules(listOf(problem, note("f", MaterialType.NOTE_PROGRESS, "works now", daysAgo = 6)), today, zone).none { it.type == "solved" })
        assertTrue(byRules(listOf(problem, note("f", MaterialType.NOTE_PROGRESS, "works now", daysAgo = 5)), today, zone).any { it.type == "solved" })
        assertTrue(byRules(listOf(problem, note("f", MaterialType.NOTE_PROGRESS, "I figured out the cause", daysAgo = 4)), today, zone).any { it.type == "solved" })
        assertTrue(byRules(listOf(problem, note("f", MaterialType.NOTE_PROGRESS, "still fixing it", daysAgo = 4)), today, zone).none { it.type == "solved" })
    }

    @Test fun trigger_wordsAreWholeWords() {
        val ideas = byRules(listOf(note("u", MaterialType.NOTE_PROGRESS, "the book is unfinished", daysAgo = 2)), today, zone)
        assertTrue(ideas.none { it.type == "finished" })
        assertEquals("plain", ideas.single().type)
        assertTrue(byRules(listOf(note("u", MaterialType.NOTE_PROGRESS, "the book is finished", daysAgo = 2)), today, zone).any { it.type == "finished" })
    }

    @Test fun aFinishedTaskOrProgressGivesAFinishedIdea() {
        assertEquals("You finished the cover proof. What it took, and what you'd do differently.", oneOf("finished", listOf(task("t", "the cover proof"))).point)
        assertEquals(
            "You finished the book was shipped. What it took, and what you'd do differently.",
            oneOf("finished", listOf(note("p", MaterialType.NOTE_PROGRESS, "the book was shipped"))).point,
        )
    }

    @Test fun aNumberInAFindingGivesANumberIdeaWithItsMatchedWords() {
        val ideas = byRules(listOf(finding("f", "Photo books sell 40% more in December\nA survey of 2,000 buyers.", daysAgo = 2)), today, zone)
        val draft = ideas.single()
        assertEquals("number", draft.type)
        assertEquals("40%: Photo books sell 40% more in December. Why it's surprising, and what it changes.", draft.point)
        assertEquals("Only one source so far: check the number.", draft.missing)
        assertEquals("You saved this on Monday.", draft.whyNow)
    }

    @Test fun aNumberFromTwoSourcesHasNoMissingLine() {
        assertNull(oneOf("number", listOf(finding("f", "Sales grew 3 times last year", sources = 2))).missing)
    }

    @Test fun numberPatternCoversPercentTimesAndScales() {
        for (text in listOf("Sales grew 3 times last year", "It cost 2 lakh rupees", "Ten 1.5 million readers", "Only 12 crore sold", "Up 25 percent")) {
            assertEquals(listOf("number"), byRules(listOf(finding("f", text)), today, zone).map { it.type }, text)
        }
        assertEquals(listOf("plain"), byRules(listOf(finding("f", "A million thoughts")), today, zone).map { it.type })
    }

    @Test fun anOldIdeaGivesItsMonthAndFirstLine() {
        val old = mat(Kind.NOTE, "o", MaterialType.OLD_IDEA, "Post idea: a series on budgets\nmore details", daysAgo = 282, field = null, projectId = null, project = null)
        val draft = oneOf("old", listOf(old))
        assertEquals("You wrote this in March 2026: \u201CPost idea: a series on budgets\u201D. Is it time?", draft.point)
        assertEquals("From an old note.", draft.whyNow)
        assertEquals(listOf(Kind.NOTE to "o"), draft.basedOn)
    }

    @Test fun twoItemsOfDifferentFieldsSharingAWordJoin() {
        val progress = note("p", MaterialType.NOTE_PROGRESS, "The Mumbai launches were slow", daysAgo = 1)
        val found = finding("f", "Launch timing matters a lot", daysAgo = 3)
        val draft = oneOf("join", listOf(progress, found))
        assertEquals("\u201Claunches\u201D came up in both Photo book and Research. What each taught you about it.", draft.point)
        assertEquals(listOf("Photo book", "Research"), draft.fields)
    }

    @Test fun joinNeedsAWordOfFourLettersOrMoreThatIsNotANumber() {
        val a = note("a", MaterialType.NOTE_PROGRESS, "the ads and 2026 plan", daysAgo = 1)
        val b = finding("b", "ads and 2026 were big", daysAgo = 3)
        assertTrue(byRules(listOf(a, b), today, zone).none { it.type == "join" })
        val sameField = mat(Kind.NOTE, "c", MaterialType.NOTE_PROGRESS, "The Mumbai launches", daysAgo = 1, field = "Research")
        assertTrue(byRules(listOf(sameField, finding("d", "Launch timing", daysAgo = 3)), today, zone).none { it.type == "join" })
    }

    @Test fun plainFindingAndTheNewestProgressPerProject() {
        val finding = finding("f", "The lesson of the wedding shoot\nDetails inside.", daysAgo = 2)
        val older = note("p1", MaterialType.NOTE_PROGRESS, "the cover is printed", daysAgo = 3)
        val newer = note("p2", MaterialType.NOTE_PROGRESS, "the cover is in review", daysAgo = 1)
        val plain = byRules(listOf(finding, older, newer), today, zone).filter { it.type == "plain" }
        assertEquals(
            listOf("Where Photo book stands: the cover is in review.", "You saved The lesson of the wedding shoot. What you make of it."),
            plain.map { it.point },
        )
    }

    @Test fun progressOfNoProjectIsNoPlainIdea() {
        val progress = mat(Kind.NOTE, "p", MaterialType.NOTE_PROGRESS, "the draft is done", daysAgo = 1, field = null, project = null, projectId = null)
        assertTrue(byRules(listOf(progress), today, zone).isEmpty())
    }

    @Test fun anOlderProgressIsNotWhereTheProjectStandsWhenTheNewestIsAlreadyUsed() {
        val older = note("p1", MaterialType.NOTE_PROGRESS, "the cover is in review", daysAgo = 3)
        val newer = note("p2", MaterialType.NOTE_PROGRESS, "the cover is printed and shipped", daysAgo = 1)
        assertEquals(listOf("finished"), byRules(listOf(older, newer), today, zone).map { it.type })
    }

    @Test fun eachItemIsInOneJoinAtMost() {
        val items = listOf("a" to "Research", "b" to "Photo book", "c" to "Garden", "d" to "Tax").map { (id, field) ->
            mat(Kind.NOTE, id, MaterialType.NOTE_PROBLEM, "the timing was wrong", field = field, projectId = id)
        }
        val joins = byRules(items, today, zone).filter { it.type == "join" }
        assertEquals(2, joins.size)
        assertEquals(4, joins.flatMap { it.basedOn }.distinct().size)
    }

    @Test fun aDeadlineThatHasPassedIsNotSaidToClose() {
        val gone = finding("f", "A grant for photo books", deadline = today.minusDays(1))
        assertEquals("You saved this on Monday.", byRules(listOf(gone), today, zone).single().whyNow)
    }

    @Test fun whyNowForFindingsAndTheRest() {
        fun whyOf(item: Material) = byRules(listOf(item), today, zone).single().whyNow
        assertEquals("Closes on Saturday.", whyOf(finding("f", "A grant closes\nDetails.", deadline = today.plusDays(3))))
        assertEquals("Closes on 30 December.", whyOf(finding("f", "A grant closes\nDetails.", deadline = today.plusDays(7))))
        assertEquals("Closes on 10 January 2027.", whyOf(finding("f", "A grant closes\nDetails.", deadline = LocalDate.of(2027, 1, 10))))
        val news = now - 3 * DAY_MS
        assertEquals("In the news this week.", whyOf(finding("f", "A new rule\nDetails.", daysAgo = 2, publishedAt = news)))
        val old = now - 7 * DAY_MS
        assertEquals("You saved this on 14 December.", whyOf(finding("f", "A new rule\nDetails.", daysAgo = 9, publishedAt = old)))
        assertEquals("You did this on Monday.", whyOf(note("p", MaterialType.NOTE_PROGRESS, "the cover is in review", daysAgo = 2)))
    }

    @Test fun pointIsAtMostThirtyWordsAndEndsWithAnEllipsisInsideTheInsertedText() {
        val long = (1..60).joinToString(" ") { "word$it" }
        val draft = oneOf("number", listOf(finding("f", "40% $long\nDetails.")))
        val words = draft.point.split(Regex("\\s+"))
        assertTrue(words.size <= 30, "${words.size} words: ${draft.point}")
        assertTrue(draft.point.contains("\u2026 Why it's surprising"), draft.point)
        assertFalse(draft.point.contains(".."))
        assertTrue(draft.point.startsWith("40%: 40% word1 "), draft.point)
    }

    @Test fun insertedFullStopIsDroppedSoThereIsNoDoubleStop() {
        val draft = oneOf("finished", listOf(task("t", "the cover proof.")))
        assertEquals("You finished the cover proof. What it took, and what you'd do differently.", draft.point)
    }

    @Test fun subjectIsTheTwoLongestWordsOfTheSources() {
        assertEquals("photo book", oneOf("plain", listOf(finding("f", "Photo books sell"))).subject)
    }

    @Test fun traitsOfADraftAreItsOwnSourcesTraits() {
        val a = mat(Kind.FINDING, "f", MaterialType.FINDING, "Photo books sell 40% more", daysAgo = 2, field = "Research", projectId = null, project = null)
        assertEquals(setOf("number"), traits(oneOf("number", listOf(a)), listOf(a)))

        val steps = note("n", MaterialType.NOTE_PROGRESS, "1. Sand the wood\n2. Oil it", daysAgo = 1)
        assertTrue("steps" in traits(oneOf("plain", listOf(steps)), listOf(steps)))
        val firstThen = note("t", MaterialType.NOTE_PROGRESS, "First sand it, then oil it", daysAgo = 1)
        assertTrue("steps" in traits(oneOf("plain", listOf(firstThen)), listOf(firstThen)))
        val choice = decision("d", "Printly", "matte paper is cheaper", rejected = "Inkhouse")
        val choiceDraft = oneOf("decision", listOf(choice))
        assertEquals(setOf("steps", "opinion"), traits(choiceDraft, listOf(choice)).intersect(setOf("steps", "story", "opinion")))

        val solved = oneOf("solved", week())
        assertTrue("story" in traits(solved, week()))
        val mistake = finding("m", "A mistake I made\nDetails.", daysAgo = 2)
        assertTrue("story" in traits(oneOf("plain", listOf(mistake)), listOf(mistake)))

        val photo = mat(Kind.NOTE, "ph", MaterialType.NOTE_PROGRESS, "the cover is in review", daysAgo = 1, photos = true)
        assertTrue("picture" in traits(oneOf("plain", listOf(photo)), listOf(photo)))

        val opinion = finding("o", "I think this is better\nDetails.", daysAgo = 2)
        assertTrue("opinion" in traits(oneOf("plain", listOf(opinion)), listOf(opinion)))
        assertTrue("opinion" in traits(choiceDraft, listOf(choice)))

        val plainFacts = finding("x", "Plain facts only\nDetails.", daysAgo = 2)
        assertEquals(emptySet(), traits(oneOf("plain", listOf(plainFacts)), listOf(plainFacts)))
    }

    // A1.4 · "7 good new ideas give a section of 7 entries"
    @Test fun sevenGoodNewIdeasGiveASectionOfSevenEntries() {
        val ideas = (1..7).map { idea("post:decision:$it", createdAt = 2_000L) }
        val part = Section.of(ideas, lastDigestAt = 1_000L, likes = Likes())
        assertNotNull(part)
        assertEquals("posts", part.key)
        assertEquals("Ideas for posts", part.title)
        assertTrue(part.folded)
        assertEquals(7, part.entries.size)
        assertEquals(DigestEntry(Kind.POST_IDEA, "post:decision:1", Form.FULL, "point 1", "why 1"), part.entries.first())
    }

    // A1.4 · "a day with only plain ones gives none"
    @Test fun aDayWithOnlyPlainIdeasGivesNoSection() {
        val ideas = (1..3).map { idea("post:plain:$it", createdAt = 2_000L) }
        assertNull(Section.of(ideas, lastDigestAt = 1_000L, likes = Likes()))
    }

    // A1.4 · "a SOON idea that was in yesterday's digest is not in today's; a NOW one is"
    @Test fun aSoonIdeaFromYesterdaysDigestIsLeftOutAndANowIdeaIsNot() {
        val lastDigest = 1_000L
        val soon = idea("post:decision:soon", createdAt = 500L, urgency = Urgency.SOON)
        val nowIdea = idea("post:decision:now", createdAt = 500L, urgency = Urgency.NOW)
        val part = Section.of(listOf(soon, nowIdea), lastDigest, Likes())
        assertEquals(listOf("post:decision:now"), part!!.entries.map { it.id })
    }

    @Test fun nowIdeasComeFirstThenTheStrongest() {
        val plainNow = idea("post:finished:a", createdAt = 500L, urgency = Urgency.NOW)
        val decisionSoon = idea("post:decision:b", createdAt = 2_000L)
        val oldNew = idea("post:old:c", createdAt = 2_000L)
        val part = Section.of(listOf(oldNew, decisionSoon, plainNow), 1_000L, Likes())
        assertEquals(listOf("post:finished:a", "post:decision:b", "post:old:c"), part!!.entries.map { it.id })
    }

    @Test fun aLikedSubjectLiftsAPlainIdeaOverTheLine() {
        val liked = idea("post:plain:x", createdAt = 2_000L, subject = "photo book")
        assertNull(Section.of(listOf(liked), 1_000L, Likes()))
        assertEquals(1, Section.of(listOf(liked), 1_000L, Likes(subjects = mapOf("photo book" to 1.0)))!!.entries.size)
    }

    @Test fun onlyNewAndNotDeletedIdeasCount() {
        val kept = idea("post:decision:k", createdAt = 2_000L, state = PostIdeaState.KEPT)
        val used = idea("post:decision:u", createdAt = 2_000L, state = PostIdeaState.USED)
        val deleted = idea("post:decision:d", createdAt = 2_000L, deletedAt = 5L)
        assertNull(Section.of(listOf(kept, used, deleted), 1_000L, Likes()))
    }

    private fun idea(
        id: String, createdAt: Long, urgency: Urgency = Urgency.ANY_TIME, subject: String = "photo book",
        state: PostIdeaState = PostIdeaState.NEW, deletedAt: Long? = null,
    ) = PostIdea(
        id = id, point = "point ${id.substringAfterLast(':')}", whyNow = "why ${id.substringAfterLast(':')}", subject = subject,
        createdAt = createdAt, urgency = urgency, state = state, deletedAt = deletedAt,
    )
}
