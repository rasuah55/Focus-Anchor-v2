package dev.oneapp.data

import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.FindingActions
import dev.oneapp.data.action.link
import dev.oneapp.data.work.TidyStep
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Deleted and stopped topics, catch-ups that are kept, and the places a filter offers. Today is Monday 4 January 2027. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DigestReachTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val book = DigestBook(store)
    private val runner = ActionRunner(store, listOf(FindingActions(book)))

    @After fun close() = store.db.close()

    private fun at(local: String) = LocalDateTime.parse(local).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()

    private suspend fun topic(id: String, title: String, state: TopicState = TopicState.ACTIVE) = store.write(By.ME, Action.BuildDigest("x")) {
        did = "Followed $title"
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, state = state, stateSince = 0, createdAt = 0, updatedAt = 0))
    }

    private suspend fun finding(id: String, topic: String?) = store.quiet {
        put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = "Story $id", what = "Something happened in $id.", topicId = topic,
            foundAt = clock.now(), relevance = 0.5))
    }

    private suspend fun digest(day: String) = assertNotNull(store.get(Tables.digest, day))
    private suspend fun ids(day: String) = digest(day).parts.flatMap { it.entries }.flatMap { listOf(it.id) + it.groupIds }.toSet()

    @Test fun aTopicDeletedAtNoonIsNotInTheNextDigestAndWhatIKeptIs() = runTest {
        topic("gold", "Gold")
        topic("tea", "Tea", TopicState.STOPPED)
        for (id in listOf("plain", "saved", "linked")) finding(id, "gold")
        finding("stopped", "tea")
        runner.run(Action.SaveFinding("saved"))
        store.write(By.ME, Action.BuildDigest("x")) {
            did = "Linked it"
            put(Tables.project, Project(id = "p", title = "Photo book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
            link(Kind.FINDING to "linked", Kind.PROJECT to "p", LinkRole.HELPS, By.ME)
        }
        clock.set("2027-01-04T12:00")
        store.write(By.ME, Action.BuildDigest("x")) { did = "Deleted Gold"; bin(Tables.topic, get(Tables.topic, "gold")!!) }
        clock.set("2027-01-05T06:00")
        book.build("2027-01-05")
        assertEquals(setOf("saved", "linked"), ids("2027-01-05"))
        val names = digest("2027-01-05").parts.map { it.title.substringBeforeLast(" · ") }
        assertFalse(names.any { it == "gold" || it == "tea" }, "no id as a name: $names")
        // The finding keeps its topic: it is only arranged without it.
        assertEquals("gold", store.get(Tables.finding, "saved")?.topicId)

        // Once the bin has let the topic go for good, what I didn't keep still doesn't come back.
        clock.forward(days = 31)
        TidyStep(store, SettingsBook(store)).run()
        assertEquals(null, store.get(Tables.topic, "gold"))
        book.build("2027-02-05")
        assertEquals(setOf("linked"), ids("2027-02-05") intersect setOf("plain", "linked", "stopped"))
        assertEquals(null, store.get(Tables.finding, "plain")!!.topicId)
    }

    @Test fun aCatchUpIOpenedStaysWhenTheNextOneIsMade() = runTest {
        store.quiet {
            put(Tables.digest, Digest(id = "2027-01-01", kind = DigestKind.DAILY, day = "2027-01-01", builtAt = 0, standing = "", openedAt = at("2027-01-01T08:00")))
            put(Tables.digest, Digest(id = "back-2026-11-01", kind = DigestKind.CATCH_UP, day = "2026-11-01", builtAt = 0, standing = "", openedAt = at("2026-11-01T08:00")))
            put(Tables.digest, Digest(id = "back-2026-12-01", kind = DigestKind.CATCH_UP, day = "2026-12-01", builtAt = 0, standing = ""))
        }
        clock.set("2027-01-20T06:00")
        book.build("2027-01-20")
        assertNotNull(store.get(Tables.digest, "back-2026-11-01"))
        assertEquals(null, store.get(Tables.digest, "back-2026-12-01"))
        assertNotNull(store.get(Tables.digest, "back-2027-01-20"))
    }

    @Test fun thePlacesAreThoseWithFindingsMostFirst() = runTest {
        topic("tea", "Tea")
        topic("gold", "Gold")
        topic("empty", "Empty")
        finding("a", "tea")
        finding("b", "gold")
        finding("c", "gold")
        store.write(By.ME, Action.BuildDigest("x")) {
            did = "Linked and sourced"
            put(Tables.project, Project(id = "p", title = "Photo book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
            link(Kind.FINDING to "a", Kind.PROJECT to "p", LinkRole.HELPS, By.ME)
            put(Tables.source, Source(id = "s", kind = SourceKind.SITE, title = "Mint", address = "livemint.com", createdAt = 0))
            put(Tables.findingSource, FindingSource(id = "a-0", findingId = "a", sourceId = "s", position = 0, url = "https://livemint.com/a",
                canonicalUrl = "https://livemint.com/a", title = "From Mint", site = "livemint.com"))
        }
        val places = store.db.findingQueries().places().first()
        assertEquals(listOf("PROJECT" to "Photo book", "SOURCE" to "Mint", "TOPIC" to "Gold", "TOPIC" to "Tea"), places.map { it.type to it.name })
    }
}
