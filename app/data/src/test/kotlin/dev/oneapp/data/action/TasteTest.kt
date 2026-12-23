package dev.oneapp.data.action

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TasteTest {
    private val clock = TestClock("2027-01-04T07:30")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(FindingActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun topic(id: String, title: String = "Gold", everyDays: Double = 2.0, plan: TopicPlan = TopicPlan()) = store.write(By.ME, Action.PlanTopic(title)) {
        did = "Planned $title"
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, plan = plan, stateSince = 0, everyDays = everyDays,
            createdAt = 0, updatedAt = 0))
    }

    private suspend fun source(id: String, title: String = "Mint") = store.write(By.ME, Action.FollowSource(title)) {
        did = "Followed $title"
        put(Tables.source, Source(id = id, kind = SourceKind.FEED, title = title, address = "https://$id.example/feed", createdAt = 0))
    }

    private suspend fun finding(id: String, topicId: String? = "t1", kind: FindingKind = FindingKind.NEWS) = store.quiet {
        put(Tables.finding, Finding(id = id, kind = kind, title = "Gold price falls", what = "Gold fell 2%.", topicId = topicId, foundAt = clock.now()))
    }

    private suspend fun findingSource(findingId: String, sourceId: String) = store.quiet {
        put(Tables.findingSource, FindingSource(id = "fs-$findingId", findingId = findingId, position = 0, sourceId = sourceId, url = "https://x.example/$findingId",
            canonicalUrl = "x.example/$findingId", title = "Gold", site = "x.example", role = SourceRole.MAIN))
    }

    private suspend fun taste(id: String) = store.get(Tables.taste, id)

    // L1.2: the signal of leaving a card closed is taken back when I open it later.

    @Test fun openingItLaterRemovesLeftClosed() = runTest {
        topic("t1"); finding("f1")
        store.quiet { put(Tables.signal, Signal(id = "left", at = clock.now(), kind = SignalKind.LEFT_CLOSED, itemKind = Kind.FINDING, itemId = "f1", topicId = "t1")) }
        runner.run(Action.OpenFinding("f1"))
        assertNull(store.get(Tables.signal, "left"))
    }

    // L1.2: Less on a topic checked every 2 days makes it every 3 days.

    @Test fun lessOnTwoDaysGivesThree() = runTest {
        topic("t1", everyDays = 2.0); finding("f1")
        runner.run(Action.LessLikeThis(Kind.FINDING, "f1"))
        assertEquals(3.0, store.get(Tables.topic, "t1")!!.everyDays, 0.0001)
    }

    @Test fun moreOnTwoDaysGivesAboutOneAndAThird() = runTest {
        topic("t1", everyDays = 2.0); finding("f1")
        runner.run(Action.MoreLikeThis(Kind.FINDING, "f1"))
        assertEquals(1.34, store.get(Tables.topic, "t1")!!.everyDays, 0.0001)
    }

    @Test fun rhythmStaysWithinTheSettingsLimits() = runTest {
        topic("t1", everyDays = 25.0); finding("f1")
        runner.run(Action.LessLikeThis(Kind.FINDING, "f1"))
        assertEquals(30.0, store.get(Tables.topic, "t1")!!.everyDays, 0.0001)
    }

    @Test fun rhythmSetByThePlanIsUnchanged() = runTest {
        topic("t1", everyDays = 2.0, plan = TopicPlan(everyDays = 2.0)); finding("f1")
        runner.run(Action.LessLikeThis(Kind.FINDING, "f1"))
        assertEquals(2.0, store.get(Tables.topic, "t1")!!.everyDays, 0.0001)
    }

    @Test fun moreOnAFindingStepsItsThreeWeightsByMe() = runTest {
        topic("t1", title = "Gold"); source("s1", title = "Mint"); finding("f1"); findingSource("f1", "s1")
        val out = runner.run(Action.MoreLikeThis(Kind.FINDING, "f1"))
        assertEquals("More like this from now on", out.line)
        for (id in listOf("topic:t1", "source:s1", "kind:NEWS")) {
            val row = assertNotNull(taste(id))
            assertEquals(0.4, row.weight, 0.0001)
            assertEquals(By.ME, row.by)
        }
        assertEquals(1, store.db.signal().many(androidx.room.RoomRawQuery("SELECT * FROM signal WHERE kind = 'MORE' AND deletedAt IS NULL")).size)
    }

    @Test fun undoTakesBackSignalWeightsAndRhythm() = runTest {
        topic("t1", everyDays = 2.0); source("s1"); finding("f1"); findingSource("f1", "s1")
        val out = runner.run(Action.LessLikeThis(Kind.FINDING, "f1"))
        runner.run(Action.UndoEntry(out.logId!!))
        assertEquals(2.0, store.get(Tables.topic, "t1")!!.everyDays, 0.0001)
        assertNull(taste("topic:t1"))
        assertNull(taste("source:s1"))
        assertEquals(0, store.db.signal().many(androidx.room.RoomRawQuery("SELECT * FROM signal WHERE kind = 'LESS' AND deletedAt IS NULL")).size)
    }

    @Test fun lessOnATopicMovesOnlyItsWeight() = runTest {
        topic("t1", everyDays = 2.0); source("s1"); finding("f1"); findingSource("f1", "s1")
        runner.run(Action.LessLikeThis(Kind.TOPIC, "t1"))
        assertEquals(-0.4, assertNotNull(taste("topic:t1")).weight, 0.0001)
        assertNull(taste("source:s1"))
    }

    // L2.2: the taste screen sets a weight by me, or hands it back to the app.

    @Test fun muchLessStoresMinusZeroPointEightByMe() = runTest {
        topic("t1", title = "Gold")
        val out = runner.run(Action.SetTaste("topic:t1", -0.8))
        assertEquals("Set Gold to Much less", out.line)
        val row = assertNotNull(taste("topic:t1"))
        assertEquals(-0.8, row.weight, 0.0001)
        assertEquals(By.ME, row.by)
        assertEquals("Gold", row.label)
    }

    @Test fun letTheAppDecideStoresAppAndTheComputedWeight() = runTest {
        topic("t1", title = "Gold")
        store.quiet { put(Tables.signal, Signal(id = "open", at = clock.now(), kind = SignalKind.OPENED, itemKind = Kind.FINDING, itemId = "f1", topicId = "t1")) }
        // Under 5 signals in all every weight is 0.
        runner.run(Action.SetTaste("topic:t1", null))
        assertEquals(0.0, taste("topic:t1")!!.weight, 0.0001)
        (1..4).forEach { n -> store.quiet { put(Tables.signal, Signal(id = "other$n", at = clock.now(), kind = SignalKind.OPENED, itemKind = Kind.FINDING, itemId = "f$n")) } }
        runner.run(Action.SetTaste("topic:t1", -0.8))
        runner.run(Action.SetTaste("topic:t1", null))
        val row = assertNotNull(taste("topic:t1"))
        assertEquals(By.APP, row.by)
        // One opened card is worth 0.11 (L1.1, 1).
        assertEquals(0.11, row.weight, 0.005)
    }

    @Test fun settingAWeightByMeStaysAfterThirtyDays() = runTest {
        topic("t1", title = "Gold")
        runner.run(Action.SetTaste("topic:t1", -0.8))
        clock.forward(days = 30)
        assertEquals(-0.8, assertNotNull(taste("topic:t1")).weight, 0.0001)
        assertEquals(By.ME, taste("topic:t1")!!.by)
    }

    @Test fun undoOfASetWeightGoesBack() = runTest {
        topic("t1", title = "Gold")
        runner.run(Action.SetTaste("topic:t1", 0.4))
        val out = runner.run(Action.SetTaste("topic:t1", -0.8))
        runner.run(Action.UndoEntry(out.logId!!))
        assertEquals(0.4, assertNotNull(taste("topic:t1")).weight, 0.0001)
    }

    @Test fun aWeightOffTheFiveStepsIsRefused() = runTest {
        topic("t1")
        assertFailsWith<CantDo> { runner.run(Action.SetTaste("topic:t1", 0.5)) }
        assertNull(taste("topic:t1"))
    }

    @Test fun aGoneTopicCannotBeSet() = runTest {
        assertFailsWith<CantDo> { runner.run(Action.SetTaste("topic:nope", 0.4)) }
    }

    @Test fun theWordsForTheSteps() {
        assertEquals("Much less", tasteWord(-0.8))
        assertEquals("Less", tasteWord(-0.4))
        assertEquals("As usual", tasteWord(0.0))
        assertEquals("More", tasteWord(0.4))
        assertEquals("Much more", tasteWord(0.8))
        assertEquals("Let the app decide", tasteWord(null))
    }

    @Test fun aKindIsNamedAsTheSheetNamesIt() = runTest {
        runner.run(Action.SetTaste("kind:RELEASE", 0.4))
        assertEquals("New releases", assertNotNull(taste("kind:RELEASE")).label)
    }
}
