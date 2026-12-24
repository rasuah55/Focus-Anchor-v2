package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.Scenes
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.LinkRole
import dev.oneapp.core.model.TaskState
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FillTest {
    private val db = memoryDb()
    private val now = TestClock("2027-01-04T07:30").now()

    @After fun close() = db.close()

    // PK-Q4 passes when: each scene fills a database and search finds its notes
    @Test fun eachSceneFillsAnEmptyDatabaseAndSearchFindsItsNotes() = runTest {
        val words = mapOf("morning" to "printers", "share" to "matte", "balcony" to "basil", "away" to "reference", "week" to "jammed")
        for ((scene, word) in words) {
            val fresh = memoryDb()
            try {
                assertTrue(Fill.isEmpty(fresh), scene)
                val made = Scenes.of(scene, now)
                Fill.into(fresh, made)
                assertFalse(Fill.isEmpty(fresh), scene)
                assertEquals(made.notes.size, fresh.note().many(RoomRawQuery("SELECT * FROM note") {}).size, scene)
                assertEquals(made.projects.size, fresh.project().many(RoomRawQuery("SELECT * FROM project") {}).size, scene)
                assertTrue(fresh.search().find(word, 50).any { it.kind == Kind.NOTE }, "$scene: search for $word found no note")
            } finally {
                fresh.close()
            }
        }
    }

    @Test fun theFullSceneFillsAndSearchFindsItsNotes() = runTest {
        Fill.into(db, Scenes.of("full", now))
        assertFalse(Fill.isEmpty(db))
        assertTrue(db.search().find("printers", 50).any { it.kind == Kind.NOTE })
    }

    @Test fun theBalconySceneHasTheLongExample() = runTest {
        val made = Scenes.of("balcony", TestClock("2026-12-22T07:30").now())
        val garden = made.projects.single { it.title == "Balcony garden" }
        assertEquals(3, made.tasks.count { it.projectId == garden.id && it.state == TaskState.OPEN })
        assertEquals(9, made.tasks.count { it.projectId == garden.id && it.state == TaskState.DONE })
        assertEquals(setOf("Clay pots, not plastic", "GreenDrop for watering"), made.decisions.filter { it.projectId == garden.id }.map { it.choice }.toSet())
        assertEquals("it cracked", made.decisions.single { it.choice == "Clay pots, not plastic" }.reason)
        assertNull(made.decisions.single { it.choice == "GreenDrop for watering" }.reason)
        assertTrue(made.notes.any { it.text.startsWith("Basil is fine") })
        assertEquals(1, made.links.count { it.role == LinkRole.CHANGES })
    }

    @Test fun datesMoveToTodayAndTheTaxProjectIsSensitive() = runTest {
        val made = Scenes.of("morning", TestClock("2027-02-10T07:30").now())
        assertEquals("2027-02-14", made.tasks.single { it.text == "Send the form" }.dueOn)
        val week = Scenes.of("week", now)
        assertTrue(week.projects.single { it.title == "Tax papers" }.sensitive)
        assertEquals(1, week.findings.count { it.title.contains("40%") })
    }
}
