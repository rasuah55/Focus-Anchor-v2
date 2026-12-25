package dev.oneapp.app.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.phone.KeyVault
import dev.oneapp.app.phone.SecretBox
import dev.oneapp.app.shot
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.log.DeletedLine
import dev.oneapp.app.ui.log.DiaryDayBlock
import dev.oneapp.app.ui.log.DiaryLine
import dev.oneapp.app.ui.log.LogEvent
import dev.oneapp.app.ui.log.LogModel
import dev.oneapp.app.ui.log.LogState
import dev.oneapp.app.ui.log.WaitingGroupView
import dev.oneapp.app.ui.log.WaitingItem
import dev.oneapp.app.ui.log.WaitingSection
import dev.oneapp.app.ui.log.WaitingState
import dev.oneapp.app.ui.money.KeysModel
import dev.oneapp.app.ui.money.KeysScreen
import dev.oneapp.app.ui.money.KeysState
import dev.oneapp.app.ui.money.MoneyState
import dev.oneapp.app.ui.money.ServiceRow
import dev.oneapp.app.ui.parts.Answers
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.parts.shown
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.By
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.status.HealthLine
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.action.ask
import dev.oneapp.data.work.Folder
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** B3.3 and S2.1 put together, with the log, what waits and what was deleted (U1.1, U1.2, S1.5). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class StatusFullTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock()
    private lateinit var graph: AppGraph
    private val box = Flip()

    /** Keys kept as they are, until it breaks as a phone's keystore can. */
    private class Flip : SecretBox {
        var broken = false
        override fun seal(plain: ByteArray) = plain
        override fun open(sealed: ByteArray) = if (broken) error("won't open") else sealed
    }

    private class DirFolder(private val dir: File) : Folder {
        override fun file(path: String, write: (OutputStream) -> Unit) = File(dir, path).apply { parentFile!!.mkdirs() }.outputStream().use(write)
        override fun rename(from: String, to: String) { check(File(dir, from).renameTo(File(dir, to).apply { parentFile!!.mkdirs() })) }
        override fun delete(path: String) { File(dir, path).deleteRecursively() }
        override fun paths(): List<String> = dir.walk().filter { it.isFile }.map { it.relativeTo(dir).invariantSeparatorsPath }.toList()
        override fun open(path: String): InputStream? = File(dir, path).takeIf { it.isFile }?.inputStream()
    }

    @Before fun open() {
        mainInPlace()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        graph = object : AppGraph(context, clock, db, FakeNet().client()) {
            override val keys = KeyVault(folder.newFolder("keys"), box)
            override val backupFolder: suspend () -> Folder? = {
                if (settings.get(Settings.backupFolder).isBlank()) null else DirFolder(folder.root.resolve("copy"))
            }
        }
    }

    @After fun close() { endModels(); graph.db.close() }

    private fun <T> run(block: suspend () -> T): T = runBlocking { withTimeout(30_000) { block() } }
    private fun <T> StateFlow<T>.await(test: (T) -> Boolean): T =
        runBlocking { withTimeoutOrNull(30_000) { first(test) } } ?: error("never came: $value")

    // --- the page

    private val log = LogState(
        loading = false,
        days = listOf(DiaryDayBlock("Today", listOf(DiaryLine("Filed 3 notes", null, "by the app", canUndo = true, never = false, done = false, ids = listOf("a", "b", "c"), group = true)))),
        deleted = listOf(DeletedLine("d", Kind.NOTE, "n", "Deleted a note", "Deleted yesterday")),
        waiting = WaitingState(listOf(WaitingGroupView(AskKind.TASTE, "Show less about gold?", listOf(WaitingItem("t", "Show less about gold?", "You opened 1 of 10.")), "Show less", "Leave it", false))),
        more = true,
    )

    private val state = StatusState(
        loading = false,
        open = listOf(HealthLine("money", true, "₹148 of ₹2,000 this month.", "AI and money")),
        folded = listOf(HealthLine("backup", true, "Backed up this morning.", "Backup and desktop")),
        allRunning = true,
        going = listOf("Opened on 24 of the last 30 days"),
        groups = listOf("Keys for AI and search", "Digest and notifications", "What it may do alone", "AI and money", "Backup and desktop", "Phone").map { name ->
            SettingGroup(name, if (name == "Backup and desktop") listOf(SettingItem(Settings.backupFolder, ""), SettingItem(Settings.wifiOnly, true)) else emptyList())
        },
    )

    private val blocks = Blocks(
        log = log, backup = BackupState("content://tree/primary%3ABackups"),
        desktop = DesktopState(listOf(SettingItem(Settings.desktopOn, false), SettingItem(Settings.desktopRepo, ""))),
    )

    @Composable private fun Page(open: String? = null) = Box(Modifier.background(Look.colors.bg)) { StatusScreen(state, {}, {}, open, blocks) }

    private fun top(text: String): Float = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Config(qualifiers = "w360dp-h2400dp-xxhdpi")
    @Test fun theBlocksStandInTheOrderOfTheMap() {
        compose.shot("status-full-all") { Page("backup") }
        val order = listOf(
            "₹148 of ₹2,000 this month.", "Keys for AI and search", "Digest and notifications", "What it may do alone", "AI and money",
            "Backup and desktop", "Backup folder", "Backups", "Back up now", "Download everything", "Bring things in", "Bring back a copy", "Keep a copy on my desktop",
            "Phone", "Fine tuning", "My profile", "What it thinks I like", "Everything is running.", "How it's going", "Make a report", "Waiting for a yes", "Search the log", "Filed 3 notes",
            "Show older", "Recently deleted",
        )
        val tops = order.map { top(it) }
        assertEquals(tops.sorted(), tops, order.zip(tops).toString())
        assertEquals(1, compose.onAllNodesWithText("Backup folder").fetchSemanticsNodes().size, "no second text field for the folder")
    }

    @Test fun picture() {
        compose.shot("status-full") { Page() }
        compose.checkRules()
    }

    @Test fun pictureBackup() = compose.shot("status-full-backup") { Page("backup") }

    @Test fun pictureDark() = compose.shot("status-full-dark", dark = true) { Page("backup") }

    @Test fun pictureLarge() = compose.shot("status-full-200", textSize = 2f) { Page("backup") }

    @Test fun comingBackThePageStandsWhereItStoodAlsoWhileItIsStillReading() {
        val restoration = StateRestorationTester(compose)
        var read by mutableStateOf(state)
        restoration.setContent { OneTheme { StatusScreen(read, {}, {}, blocks = blocks) } }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Recently deleted"))
        read = StatusState()   // as after Android closed the app: nothing has been read yet
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        read = state
        compose.onNodeWithText("Recently deleted").assertIsDisplayed()
    }

    @Test fun theLinesLeadToTheOtherPages() {
        val gone = mutableListOf<Route>()
        compose.setContent { OneTheme { StatusScreen(state, {}, { gone += it }, "backup", blocks) } }
        compose.onNodeWithText("Bring things in").performScrollTo().performClick()
        compose.onNodeWithText("Bring back a copy").performScrollTo().performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("What it thinks I like"))
        compose.onNodeWithText("My profile").performClick()
        compose.onNodeWithText("What it thinks I like").performClick()
        assertEquals(listOf(Route.Import, Route.Restore, Route.Profile, Route.Likes), gone)
    }

    @Test fun backUpNowRunsBackUp() {
        val events = mutableListOf<BackupEvent>()
        compose.setContent { OneTheme { BackupRows(BackupState(), { events += it }, {}) } }
        compose.onNodeWithText("No folder yet").assertExists()
        compose.onNodeWithText("Back up now").performClick()
        assertEquals(listOf<BackupEvent>(BackupEvent.BackUp), events)

        val model = BackupModel(graph)
        model.on(BackupEvent.BackUp)
        model.state.await { it.line == "Pick a backup folder first." }
        model.on(BackupEvent.Folder("content://tree/primary%3ABackups"))
        model.state.await { it.folder.isNotEmpty() && it.line == null }
        model.on(BackupEvent.BackUp)
        model.state.await { it.line == "Backed up" }
        assertTrue(folder.root.resolve("copy").list()!!.any { it.startsWith("backup-") })
    }

    @Test fun thePageTheAppShowsHasEveryBlock() {
        val model = StatusModel(graph)
        model.state.await { !it.loading }
        compose.setContent { OneTheme { val s by model.state.collectAsState(); StatusScreen(s, model::on, {}, blocks = statusBlocks(graph)) } }
        compose.waitUntil(30_000) { compose.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty() && compose.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty() }
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("Backup and desktop"))
        compose.onNodeWithText("Backup and desktop").performClick()
        list.performScrollToNode(hasText("Back up now"))
        list.performScrollToNode(hasText("Recently deleted"))
        list.performScrollToNode(hasText("AI and money"))
        compose.onNodeWithText("AI and money").performClick()
        compose.waitUntil(30_000) { compose.onAllNodesWithText("Nothing spent this month.").fetchSemanticsNodes().isNotEmpty() }
        list.performScrollToNode(hasText("Keys for AI and search"))
        compose.onNodeWithText("Keys for AI and search").performClick()
        list.performScrollToNode(hasText("What leaves this phone"))
    }

    @Test fun howItsGoingIsRightWhenThePageIsOpenedAgain() {
        val model = StatusModel(graph)
        val before = model.state.await { !it.loading }.going
        assertTrue("Waiting for your yes now: 0" in before, before.toString())
        run { graph.store.quiet { ask(AskKind.TASTE, "Show more about gold?", "You opened 8 of 10.", Action.CheckNow()) } }
        model.state.await { "Waiting for your yes now: 1" in it.going }
    }

    // --- the diary and the bin

    @Test fun threeFilingsByTheAppAreOneLineAndUndoAllTakesThemBack() {
        val project = run { graph.runner.run(Action.AddProject("Photo book")).ids.first() }
        val notes = run { listOf("Matte paper", "Two printers", "Cloth cover").map { graph.runner.run(Action.AddNote(it)).ids.first() } }
        run { notes.forEach { graph.runner.run(Action.FileNote(it, projectIds = listOf(project)), By.APP) } }
        val model = LogModel(graph)
        val line = model.state.await { !it.loading && it.days.isNotEmpty() }.days.first().lines.first()
        assertEquals("Filed 3 notes", line.text)
        assertEquals(3, run { graph.db.projectQueries().notes(project) }.size)
        model.on(LogEvent.UndoLine(line.ids))
        model.state.await { s -> s.days.first().lines.filter { it.text.startsWith("Filed") }.let { f -> f.all { it.done } && f.sumOf { it.ids.size } == 3 } }
        assertEquals(0, run { graph.db.projectQueries().notes(project) }.size)
    }

    @Test fun searchingFindsAnEntryFourteenMonthsOld() {
        run { graph.runner.run(Action.AddProject("Photo book")) }
        clock.forward(days = 425)
        run { graph.runner.run(Action.AddNote("Compared two printers")) }
        val model = LogModel(graph)
        model.on(LogEvent.Search("Photo book"))
        val found = model.state.await { !it.loading && it.search == "Photo book" && it.days.isNotEmpty() && it.days.size == 1 }
        assertTrue(found.days.single().lines.single().text.contains("Photo book"), found.toString())
    }

    @Test fun whatWasDeletedThirtyOneDaysAgoIsNotListed() {
        val old = run { graph.runner.run(Action.AddNote("Old one")).ids.first() }
        run { graph.runner.run(Action.Delete(Kind.NOTE, old)) }
        clock.forward(days = 2)
        val newer = run { graph.runner.run(Action.AddNote("Newer one")).ids.first() }
        run { graph.runner.run(Action.Delete(Kind.NOTE, newer)) }
        clock.forward(days = 29)
        val model = LogModel(graph)
        assertEquals(listOf(newer), model.state.await { !it.loading && it.deleted.isNotEmpty() }.deleted.map { it.id })
    }

    @Test fun theDiaryGoesOnFiftyAtATime() {
        run { repeat(LogModel.LIMIT + 1) { graph.runner.run(Action.AddNote("Note $it")) } }
        val model = LogModel(graph)
        fun LogState.shownEntries() = days.sumOf { d -> d.lines.sumOf { it.ids.size } }
        assertTrue(model.state.await { !it.loading && it.shownEntries() == 50 }.more)
        model.on(LogEvent.ShowOlder)
        model.state.await { it.shownEntries() == 51 && !it.more }
    }

    // --- the questions

    private fun topic(state: TopicState): String {
        val now = clock.now()
        run { graph.store.write(By.ME, Action.CheckNow()) { did = "Following Phones"; put(Tables.topic, Topic("phones", TopicKind.INTEREST, "Phones", "New phones", state = state, stateSince = now, createdAt = now, updatedAt = now)) } }
        return "phones"
    }

    private fun stored(id: String): Topic = run { graph.store.get(Tables.topic, id)!! }

    /** Asks, reads the buttons as the log shows them, taps one, and waits for the question to go. */
    private fun answer(title: String, action: Action, yes: Boolean, round: String): Answers {
        run { graph.store.quiet { ask(AskKind.KEEP_TOPIC, title, "Why", action, about = Kind.TOPIC to "phones", round = round) } }
        val model = LogModel(graph)
        val item = model.state.await { s -> s.waiting.shown.isNotEmpty() }.waiting.shown.single().items.single()
        model.on(LogEvent.Answer(listOf(item.id), yes))
        model.state.await { it.waiting.shown.isEmpty() }
        return item.answers!!
    }

    @Test fun aPauseDoesWhatItsWordsSay() {
        val id = topic(TopicState.ACTIVE)
        assertEquals(Answers("Pause it", "Keep it"), answer("Pause Phones?", Action.PauseTopic(id), yes = false, round = "1"))
        assertEquals(TopicState.ACTIVE, stored(id).state)
        answer("Pause Phones?", Action.PauseTopic(id), yes = true, round = "2")
        assertEquals(TopicState.PAUSED, stored(id).state)
    }

    @Test fun aChangedSentenceDoesWhatItsWordsSay() {
        val id = topic(TopicState.ACTIVE)
        val change = Action.CorrectTopic(id, "less about cases")
        val before = stored(id)
        assertEquals(Answers("Change it", "Keep it"), answer("Change what I look for?", change, yes = false, round = "1"))
        assertEquals(before, stored(id))
        answer("Change what I look for?", change, yes = true, round = "2")
        assertTrue(stored(id).plan != before.plan, stored(id).toString())
    }

    @Test fun aTopicThatIsOverDoesWhatItsWordsSay() {
        val id = topic(TopicState.ENDED)
        assertEquals(Answers("Keep following", "Let it end"), answer("Phones: it's over. Keep following it?", Action.ResumeTopic(id), yes = false, round = "1"))
        assertEquals(TopicState.ENDED, stored(id).state)
        answer("Phones: it's over. Keep following it?", Action.ResumeTopic(id), yes = true, round = "2")
        assertEquals(TopicState.ACTIVE, stored(id).state)
    }

    @Test fun aDeleteSaysDeleteAndShowLessSaysSo() {
        val note = run { graph.runner.run(Action.AddNote("Old one")).ids.first() }
        run {
            graph.store.quiet {
                ask(AskKind.AI_CHECK, "Delete this note?", "You asked", Action.Delete(Kind.NOTE, note))
                ask(AskKind.TASTE, "Show less about gold?", "You opened 1 of 10.", Action.CheckNow())
            }
        }
        val words = LogModel(graph).state.await { it.waiting.shown.size == 2 }.waiting.shown.map { it.yes }
        assertEquals(listOf("Delete", "Show less"), words)
    }

    @Test fun aSlippingTaskHasThreeButtonsAndPickADayGoesToTheTask() {
        val slip = WaitingGroupView(AskKind.SLIPPING_TASK, "“Call” has moved three times.",
            listOf(WaitingItem("s", "“Call” has moved three times.", null, Answers("Make it smaller", "Pick a day", "Let it go"), "task")), "Make it smaller", "Pick a day", false)
        val events = mutableListOf<LogEvent>()
        compose.setContent { OneTheme { WaitingSection(WaitingState(listOf(slip)), { events += it }) } }
        compose.onNodeWithText("Pick a day").performClick()
        assertEquals(listOf(LogEvent.Answer(listOf("s"), false), LogEvent.OpenTask("task")), events)
        events.clear()
        compose.onNodeWithText("Let it go").performClick()
        assertEquals(listOf<LogEvent>(LogEvent.Answer(listOf("s"), true)), events)
    }

    @Test fun aTapThatCanDoNothingSaysWhy() {
        val model = LogModel(graph)
        run { graph.store.quiet { ask(AskKind.ADD_TASK, "Call the printer?", "In a note", Action.SetTaskState("gone", TaskState.DONE)) } }
        val item = model.state.await { it.waiting.shown.isNotEmpty() }.waiting.shown.single().items.single()
        model.on(LogEvent.Answer(listOf(item.id), true))
        model.state.await { it.said == "That task is gone." }
    }

    // --- keys, money and shares

    @Test fun aKeyThatWontOpenAsksToBeTypedAgain() {
        graph.keys.set(KeyName.EXA, "made-up")
        box.broken = true
        val rows = KeysModel(graph).state.await { it.services.isNotEmpty() }.services
        assertEquals(listOf(KeyName.EXA), rows.filter { it.unreadable }.map { it.name })
        compose.setContent { OneTheme { KeysScreen(KeysState(listOf(ServiceRow(KeyName.EXA, "Exa", null, null, false, null, true, unreadable = true))), {}) } }
        compose.onNodeWithText("Type it again.").assertExists()
    }

    @Test fun freeSearchesAreUsedUpOnlyAtTheLast() = run {
        repeat(999) { graph.searchMeter.used("tavily", 0.0) }
        assertTrue(!graph.searchMeter.freeUsedUp("tavily"))
        graph.searchMeter.used("tavily", 0.0)
        assertTrue(graph.searchMeter.freeUsedUp("tavily"))
        graph.keys.set(KeyName.TAVILY, "made-up")
        assertEquals("Free searches are used up, so I didn't test it.", graph.keyTest.testKey(KeyName.TAVILY))
        assertTrue(!graph.searchMeter.freeUsedUp("brave"))
    }

    /** Brave's test is a paid search: it is booked, and at the limit it isn't sent. */
    @Test fun testingBraveIsCountedAndStopsAtTheLimit() = run {
        graph.keys.set(KeyName.BRAVE, "made-up")
        graph.keyTest.testKey(KeyName.BRAVE)
        assertTrue(graph.moneyBook.now().spent > 0.0)
        graph.runner.run(Action.ChangeSetting(Settings.monthLimitInr.key, "0"))
        assertEquals("This month's money is used up, so I didn't test it.", graph.keyTest.testKey(KeyName.BRAVE))
    }

    @Test fun aShareShowsAsAPercent() {
        assertEquals("40%", shown(Settings.topicShareMax, 0.4))
        assertEquals("40%", shown(Settings.digestReserve, 0.4))
    }

    @Test fun moneyAndKeysStandInTheirGroups() {
        val money = Blocks(money = MoneyState(loading = false, headline = "₹148 of ₹2,000 this month", nothing = true))
        compose.setContent { OneTheme { StatusScreen(state, {}, {}, "money", money) } }
        compose.onNodeWithText("₹148 of ₹2,000 this month").assertExists()
    }
}
