package dev.oneapp.app.ui.projects

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** N2.2: what changed last in the repository, on the project's page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ProjectRepoTest {
    @get:Rule val compose = createComposeRule()
    private val graph = testGraph(TestClock("2026-12-29T10:00"))

    @Before fun open() = mainInPlace()

    @After fun close() {
        endModels()
        graph.db.close()
    }

    private val change = "Last change in the repository: Fix export, on Friday"
    private val page = ProjectPage(loading = false, title = "Photo book", lines = listOf("No next step written."), repo = listOf(change, "Last release: v2.0, in July"))

    @Test fun theLinesStandOnThePage() {
        compose.shot("project-repo-light") { ProjectScreen(page) {} }
        compose.onNodeWithText(change).assertExists()
        compose.onNodeWithText("Last release: v2.0, in July").assertExists()
        compose.checkRules()
    }

    @Test fun largeText() = compose.shot("project-repo-200", textSize = 2f) { ProjectScreen(page) {} }

    @Test fun theModelReadsTheStatusRows() = runBlocking {
        val now = graph.clock.now()
        graph.db.daoOf(Tables.project).add(Project(id = "p", title = "Photo book", stateSince = now, lastWorkAt = now,
            repoUrl = "github.com/me/tool", createdAt = now, updatedAt = now))
        graph.db.status().add(Status("repo:p", ok = true, at = now - 4 * DAY_MS, lastOkAt = now, detail = "me/tool\nFix export"))
        val state = ProjectModel(graph, "p", wake = false).state.first { !it.loading }
        kotlin.test.assertEquals(listOf(change), state.repo)
    }
}
