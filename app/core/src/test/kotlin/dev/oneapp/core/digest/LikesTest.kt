package dev.oneapp.core.digest

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Signal
import dev.oneapp.core.model.SignalKind
import dev.oneapp.core.research.Weigh
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LikesTest {
    private val now = 1_800_000_000_000L

    private fun signal(kind: SignalKind, daysAgo: Int = 0, n: Int = 0) =
        Signal(id = "s$kind$n$daysAgo", at = now - daysAgo * DAY_MS, kind = kind, itemKind = Kind.FINDING, itemId = "f")

    // L1.1, 1: one OPENED gives 0.11; five LINKED give 0.65.
    @Test fun oneOpenedGivesElevenHundredths() {
        assertEquals(0.11, Likes.of(listOf(signal(SignalKind.OPENED)), now), 0.005)
    }

    @Test fun fiveLinkedGiveSixtyFiveHundredths() {
        assertEquals(0.65, Likes.of((0 until 5).map { signal(SignalKind.LINKED, n = it) }, now), 0.005)
    }

    // L1.1, 2: a 45-day-old LINKED counts 1.5 points.
    @Test fun aLinkedFortyFiveDaysAgoCountsOnePointFive() {
        assertEquals(1.5 / (1.5 + 8), Likes.of(listOf(signal(SignalKind.LINKED, daysAgo = 45)), now), 1e-9)
    }

    @Test fun reportedCountsForNothingAndMoreGivesSixPoints() {
        assertEquals(0.0, Likes.of(listOf(signal(SignalKind.REPORTED)), now), 1e-9)
        assertEquals(6.0 / 14, Likes.of(listOf(signal(SignalKind.MORE)), now), 1e-9)
    }

    // L2.1, 2: from 0 toward 0.6 a night moves 0.1; what I asked for goes at once.
    @Test fun aNightMovesAtMostTenHundredths() {
        assertEquals(0.1, Likes.nightly(0.0, 0.6, asked = false), 1e-9)
        assertEquals(-0.1, Likes.nightly(0.0, -0.6, asked = false), 1e-9)
        assertEquals(0.45, Likes.nightly(0.5, 0.45, asked = false), 1e-9)
        assertEquals(0.6, Likes.nightly(0.0, 0.6, asked = true), 1e-9)
    }

    // L2.1, 3: weight -1 with importance 0.7 sorts above weight 1 with importance 0.3.
    @Test fun importantBeatsLikedInTheBlend() {
        val skipped = Weigh.blend(0.5, 0.7, Weigh.engagement(listOf(-1.0)), 1.0)
        val liked = Weigh.blend(0.5, 0.3, Weigh.engagement(listOf(1.0)), 1.0)
        assertTrue(skipped > liked, "$skipped should be above $liked")
    }

    // L2.1, 1: the played-back month: signals each Monday, read each Sunday, one night after another.
    @Test fun aPlayedBackMonthGivesTheTable() {
        val gold = (0 until 4).map { signal(SignalKind.OPENED, n = it) }
        val policy = (0 until 5).map { signal(SignalKind.LEFT_CLOSED, n = it) }
        fun month(monday: (week: Int) -> List<Signal>, asksAt: Int = -1): List<Double> {
            val seen = mutableListOf<Signal>()
            var weight = 0.0
            return (0 until 28).mapNotNull { day ->
                if (day % 7 == 0) seen += monday(day / 7).map { it.copy(at = now + day * DAY_MS) }
                weight = Likes.nightly(weight, Likes.of(seen, now + day * DAY_MS), asked = day == asksAt)
                if (day % 7 == 6) weight else null
            }
        }
        val table = listOf(
            listOf(0.31, 0.46, 0.55, 0.61) to month({ gold }),
            listOf(-0.19, -0.30, -0.38, -0.44) to month({ policy }),
            listOf(0.0, 0.41, 0.38, 0.36) to month({ if (it == 1) listOf(signal(SignalKind.MORE)) else emptyList() }, asksAt = 7),
        )
        for ((wanted, got) in table) wanted.zip(got).forEach { (w, g) -> assertEquals(w, g, 0.01, "$got") }
    }

    @Test fun aDismissedCardIsNotAlsoCountedAsLeftClosed() {
        val entries = opened + finding("gone").copy(state = FindingState.DISMISSED)
        assertTrue(Seen.leftClosed(entries, seen = setOf("gone"), unfolded = emptySet(), seconds = 60, builtAt = built).isEmpty())
    }

    @Test fun theWordsForAWeight() {
        assertEquals("You care a lot about this", Likes.words(0.5))
        assertEquals("You like this", Likes.words(0.49))
        assertEquals("You like this", Likes.words(0.15))
        assertEquals("Nothing special yet", Likes.words(0.14))
        assertEquals("Nothing special yet", Likes.words(-0.15))
        assertEquals("You usually skip this", Likes.words(-0.16))
    }

    // L1.2, 1: two opened, or 19 seconds: no LEFT_CLOSED.
    private fun finding(id: String, openedAt: Long? = null, topicId: String? = null) =
        Finding(id = id, kind = FindingKind.NEWS, title = id, what = id, foundAt = now, openedAt = openedAt, topicId = topicId)

    private val built = now
    private val opened = listOf(finding("o1", built + 1), finding("o2", built + 2), finding("o3", built + 3))

    @Test fun twoOpenedGivesNoLeftClosed() {
        val entries = listOf(finding("o1", built + 1), finding("o2", built + 2), finding("left", topicId = "gold"))
        assertTrue(Seen.leftClosed(entries, seen = setOf("left"), unfolded = emptySet(), seconds = 60, builtAt = built).isEmpty())
    }

    @Test fun nineteenSecondsGivesNoLeftClosed() {
        val entries = opened + finding("left")
        assertTrue(Seen.leftClosed(entries, seen = setOf("left"), unfolded = emptySet(), seconds = 19, builtAt = built).isEmpty())
    }

    @Test fun seenOrUnfoldedSkippedFindingsGetOneAfterAVisit() {
        val entries = opened + finding("onScreen") + finding("unfolded", topicId = "gold") + finding("neverSeen", topicId = "other") +
            finding("openedLater", openedAt = built + 9)
        assertEquals(
            listOf("onScreen", "unfolded"),
            Seen.leftClosed(entries, seen = setOf("onScreen", "openedLater"), unfolded = setOf("gold"), seconds = 20, builtAt = built),
        )
    }
}
