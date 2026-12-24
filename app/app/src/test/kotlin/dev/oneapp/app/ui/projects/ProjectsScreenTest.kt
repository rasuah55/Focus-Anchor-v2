package dev.oneapp.app.ui.projects

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.model.*
import dev.oneapp.data.action.link
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** P1.1 as pictures and as the screen's words: the list in its states, the sheet for a new project, the folded sections and More. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ProjectsScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun item(id: String, title: String, line: String, muted: String) = ProjectItem(id, title, line, muted)
    private val working = ProjectGroup(4, listOf(
        item("1", "Photo book", "Order paper", "Last worked on 2 days ago"),
        item("2", "Tax papers", "Scan the receipts", "Last worked on 5 days ago"),
        item("3", "Home server", "Fix export", "Last worked on 3 weeks ago"),
        item("4", "Sell prints", "Nothing yet.", "Last worked on in November"),
    ))
    private val asleep = ProjectGroup(31, listOf(item("5", "Balcony garden", "move the mint to clay", "Last worked on in July")))
    private val full = ProjectsState(
        loading = false, total = 37, working = working, asleep = asleep,
        finished = ProjectGroup(4, emptyList()), dropped = ProjectGroup(2, emptyList()),
    )

    @Test fun light() {
        compose.shot("projects-light") { ProjectsScreen(full) {} }
        compose.checkRules()
    }
    @Test fun dark() = compose.shot("projects-dark", dark = true) { ProjectsScreen(full) {} }
    @Test fun largeText() = compose.shot("projects-200", textSize = 2f) { ProjectsScreen(full) {} }

    @Test fun emptyOffersStartOne() {
        compose.shot("projects-empty") { ProjectsScreen(ProjectsState(loading = false)) {} }
        compose.onNodeWithText("No projects yet.").assertIsDisplayed()
        compose.onNodeWithText("Start one").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun anEmptyListOffersToBringMineIn() {
        val events = mutableListOf<ProjectsEvent>()
        compose.setContent { ProjectsScreen(ProjectsState(loading = false)) { events += it } }
        compose.onNodeWithText("Bring in my list").performClick()
        assertEquals(listOf<ProjectsEvent>(ProjectsEvent.Import), events)
    }

    @Test fun moreThanOnePageOfWorkingProjectsCanBeShown() {
        val events = mutableListOf<ProjectsEvent>()
        compose.setContent { ProjectsScreen(ProjectsState(loading = false, total = 60, working = ProjectGroup(60, working.items.take(1)))) { events += it } }
        compose.onNodeWithText("Show more").performClick()
        assertEquals(listOf<ProjectsEvent>(ProjectsEvent.ShowMore), events)
    }

    @Test fun greyLinesStandInOnlyAfterAMoment() {
        compose.mainClock.autoAdvance = false
        compose.setContent { ProjectsScreen(ProjectsState()) {} }
        compose.onAllNodesWithTag("waiting").assertCountEquals(0)
        compose.mainClock.advanceTimeBy(300)
        compose.onAllNodesWithTag("waiting").assertCountEquals(1)
    }

    @Test fun aSetFilterKeepsItsRowWhenFewProjectsAreLeft() {
        compose.setContent { ProjectsScreen(full.copy(total = 14, filter = Filter(kinds = setOf("ACTIVE")))) {} }
        compose.onNodeWithText("Clear filters").assertIsDisplayed()
    }

    @Test fun workingRowsShowTheirLineAndAge() {
        compose.setContent { ProjectsScreen(full) {} }
        compose.onNodeWithText("Photo book").assertIsDisplayed()
        compose.onNodeWithText("Nothing yet.").assertIsDisplayed()
        compose.onNodeWithText("Last worked on 3 weeks ago").assertIsDisplayed()
        compose.onNodeWithText("Working on").assertIsDisplayed()
    }

    @Test fun foldedSectionsShowTheirCounts() {
        compose.setContent { ProjectsScreen(full) {} }
        compose.onNodeWithText("Asleep · 31").assertIsDisplayed()
        compose.onNodeWithText("Finished · 4").assertIsDisplayed()
        compose.onNodeWithText("Dropped · 2").assertIsDisplayed()
        compose.onAllNodesWithText("Balcony garden").assertCountEquals(0)
        compose.onNodeWithText("Asleep · 31").performClick()
        compose.onNodeWithText("Balcony garden").assertIsDisplayed()
    }

    @Test fun asleepCountReadsTheWholeSection() {
        val forty = full.copy(asleep = ProjectGroup(40, asleep.items))
        compose.setContent { ProjectsScreen(forty) {} }
        compose.onNodeWithText("Asleep · 40").assertIsDisplayed()
    }

    @Test fun filterRowShowsFrom15Projects() {
        compose.setContent { ProjectsScreen(full.copy(total = 15)) {} }
        compose.onNodeWithText("Filter").assertIsDisplayed()
    }

    @Test fun filterRowIsHiddenBelow15Projects() {
        compose.setContent { ProjectsScreen(full.copy(total = 14)) {} }
        compose.onAllNodesWithText("Filter").assertCountEquals(0)
    }

    @Test fun nothingMatchesWhenFiltersLeaveNothing() {
        val none = ProjectsState(loading = false, total = 20, filter = Filter(kinds = setOf("DROPPED")))
        compose.shot("projects-nothing-matches") { ProjectsScreen(none) {} }
        compose.onNodeWithText("Nothing matches these filters.").assertIsDisplayed()
    }

    @Test fun newProjectSheetSendsTheName() {
        val events = mutableListOf<ProjectsEvent>()
        compose.setContent { ProjectsScreen(full) { events += it } }
        compose.onNodeWithText("New project").performClick()
        compose.onNodeWithText("Name").assertIsDisplayed()
        compose.onNodeWithText("Name").performTextInput("Photo book")
        compose.onNodeWithText("Start project").performClick()
        assertEquals(listOf<ProjectsEvent>(ProjectsEvent.Start("Photo book")), events)
    }

    @Test fun aRowTapOpensTheProject() {
        val events = mutableListOf<ProjectsEvent>()
        compose.setContent { ProjectsScreen(full) { events += it } }
        compose.onNodeWithText("Tax papers").performClick()
        assertEquals(listOf<ProjectsEvent>(ProjectsEvent.Open("2")), events)
    }

    @Test fun moreHoldsTheProjectSleepSetting() {
        // Few rows, so More and its setting are both on screen; LazyColumn only draws what it shows.
        val few = ProjectsState(loading = false, total = 1, working = ProjectGroup(1, working.items.take(1)),
            settings = listOf(dev.oneapp.app.ui.parts.SettingItem(dev.oneapp.core.settings.Settings.projectSleepDays, 30)))
        compose.setContent { ProjectsScreen(few) {} }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Quiet days before a project falls asleep").assertIsDisplayed()
    }
}

/** P1.1 as the model does it, on a real graph: the real handlers, the real queries, a database in memory. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectsModelTest {
    private val clock = TestClock()
    private val graph = testGraph(clock)
    private val model by lazy { ProjectsModel(graph) }

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun waitFor(what: (ProjectsState) -> Boolean): ProjectsState = runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

    @Test fun addingTheSameNameTwiceMakesOneRow() {
        model.on(ProjectsEvent.Start("  Photo book "))
        waitFor { it.working.count == 1 }
        model.on(ProjectsEvent.Start("photo book"))
        val s = waitFor { it.undo?.line == "You already have a project called Photo book." }
        assertEquals("You already have a project called Photo book.", s.undo!!.line)
        assertEquals(listOf("Photo book"), s.working.items.map { it.title })
        assertEquals(1, s.working.count)
    }

    @Test fun threeActiveAndFortyAsleep() {
        runBlocking {
            for (i in 1..3) graph.runner.run(Action.AddProject("Active $i"))
            for (i in 1..40) graph.runner.run(Action.AddProject("Asleep $i", asleep = true))
        }
        val s = waitFor { it.working.count == 3 && it.asleep.count == 40 }
        assertEquals(3, s.working.items.size)
        assertEquals(40, s.asleep.count)
    }

    @Test fun aFilterNarrowsTheRowsAndItsUseIsWritten() {
        runBlocking {
            graph.runner.run(Action.AddProject("Active one"))
            graph.runner.run(Action.AddProject("Sleeping one", asleep = true))
        }
        waitFor { it.working.count == 1 && it.asleep.count == 1 }
        model.on(ProjectsEvent.SetFilter(Filter(kinds = setOf("ASLEEP"))))
        val s = waitFor { it.working.count == 0 && it.filterUse.containsKey(FilterKey.KIND) }
        assertEquals(listOf("Sleeping one"), s.asleep.items.map { it.title })
        assertEquals(1, s.filterUse[FilterKey.KIND])
        assertTrue(!s.nothingMatches)
    }

    @Test fun theUseOfAFilterIsKeptByDayInOneStatus() {
        runBlocking { graph.runner.run(Action.AddProject("Photo book")) }
        waitFor { it.working.count == 1 }
        model.on(ProjectsEvent.SetFilter(Filter(kinds = setOf("ACTIVE"))))
        waitFor { it.filterUse[FilterKey.KIND] == 1 }
        clock.forward(minutes = 1)
        model.on(ProjectsEvent.SetFilter(Filter()))
        model.on(ProjectsEvent.SetFilter(Filter(kinds = setOf("ACTIVE"))))
        // Written before the day ends: only a test can use a filter on two days in the same moment, and then the first use may write last.
        runBlocking { withTimeout(30_000) { graph.status.all().first { all -> all.any { it.id == "filter:kind" && it.at == clock.now() } } } }
        clock.forward(days = 1)
        model.on(ProjectsEvent.SetFilter(Filter()))
        model.on(ProjectsEvent.SetFilter(Filter(kinds = setOf("ACTIVE"))))
        waitFor { it.filterUse[FilterKey.KIND] == 2 }
        val kept = runBlocking { graph.status.get("filter:kind") }!!
        assertEquals(2, kept.detail!!.split(',').size)
        clock.forward(days = 29)
        model.on(ProjectsEvent.SetFilter(Filter()))
        model.on(ProjectsEvent.SetFilter(Filter(kinds = setOf("ACTIVE"))))
        waitFor { it.filterUse[FilterKey.KIND] == 2 }
    }

    @Test fun theTopicChipOffersTheTopicsJoinedToAProject() {
        runBlocking {
            val project = graph.runner.run(Action.AddProject("Photo book")).ids.single()
            graph.store.write(By.ME, Action.AddProject("Watch")) {
                did = "Set up the watch"
                put(Tables.topic, Topic(id = "t1", kind = TopicKind.PROJECT_WATCH, title = "Printing", sentence = "printing", stateSince = now, createdAt = now, updatedAt = now))
                put(Tables.topic, Topic(id = "t2", kind = TopicKind.PROJECT_WATCH, title = "Elsewhere", sentence = "elsewhere", stateSince = now, createdAt = now, updatedAt = now))
                link(Kind.TOPIC to "t1", Kind.PROJECT to project, LinkRole.FOR, By.ME)
            }
        }
        val s = waitFor { it.places.topics.isNotEmpty() }
        assertEquals(listOf("Printing"), s.places.topics.map { it.name })
        model.on(ProjectsEvent.SetFilter(Filter(topicId = "t1")))
        waitFor { it.filter.topicId == "t1" && it.working.count == 1 }
    }
}
