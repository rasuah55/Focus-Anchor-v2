package dev.oneapp.app

import android.net.Uri
import dev.oneapp.app.ui.box.askedFor
import dev.oneapp.app.ui.bringin.ImportEvent
import dev.oneapp.app.ui.bringin.ImportModel
import dev.oneapp.app.ui.bringin.ImportState
import dev.oneapp.app.ui.log.LogModel
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals

/** "bring back" lists a deleted project by its name; a backup too big to read is refused with nothing changed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BringBackProjectTest {
    @get:Rule val temp = TemporaryFolder()

    private val graph = testGraph(TestClock("2027-01-04T10:00"))

    @Before fun open() = mainInPlace()

    @After fun close() {
        endModels()
        graph.db.close()
    }

    @Test fun aDeletedProjectIsListedByItsName() = runBlocking {
        val id = graph.runner.run(Action.AddProject("Photo book")).ids.first()
        graph.runner.run(Action.Delete(Kind.PROJECT, id))
        val lines = withTimeout(30_000) { LogModel(graph).state.first { !it.loading && it.deleted.isNotEmpty() }.deleted }
        assertEquals("Photo book", lines.single().name)
        for (words in listOf("photo book", "the Photo book project", "my projects")) assertEquals(listOf(id), askedFor(lines, words).map { it.id }, words)
        assertEquals(emptyList(), askedFor(lines, "balcony"))
    }

    @Test fun aBackupTooBigToReadIsRefusedBeforeAnythingChanges() = runBlocking {
        val file = File(temp.newFolder(), "focus.json").apply { writeText("{\"backup_version\": 2, \"x\": \"" + "a".repeat(11 * 1024 * 1024) + "\"}") }
        val model = ImportModel(graph, biggest = 10L * 1024 * 1024 + 1)
        model.on(ImportEvent.Anchor(Uri.fromFile(file)))
        val state = withTimeout(30_000) { model.state.first { it is ImportState.Start && it.problem != null } }
        assertEquals("This file is too big. Nothing was changed.", (state as ImportState.Start).problem)
    }
}
