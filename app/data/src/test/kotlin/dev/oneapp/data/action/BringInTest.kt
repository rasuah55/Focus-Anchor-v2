package dev.oneapp.data.action

import androidx.room.RoomRawQuery
import dev.oneapp.core.MadeUp
import dev.oneapp.core.TestClock
import dev.oneapp.core.file
import dev.oneapp.core.model.*
import dev.oneapp.core.sync.OneFile
import dev.oneapp.core.sync.readOneFile
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The first example of B3.4. */
private const val PHOTO_BOOK = """{"format": "one-projects", "version": 1, "projects": [
 {"key": "notion:p1", "title": "Photo book", "purpose": "A printed book of the trip", "names": ["album"], "field": "design",
  "repo": "https://github.com/example/photo-book", "createdOn": "2026-03-01", "lastWorkedOn": "2026-11-02",
  "leftOff": "Chose the layout, photos not sorted", "nextStep": "Sort the photos",
  "decisions": [{"choice": "Print with Printly", "rejected": ["Home printer"], "reason": "Better paper", "on": "2026-08-01", "leansOn": ["Printly"]}]}]}"""

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BringInTest {
    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)

    @After fun close() = store.db.close()

    private fun made(name: String): OneFile = readOneFile(String(MadeUp.file(name)))
    private suspend fun <T : KeptRow> all(table: Table<T>): List<T> = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name} WHERE deletedAt IS NULL"))
    private suspend fun rows(): Int = Tables.all.filter { it != Tables.log && it != Tables.logChange }.sumOf { all(it).size }
    private suspend fun logs() = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log ORDER BY rev"))
    private fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(clock.zone()).toLocalDate()

    // B3.4, 1
    @Test fun theFirstExampleGivesASleepingProjectItsDecisionAndWhereItStands() = runTest {
        val brought = bringIn(store, readOneFile(PHOTO_BOOK))

        val project = all(Tables.project).single()
        assertEquals(ProjectState.ASLEEP, project.state)
        assertEquals("notion:p1", project.outsideKey)
        assertEquals("Sort the photos", project.nextStep)
        assertEquals(listOf("album"), project.names)
        assertEquals("https://github.com/example/photo-book", project.repoUrl)
        assertEquals(LocalDate.parse("2026-11-02"), day(project.lastWorkAt))
        val decision = all(Tables.decision).single()
        assertEquals("Print with Printly", decision.choice)
        assertEquals(LocalDate.parse("2026-08-01"), day(decision.decidedAt))
        assertEquals(listOf("Printly"), decision.leansOn)
        val note = all(Tables.note).single()
        assertEquals("Chose the layout, photos not sorted", note.text)
        assertEquals(NoteOrigin.FILE, note.origin)
        assertEquals(LocalDate.parse("2026-11-02"), day(note.createdAt))
        val link = all(Tables.link).single()
        assertEquals(listOf(note.id, project.id), listOf(link.fromId, link.toId))
        assertTrue(all(Tables.task).isEmpty() && all(Tables.ask).isEmpty())
        assertEquals("Brought in 1 project", brought.line)
        assertEquals("Brought in 1 project", logs().single().did)
    }

    // B3.4, 2
    @Test fun theSameFileAgainAddsNothing() = runTest {
        for (file in listOf(readOneFile(PHOTO_BOOK), made("one-projects.json"), made("one-interests.json"))) bringIn(store, file)
        val before = rows()
        val lines = logs().size
        for (file in listOf(made("one-projects.json"), made("one-interests.json"))) {
            val again = bringIn(store, file)
            assertNull(again.logId)
            assertNull(again.line)
            assertTrue(again.topics.isEmpty())
        }
        assertEquals(3, bringIn(store, made("one-projects.json")).already)
        assertEquals(before, rows())
        assertEquals(lines, logs().size)
    }

    @Test fun undoLeavesNothingLiveAndTheFileBringsItAllBack() = runTest {
        for (name in listOf("one-projects.json", "one-interests.json")) {
            val brought = bringIn(store, made(name))
            val there = rows()
            assertTrue(there > 0)
            store.undo(brought.logId!!)
            assertEquals(0, rows())
            bringIn(store, made(name))
            assertEquals(there, rows())
            store.undo(logs().last().id)
        }
    }

    @Test fun whatIHaveSinceChangedStaysMine() = runTest {
        bringIn(store, readOneFile(PHOTO_BOOK))
        val project = all(Tables.project).single()
        store.write(By.ME, dev.oneapp.core.action.Action.BringIn("test", 1)) {
            did = "Changed"
            put(Tables.project, project.copy(title = "Trip book", state = ProjectState.ACTIVE))
        }
        bringIn(store, readOneFile(PHOTO_BOOK))
        assertEquals("Trip book", all(Tables.project).single().title)
        assertEquals(ProjectState.ACTIVE, all(Tables.project).single().state)
    }

    @Test fun aBadEntryIsListedAndTheRestComesIn() = runTest {
        val brought = bringIn(store, readOneFile("""{"format":"one-projects","version":1,"projects":[{"key":"a","title":"A"},{"key":"b"}]}"""))
        assertEquals(listOf("project 2 has no title"), brought.bad)
        val project = all(Tables.project).single()
        assertNull(project.nextStep)
        assertTrue(all(Tables.note).isEmpty())
        assertEquals(clock.now(), project.lastWorkAt)
    }

    @Test fun anUnknownOrNewerFileChangesNothing() = runTest {
        assertNull(bringIn(store, readOneFile("hello")).logId)
        assertNull(bringIn(store, readOneFile("""{"format":"one-projects","version":2,"projects":[]}""")).logId)
        assertEquals(0, rows())
        assertTrue(logs().isEmpty())
    }

    // I5.3, 1 and 2
    @Test fun elevenInterestsGiveElevenTopicsOnceWithTheirRhythm() = runTest {
        val topics = (1..11).joinToString(",") { """{"key":"t$it","sentence":"Interest $it","area":"Finance","everyDays":7}""" }
        val file = readOneFile("""{"format":"one-interests","version":1,"topics":[$topics]}""")
        val first = bringIn(store, file)
        val second = bringIn(store, file)

        val made = all(Tables.topic).filter { it.kind != TopicKind.AREA }
        assertEquals(11, made.size)
        assertEquals(11, first.topics.size)
        assertTrue(second.topics.isEmpty())
        assertEquals(11, second.already)
        assertEquals(made.map { it.id }.toSet(), first.topics.toSet())
        assertTrue(made.all { it.state == TopicState.PLANNED && it.preset == "import:${it.title}" })
        assertTrue(made.all { it.plan.everyDays == 7.0 && it.everyDays == 7.0 })
        assertEquals("Finance", all(Tables.topic).single { it.kind == TopicKind.AREA }.title)
        assertEquals("Brought in 11 topics", first.line)
    }

    @Test fun theInterestsFileGivesPlansSourcesProfileAndOpportunities() = runTest {
        val brought = bringIn(store, made("one-interests.json"))

        val gold = all(Tables.topic).single { it.title == "What moves gold" }
        assertEquals(listOf(PlanQuery("gold price central bank", Place.NEWS, "en")), gold.plan.queries)
        assertEquals(listOf("gold"), gold.plan.must)
        assertEquals(listOf("jewellery"), gold.plan.not)
        val area = all(Tables.topic).single { it.kind == TopicKind.AREA }
        assertEquals(area.id, gold.parentId)
        val source = all(Tables.source).single()
        assertTrue(source.picked)
        assertEquals(By.ME, source.trustBy)
        assertEquals(3, source.trust)
        assertEquals("writing", all(Tables.profileFact).single().value)
        val opportunity = all(Tables.opportunity).single()
        val finding = all(Tables.finding).single()
        assertEquals(finding.id, opportunity.id)
        assertEquals("Data writing fellowship", finding.what)
        assertEquals(FindingKind.OPPORTUNITY, finding.kind)
        assertEquals(FindingState.READ, finding.state)
        assertEquals(OppState.INTERESTED, opportunity.state)
        assertEquals("2027-02-01", opportunity.deadline)
        assertEquals("Ask for a reference first", all(Tables.note).single { it.aboutId == finding.id }.text)
        assertEquals("Brought in 2 topics, 1 source, 1 profile line and 1 opportunity", brought.line)
    }

    @Test fun aSourceOfATopicIsLinkedAndOneAddressIsOneSource() = runTest {
        bringIn(store, readOneFile("""{"format":"one-interests","version":1,"topics":[{"key":"t1","sentence":"Gold"}],
            "sources":[{"address":"https://example.org/feed","topic":"t1"},{"address":"https://www.example.org/feed?utm_source=x"}]}"""))
        val source = all(Tables.source).single()
        assertEquals(false, source.picked)
        val link = all(Tables.link).single()
        assertEquals(LinkRole.LOOKS_IN, link.role)
        assertEquals(source.id, link.toId)
    }

    @Test fun twoDecisionsOfOneChoiceAndDayAreBothKept() = runTest {
        val file = readOneFile("""{"format":"one-projects","version":1,"projects":[{"key":"a","title":"A","decisions":[
            {"choice":"Wait","reason":"Price"},{"choice":"Wait","reason":"Weather"}]}]}""")
        bringIn(store, file)
        bringIn(store, file)
        assertEquals(listOf("Price", "Weather"), all(Tables.decision).map { it.reason.orEmpty() }.sorted())
    }

    @Test fun aTopicThatComesBackBringsItsAreaWithIt() = runTest {
        val file = readOneFile("""{"format":"one-interests","version":1,"topics":[{"key":"a","sentence":"Gold","area":"Finance"}]}""")
        store.undo(bringIn(store, file).logId!!)
        bringIn(store, file)
        val area = all(Tables.topic).single { it.kind == TopicKind.AREA }
        assertEquals(area.id, all(Tables.topic).single { it.kind != TopicKind.AREA }.parentId)
    }

    @Test fun aNameIMadeMyselfSinceWinsOverTheBinnedOne() = runTest {
        val file = readOneFile("""{"format":"one-interests","version":1,"topics":[{"key":"a","sentence":"Gold"}]}""")
        store.undo(bringIn(store, file).logId!!)
        bringIn(store, readOneFile("""{"format":"one-interests","version":1,"topics":[{"key":"b","sentence":"Gold"}]}"""))
        bringIn(store, file)
        assertEquals(1, all(Tables.topic).size)
    }

    @Test fun aKnownNameIsSkipped() = runTest {
        bringIn(store, readOneFile("""{"format":"one-interests","version":1,"topics":[{"key":"a","sentence":"Gold"}]}"""))
        val again = bringIn(store, readOneFile("""{"format":"one-interests","version":1,"topics":[{"key":"b","sentence":"gold"}]}"""))
        assertEquals(1, again.already)
        assertEquals(1, all(Tables.topic).size)
    }
}
