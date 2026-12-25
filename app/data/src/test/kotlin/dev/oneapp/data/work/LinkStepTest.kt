package dev.oneapp.data.work

import dev.oneapp.data.action.link
import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.ProjectActions
import dev.oneapp.data.memoryStore
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LinkStepTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val runner = ActionRunner(store, listOf(CommonActions(), ProjectActions()))
    private val step = LinkStep(store, Places(store, Sensitivity(store.db)), runner)

    @After fun close() = store.db.close()

    private suspend fun project(name: String) = runner.run(Action.AddProject(name)).ids.single()
    private suspend fun finding(id: String, title: String) = store.quiet {
        put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = title, what = "Read it.", foundAt = clock.now()))
    }
    private suspend fun links(role: LinkRole) = store.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE role = '${role.name}'"))
    private suspend fun lines() = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE \"by\" = 'APP' ORDER BY at"))

    private suspend fun planters(): String {
        val id = project("Balcony garden")
        runner.run(Action.AddDecision(id, "Printly for the labels", leansOn = listOf("Printly")))
        return id
    }

    @Test fun aNameADecisionLeansOnIsSuggestedOnce() = runTest {
        val id = planters()
        finding("f1", "Printly opens a second shop")
        step.run(); step.run()
        val link = links(LinkRole.HELPS).single()
        assertEquals(id, link.toId)
        assertEquals(LinkState.SUGGESTED, link.state)
        assertEquals("Touches your choice of Printly", link.why)
        assertEquals("Suggested 1 link", lines().single().did)
        assertEquals(0, links(LinkRole.CHANGES).size)
    }

    @Test fun aChangeIsLinkedToTheDecisionAtOnce() = runTest {
        planters()
        finding("f1", "Printly discontinued")
        step.run(); step.run()
        assertEquals(LinkState.ACTIVE, links(LinkRole.CHANGES).single().state)
        assertEquals(FindingState.NEW, store.get(Tables.finding, "f1")!!.state)
    }

    @Test fun noMeansItIsNotSuggestedAgain() = runTest {
        val id = planters()
        finding("f1", "Printly opens a second shop")
        step.run()
        runner.run(Action.UnlinkFinding("f1", id))
        clock.forward(days = 1); step.run()
        assertEquals(LinkState.DECLINED, links(LinkRole.HELPS).single().state)
    }

    @Test fun undoneSuggestionsStayAway() = runTest {
        planters()
        finding("f1", "Printly opens a second shop")
        step.run()
        store.undo(lines().single().id)
        clock.forward(days = 1); step.run()
        assertEquals(1, links(LinkRole.HELPS).count())
        assertEquals(true, links(LinkRole.HELPS).single().deletedAt != null)
    }

    @Test fun atMostThreeAProjectANight() = runTest {
        planters()
        for (i in 1..5) finding("f$i", "Printly news number $i")
        step.run(); step.run()
        assertEquals(3, links(LinkRole.HELPS).size)
        clock.forward(days = 1); step.run()
        assertEquals(5, links(LinkRole.HELPS).size)
    }

    @Test fun aGoalsSearchCountsForTheProjectUnderIt() = runTest {
        val project = project("Balcony garden")
        store.write(By.ME, Action.AddGoal("seed")) {
            did = "Added test rows"
            put(Tables.goal, Goal(id = "g", title = "Grow food", createdAt = 0, updatedAt = 0))
            put(Tables.topic, Topic(id = "t", kind = TopicKind.OPPORTUNITY, title = "Grants", sentence = "s", stateSince = 0, createdAt = 0, updatedAt = 0))
            link(Kind.TOPIC to "t", Kind.GOAL to "g", LinkRole.FOR, By.ME)
            link(Kind.PROJECT to project, Kind.GOAL to "g", LinkRole.UNDER, By.ME)
            put(Tables.finding, Finding(id = "f1", kind = FindingKind.OPPORTUNITY, title = "A call opens", what = "Read it.", topicId = "t", foundAt = clock.now()))
        }
        step.run()
        assertEquals(project, links(LinkRole.HELPS).single().toId)
    }
}
