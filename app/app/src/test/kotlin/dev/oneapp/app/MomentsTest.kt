package dev.oneapp.app

import android.content.Intent
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.work.fileWaiting
import dev.oneapp.core.FakeNet
import dev.oneapp.core.Scenes
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import dev.oneapp.data.Fill
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The seven moments of 09-tests.md: the real app on a scene, with only the clock, the network and the phone pretended. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class MomentsTest {
    @get:Rule val compose = createComposeRule()

    private val app: OneApp get() = ApplicationProvider.getApplicationContext()
    private val net = FakeNet()
    private lateinit var graph: AppGraph

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    /** The app on a scene, as it is on the day the scene is written for. */
    private fun lay(scene: String, now: String, online: Boolean = true): TestClock {
        val clock = TestClock(now)
        val made = testGraph(clock, net)
        graph = if (online) made else object : AppGraph(made.context, clock, made.db, net.client()) { override val connected = { false } }
        net.offline = !online
        runBlocking { Fill.into(graph.db, Scenes.of(scene, clock.now())) }
        return clock
    }

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String) = compose.waitUntil(10_000) { shown(text) }
    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()

    private fun <T : KeptRow> rows(table: Table<T>, where: String): List<T> = runBlocking {
        var found = emptyList<T>()
        graph.store.quiet { found = many(table, "SELECT * FROM ${table.name} WHERE deletedAt IS NULL AND $where") }
        found
    }

    @Test fun somethingCatchesMyEye() {
        lay("share", "2027-01-04T10:00", online = false)
        // The share list opens this app's own graph: here it is the test's.
        OneApp::class.java.getDeclaredField("graph\$delegate").apply { isAccessible = true }.set(app, lazyOf(graph))
        // The sheet doesn't fade while TalkBack is on, so a slow computer can't close it before the tap.
        shadowOf(app.getSystemService(AccessibilityManager::class.java)).setTouchExplorationEnabled(true)
        val send = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "Paper for the photo book: 170 g, matte")
        val screen = Robolectric.buildActivity(ShareActivity::class.java, send).setup()

        waitFor("Filed under Photo book")
        compose.onNodeWithText("Saved").assertIsDisplayed()
        val note = rows(Tables.note, "origin = 'SHARED'").single()
        assertEquals("Paper for the photo book: 170 g, matte", note.text)
        assertTrue(net.asked.isEmpty())

        tap("Photo book")
        waitFor("Where does this belong?")
        // The sheet behind has a chip of the same name: this is the one of "Where does this belong?".
        compose.onNode(hasText("Balcony garden") and hasClickAction() and !isSelectable()).performClick()
        val balcony = rows(Tables.project, "title = 'Balcony garden'").single()
        fun inLinks() = rows(Tables.link, "role = 'IN' AND fromId = '${note.id}'")
        compose.waitUntil(10_000) { inLinks().any { it.toId == balcony.id } }

        // Leaving, and the filing that follows it, change nothing more.
        screen.pause().stop()
        compose.waitUntil(10_000) { screen.get().isFinishing }
        runBlocking { fileWaiting(graph) }
        val link = inLinks().single()
        assertEquals(balcony.id to By.ME, link.toId to link.by)
        assertEquals(1, rows(Tables.note, "origin = 'SHARED'").size)
        assertTrue(net.asked.isEmpty())
    }

    /** The words on screen, top to bottom. */
    private fun words(): List<String> = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
        .sortedBy { it.positionInRoot.y }.map { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text } }

    @Test fun backAfterFiveMonths() {
        lay("balcony", "2026-12-22T10:00")
        runBlocking { graph.status.ok("first:end") }
        compose.setContent { App(graph) }
        compose.onNode(hasText("Projects") and isSelectable()).performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Asleep", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Asleep", substring = true) and hasClickAction()).performClick()
        waitFor("Balcony garden")
        tap("Balcony garden")
        waitFor("3 open tasks, 9 done")

        val lines = listOf(
            "Last here 24 July, 5 months ago",
            "You wrote: \"Basil is fine, the mint died in the plastic pot\"",
            "Next: move the mint to clay · written 24 July",
            "For: herbs I can cook with all year",
            "Changed since: GreenDrop kit discontinued (3 October, greendrop.in)",
            "Decided: GreenDrop for watering (10 June). No reason written.",
            "Decided: Clay pots, not plastic, because it cracked (2 June)",
            "3 open tasks, 9 done",
        )
        val screen = words()
        val top = screen.subList(screen.indexOf(lines.first()).coerceAtLeast(0), screen.indexOf(lines.last()) + 1)
        assertEquals(lines, top - setOf("Start", "Change"))

        tap("Start")
        compose.waitUntil(10_000) { rows(Tables.timer, "kind = 'WORK' AND state = 'RUNNING'").isNotEmpty() }
        val project = rows(Tables.project, "title = 'Balcony garden'").single()
        assertEquals(project.id, rows(Tables.timer, "kind = 'WORK'").single().projectId)

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Decisions", substring = true))
        compose.onNode(hasText("Decisions", substring = true) and hasClickAction()).performClick()
        // The card says it once it is opened; folded, it has the date and the reason only.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Add a decision"))
        waitFor("GreenDrop for watering")
        val since = "Since then: GreenDrop kit discontinued (3 October, greendrop.in)"
        assertTrue(!shown(since))
        tap("GreenDrop for watering")
        waitFor(since)
    }
}
