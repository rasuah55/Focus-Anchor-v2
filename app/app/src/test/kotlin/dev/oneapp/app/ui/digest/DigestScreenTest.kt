package dev.oneapp.app.ui.digest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import dev.oneapp.app.ui.parts.findingCard
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.FindingEvent
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.action.link
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** D3.1's four digests drawn, F3.1 1 (a chip jumps and unfolds), and what a digest does when it is read, tapped and changed. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class DigestScreenTest {
    private val clock = TestClock("2027-01-05T08:00")
    private val graph = object : AppGraph(ApplicationProvider.getApplicationContext(), clock,
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build(), FakeNet().client()) {
        override val connected = { true }
    }
    private val models = mutableMapOf<String, DigestModel>()
    private val went = mutableListOf<Route>()
    @get:Rule val compose = createComposeRule()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun model(day: String = DAY) = models.getOrPut(day) { DigestModel(graph, day) }

    private fun finding(id: String, title: String, what: String = "$title happened.", topic: String? = "markets", deadline: String? = null, form: Form = Form.FULL) =
        Finding(id = id, kind = FindingKind.NEWS, title = title, what = what, topicId = topic, url = "https://rbi.org.in/$id", foundAt = clock.now() - 3_600_000,
            deadline = deadline, whyMe = "Fits What moves gold.", form = form)

    private fun source(findingId: String, n: Int, site: String, trust: Int = 5, why: String = "Official figures") = FindingSource(
        id = "$findingId-$n", findingId = findingId, position = n, url = "https://$site/$findingId", canonicalUrl = "https://$site/$findingId",
        title = "From $site", site = site, publishedAt = clock.now() - 3_600_000, trust = trust, trustWhy = why,
    )

    private fun put(vararg findings: Finding) = runBlocking { graph.store.quiet { findings.forEach { put(Tables.finding, it) } } }

    private fun digest(standing: String, vararg parts: DigestPart, day: String = DAY, notice: String? = null) = runBlocking {
        graph.store.quiet { put(Tables.digest, Digest(id = day, kind = DigestKind.DAILY, day = day, builtAt = clock.now() - 60_000, standing = standing, notice = notice, parts = parts.toList())) }
    }

    private fun entry(f: Finding, why: String? = null) = DigestEntry(Kind.FINDING, f.id, f.form, f.what, why)
    private fun top(vararg f: Finding) = DigestPart("top", "Most important", f.map { entry(it) }, folded = false)
    /** A section of n entries whose findings are made too. */
    private fun section(key: String, name: String, n: Int): DigestPart {
        val findings = (1..n).map { finding("$key-$it", "$name story $it", topic = key) }
        put(*findings.toTypedArray())
        return DigestPart(key, "$name · $n", findings.map { entry(it) })
    }
    private fun day(vararg lines: String) = DigestPart("today", "Your day", lines.mapIndexed { i, l -> DigestEntry(Kind.TASK, "task$i", Form.ONE_LINE, l) }, folded = false)
    private fun end(text: String = "That's everything for today.") = DigestPart("end", text, emptyList(), folded = false)

    /** The project "Photo book" with its task "Order paper", which gives "Next: Order paper · Photo book". */
    private fun photoBook() = runBlocking {
        graph.store.write(By.ME, Action.AddNote("x")) {
            did = "x"
            put(Tables.project, Project(id = "book", title = "Photo book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
            put(Tables.task, Task(id = "task0", text = "Order paper", projectId = "book", createdAt = 0, updatedAt = 0))
        }
    }

    private fun ordinary() {
        photoBook()      // "Your day" on today's digest is read live
        val fellowship = finding("f1", "Print fellowship closes on Friday", "A six-month writing fellowship. It pays ₹60,000 a month.", deadline = "2027-01-08")
        val gold = finding("f2", "India’s central bank bought more gold", "It bought 12 tonnes in December, twice what traders expected.")
        val three = listOf("llama.cpp 4.0", "Gold held near a two-week high", "Bank of Japan meets on 22 January").mapIndexed { i, t -> finding("f${i + 3}", t) }
        put(fellowship, gold, *three.toTypedArray())
        runBlocking { graph.store.quiet { put(Tables.findingSource, source("f2", 0, "rbi.org.in")); put(Tables.findingSource, source("f2", 1, "livemint.com", 4, "Major newspaper")) } }
        digest("Nothing urgent. One deadline on Friday.", top(fellowship, gold, *three.toTypedArray()), day("Next: Order paper · Photo book"),
            section("markets", "Markets", 9), section("slm", "Small language models", 6), section("picked", "Picked by you", 2), end())
    }

    private fun busy() {
        val tops = (1..5).map { finding("t$it", "Big story $it") }
        put(*tops.toTypedArray())
        digest("One thing is urgent. Three deadlines this week. Two links are waiting for a yes.", top(*tops.toTypedArray()), day("Reminder 17:00: Call the printer"),
            section("markets", "Markets", 70), section("slm", "Small language models", 41), section("picked", "Picked by you", 15),
            section("opportunities", "Opportunities", 6), section("other", "Everything else", 3), end(), day = "2027-01-06")
    }

    private fun quiet() = digest("Nothing urgent.", day("Next: Order paper · Photo book"), end("A quiet day. Nothing new worth your time."), day = "2027-01-10")

    private fun firstEver() {
        val f = listOf("What moves gold: where things stand", "Japanese policy: where things stand", "Small language models: where things stand")
            .mapIndexed { i, t -> finding("a$i", t, topic = null) }
        put(*f.toTypedArray())
        digest("Nothing urgent.", top(*f.toTypedArray()), end(), day = "2027-01-04")
    }

    private fun await(day: String = DAY, what: (DigestState) -> Boolean): DigestState = runBlocking { withTimeout(30_000) { model(day).state.first { !it.loading && what(it) } } }

    @Composable private fun Screen(day: String = DAY) {
        val state by model(day).state.collectAsState()
        DigestScreen(state, model(day)::on) { went += it }
    }

    private fun picture(name: String, day: String = DAY, textSize: Float = 1f, dark: Boolean = false, ready: (DigestState) -> Boolean = { true }) {
        model(day)
        await(day, ready)
        compose.shot(name, dark = dark, textSize = textSize) { Screen(day) }
        compose.checkRules()
    }

    private fun draw(day: String = DAY) {
        model(day)
        await(day) { true }
        compose.setContent { dev.oneapp.app.ui.theme.OneTheme { Screen(day) } }
    }

    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    private fun log() = runBlocking { graph.db.logQueries().page("", null, 20).first() }

    // D3.1 · the four made-up digests
    @Test fun ordinaryDay() { ordinary(); picture("digest-ordinary"); compose.onNodeWithText("Tuesday, 5 January").assertIsDisplayed() }
    @Test fun ordinaryDayDark() { ordinary(); picture("digest-ordinary-dark", dark = true) }
    @Test fun ordinaryDayLargeText() { ordinary(); picture("digest-ordinary-200", textSize = 2f) }
    @Test fun busyDay() { busy(); picture("digest-busy", "2027-01-06") }
    @Test fun quietDay() { quiet(); picture("digest-quiet", "2027-01-10"); compose.onNodeWithText("A quiet day. Nothing new worth your time.").assertIsDisplayed() }
    @Test fun firstDay() { firstEver(); picture("digest-first", "2027-01-04") }
    @Test fun noDigest() { picture("digest-none") }

    @Test fun theOrdinaryDayHasItsSectionsAndCountsInOrder() {
        ordinary()
        val state = await { true }
        assertEquals(listOf("Most important", "Your day", "Markets", "Small language models", "Picked by you"), state.sections.map { it.name })
        assertEquals(listOf(null, null, 9, 6, 2), state.sections.map { it.count })
        assertEquals(listOf(true, true, false, false, false), state.sections.map { it.open })
        assertEquals("That's everything for today.", state.end)
        assertEquals("Nothing urgent. One deadline on Friday.", state.standing)
    }

    @Test fun theBusyDayCountsEverything() {
        busy()
        model("2027-01-06")
        assertEquals(listOf(70, 41, 15, 6, 3), await("2027-01-06") { true }.sections.mapNotNull { it.count })
    }

    // F3.1 1 · a chip jumps to its section and unfolds it at the top
    @Test fun thePickedByYouChipUnfoldsItAtTheTop() {
        ordinary()
        draw()
        compose.onAllNodesWithText("Picked by you").assertCountEquals(0)
        scrollTo("That's everything for today.")
        compose.onAllNodesWithText("Picked by you").onFirst().performScrollTo().performClick()
        await { s -> s.sections.first { it.key == "picked" }.open }
        compose.waitForIdle()
        compose.onNodeWithText("Picked by you story 1 happened.", substring = true).assertExists()
        val header = compose.onAllNodesWithText("Picked by you")
        val y = header.fetchSemanticsNodes().map { it.positionInRoot.y }.sorted()
        assertEquals(2, y.size, "the chip and the section's own line")
        assertTrue(y[1] < 400f, "the section is at the top: $y")
    }

    @Test fun aSectionShowsItsCardsAndSeeAll() {
        ordinary()
        draw()
        scrollTo("Markets")
        compose.onAllNodesWithText("Markets").onLast().performClick()
        await { s -> s.sections.first { it.key == "markets" }.open }
        scrollTo("See all")
        compose.onNodeWithText("See all").performClick()
        assertEquals(listOf<Route>(Route.Findings("markets")), went)
    }

    @Test fun openingACardOpensTheFindingAndShowsTheWholeText() {
        ordinary()
        model()
        model().on(DigestEvent.Card("f2", FindingEvent.Tap))
        await { s -> s.sections.first().rows.filterIsInstance<DigestRow.Finding>().first { it.id == "f2" }.open }
        runBlocking { withTimeout(30_000) { while (graph.store.get(Tables.finding, "f2")!!.state != FindingState.READ) kotlinx.coroutines.delay(10) } }
    }

    @Test fun aCardSaysSiteAgeAndWhyAndItsSources() {
        ordinary()
        val gold = await { true }.sections.first().rows.filterIsInstance<DigestRow.Finding>().first { it.id == "f2" }.view.card
        assertEquals("rbi.org.in · this morning · Fits What moves gold", gold.muted)
        assertEquals(listOf("rbi.org.in", "livemint.com"), gold.sources.map { it.site })
    }

    @Test fun showingTheDigestOpensItAndLeavingItRecordsWhatWasSkipped() {
        ordinary()
        model()
        model().on(DigestEvent.Shown)
        runBlocking { withTimeout(30_000) { while (graph.store.get(Tables.digest, DAY)!!.openedAt == null) kotlinx.coroutines.delay(10) } }
        listOf("f1", "f2", "f3").forEach { model().on(DigestEvent.Card(it, FindingEvent.Tap)) }
        runBlocking { withTimeout(30_000) { while (listOf("f1", "f2", "f3").any { graph.store.get(Tables.finding, it)!!.openedAt == null }) kotlinx.coroutines.delay(10) } }
        model().on(DigestEvent.Saw(setOf("f4")))
        clock.forward(minutes = 1)
        model().on(DigestEvent.Left)
        val signals = runBlocking {
            withTimeout(30_000) {
                var found = emptyList<String>()
                while (found.isEmpty()) {
                    found = graph.db.signal().many(androidx.room.RoomRawQuery("SELECT * FROM signal WHERE kind = 'LEFT_CLOSED'")).map { it.itemId }
                    kotlinx.coroutines.delay(10)
                }
                found
            }
        }
        assertEquals(listOf("f4"), signals)
    }

    // S3.2, R1.2 · before a dig that costs, the price and what is already there
    @Test fun digDeeperAsksThePriceAndShowsWhatIsAlreadyThere() {
        ordinary()
        put(finding("old", "India’s central bank and its gold", "The bank bought gold."))
        model()
        model().on(DigestEvent.Card("f2", FindingEvent.Tap))
        runBlocking { graph.runner.run(Action.ChangeSetting(Settings.askAboveInr.key, "1")) }
        model().on(DigestEvent.Card("f2", FindingEvent.DigDeeper))
        fun gold(s: DigestState) = s.sections.first().rows.filterIsInstance<DigestRow.Finding>().first { it.id == "f2" }.view.card
        val asked = gold(await { s -> gold(s).digAsk != null })
        assertTrue(asked.digAsk!!.startsWith("Digging deeper will cost about ₹"), asked.digAsk)
        assertTrue("India’s central bank and its gold" in asked.found, "${asked.found}")
        model().on(DigestEvent.Card("f2", FindingEvent.DigNotNow))
        assertTrue(gold(await { s -> gold(s).digAsk == null }).found.isEmpty())
    }

    @Test fun linkItLinksTheSuggestedProjectAndNotThisOneDeclinesIt() {
        ordinary()
        runBlocking {
            graph.store.write(By.ME, Action.AddNote("x")) {
                did = "Added Photo book"
                put(Tables.project, Project(id = "p1", title = "Photo book", stateSince = 0, createdAt = 0, updatedAt = 0, lastWorkAt = 0))
                listOf("f2", "f3").forEach { link(Kind.FINDING to it, Kind.PROJECT to "p1", LinkRole.HELPS, By.APP, LinkState.SUGGESTED, "mentions gold paper.") }
            }
        }
        fun card(s: DigestState, id: String) = s.sections.first().rows.filterIsInstance<DigestRow.Finding>().first { it.id == id }.view.card
        assertEquals("Might help Photo book", card(await { true }, "f2").waiting?.text)
        model().on(DigestEvent.Card("f2", FindingEvent.LinkIt))
        await { card(it, "f2").waiting == null }
        model().on(DigestEvent.Card("f3", FindingEvent.NotThisOne))
        await { card(it, "f3").waiting == null }
        assertEquals(listOf("Didn't link a finding to Photo book", "Linked a finding to Photo book"), log().map { it.did }.take(2))
    }

    @Test fun whatIDismissedLeavesTodaysDigestButStaysInAnOlderOne() {
        ordinary()
        digest("Nothing urgent.", top(finding("f2", "x")), end(), day = "2027-01-04")
        model()
        model().on(DigestEvent.Card("f2", FindingEvent.DontShowAgain))
        await { s -> s.sections.first().rows.none { it.id == "f2" } }
        assertTrue(await("2027-01-04") { true }.sections.first().rows.any { it.id == "f2" })
    }

    // D3.3 1 · listed ones swap places, new ones stay where the app put them
    @Test fun myOrderSwapsOnlyTheSectionsIListed() {
        val parts = listOf("top", "A", "B", "C", "D", "end").map { DigestPart(it, it, emptyList()) }
        assertEquals(listOf("top", "C", "B", "A", "D", "end"), inMyOrder(parts, listOf("C", "A")).map { it.key })
        assertEquals(listOf("top", "A", "B", "C", "D", "end"), inMyOrder(parts, listOf("gone")).map { it.key })
    }

    // D3.3 2 · `digest.sectionsOpen` B opens only B
    @Test fun onlyTheSectionsISetStartOpen() {
        ordinary()
        runBlocking { graph.runner.run(Action.ChangeSetting(Settings.sectionsOpen.key, """["slm"]""")) }
        assertEquals(listOf("slm"), await { s -> s.sections.any { it.key == "slm" && it.open } }.sections.filter { it.count != null && it.open }.map { it.key })
    }

    @Test fun movingASectionSavesTheOrderAndTheScreenFollowsAndUndoTakesItBack() {
        ordinary()
        model()
        await { it.change.rows.size == 3 }
        model().on(DigestEvent.Move("picked", up = true))
        await { s -> s.sections.mapNotNull { it.count } == listOf(9, 2, 6) }
        assertEquals("Changed: ${Settings.sectionOrder.label}", log().first().did)
        await { it.undo?.logId != null }
        model().on(DigestEvent.Undo)
        await { s -> s.sections.mapNotNull { it.count } == listOf(9, 6, 2) }
    }

    @Test fun theSheetKeepsReadyAtAndHowManyOnTop() {
        ordinary()
        model()
        model().on(DigestEvent.Top(7))
        model().on(DigestEvent.ReadyAt("07:15"))
        val change = await { it.change.top == 7 && it.change.readyAt == "07:15" }.change
        assertEquals(listOf("Markets", "Small language models", "Picked by you"), change.rows.map { it.name })
        assertFalse(change.rows.any { it.startsOpen })
    }

    @Test fun moreOpensTheThreeChoices() {
        ordinary()
        draw()
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Older digests").performClick()
        assertEquals(listOf<Route>(Route.Digests), went)
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Change this digest").performClick()
        compose.onNodeWithText("Ready at").assertExists()
        compose.onNodeWithText("Let the app decide the order").assertExists()
    }

    @Test fun theChangeSheetPicture() {
        ordinary()
        model()
        await { true }
        compose.shot("digest-change") { ChangeSheet(model().state.value.change, {}) {} }
    }

    private companion object { const val DAY = "2027-01-05" }

    @Test fun aCardOfASensitiveTopicOrProjectIsMarkedSensitive() {
        runBlocking {
            graph.store.write(By.ME, Action.AddNote("x")) {
                did = "x"
                put(Tables.topic, Topic("health", TopicKind.INTEREST, "Health", "Health", state = TopicState.ACTIVE, stateSince = 0, sensitive = true, createdAt = 0, updatedAt = 0))
                put(Tables.project, Project(id = "p1", title = "Clinic", sensitive = true, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
                link(Kind.FINDING to "linked", Kind.PROJECT to "p1", LinkRole.HELPS, By.APP, LinkState.SUGGESTED)
            }
        }
        val byTopic = finding("t", "By topic", topic = "health")
        val byProject = finding("linked", "By project")
        val plain = finding("plain", "Plain")
        put(byTopic, byProject, plain)
        val marked = runBlocking { listOf(byTopic, byProject, plain).map { findingCard(graph, it, true).card.sensitive } }
        assertEquals(listOf(true, true, false), marked)
    }

    @Test fun aTaskOfMyDayPulledRightIsDone() {
        photoBook()
        digest("Nothing urgent.", day("Next: Order paper · Photo book"), end())
        draw()
        compose.onNodeWithText("Next: Order paper · Photo book").performTouchInput { swipeRight() }
        compose.waitUntil(30_000) { runBlocking { graph.store.get(Tables.task, "task0")?.state == TaskState.DONE } }
    }
}
