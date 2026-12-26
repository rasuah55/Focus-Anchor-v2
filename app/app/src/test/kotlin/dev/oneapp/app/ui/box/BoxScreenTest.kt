package dev.oneapp.app.ui.box

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.oneapp.app.App
import dev.oneapp.app.AppGraph
import dev.oneapp.app.FakeMail
import dev.oneapp.app.FakeModel
import dev.oneapp.app.PlayGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.assistant.HelpGroup
import dev.oneapp.core.assistant.LineKind
import dev.oneapp.core.model.*
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The box's model on the real handlers. Tuesday, 5 January 2027. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoxModelTest {
    private val graph = testGraph(TestClock("2027-01-05T10:00"))

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private suspend fun BoxModel.shows(that: (BoxState) -> Boolean): BoxState = withTimeout(30_000) { state.first(that) }
    private suspend fun <T : KeptRow> all(table: Table<T>): List<T> {
        var found = emptyList<T>()
        graph.store.quiet { found = many(table, "SELECT * FROM ${table.name} WHERE deletedAt IS NULL") }
        return found
    }
    private suspend fun project(title: String) = graph.runner.run(Action.AddProject(title)).ids.first()
    private fun BoxModel.type(text: String) = on(BoxEvent.Type(text))
    private suspend fun BoxModel.go(text: String, kind: LineKind) {
        type(text)
        shows { it.kind == kind && !it.busy }
        on(BoxEvent.Go)
    }

    /** What I pick under + is what it becomes, whatever the words say. */
    @Test fun whatIPickUnderPlusIsWhatItBecomes() = runBlocking {
        val model = BoxModel(graph, null)
        suspend fun add(what: Adding, text: String) {
            model.on(BoxEvent.Add(what))
            model.type(text)
            model.shows { it.kind != null && !it.busy }
            model.on(BoxEvent.Go)
            model.shows { !it.busy && it.line.isEmpty() && it.adding == null }
        }
        add(Adding.NOTE, "Ask Meera about blue paint")
        assertEquals(listOf("Ask Meera about blue paint"), all(Tables.note).map { it.text })
        assertEquals(LineKind.TASK, graph.assistant.preview("Ask Meera about blue paint", null).kind)
        add(Adding.PROJECT, "Kitchen shelf")
        assertEquals(listOf("Kitchen shelf"), all(Tables.project).map { it.title })
        add(Adding.HABIT, "Go for a walk three times a week")
        assertEquals(listOf("Go for a walk" to 3), all(Tables.habit).map { it.title to it.times })
        add(Adding.REMINDER, "call the bank tomorrow at 10am")
        add(Adding.TASK, "Water the mint tomorrow at 9:30")
        assertEquals(listOf("Water the mint"), all(Tables.task).map { it.text })
        assertEquals(setOf("call the bank", "Water the mint"), all(Tables.timer).map { it.label }.toSet())
    }

    @Test fun aReminderWithoutADayAsksAndKeepsMyWords() = runBlocking {
        val model = BoxModel(graph, null)
        model.on(BoxEvent.Add(Adding.REMINDER))
        model.type("call the bank")
        model.on(BoxEvent.Go)
        val s = model.shows { it.card is BoxCard.Cant && !it.busy }
        assertEquals("When should I remind you?", (s.card as BoxCard.Cant).message)
        assertEquals("call the bank" to Adding.REMINDER, s.line to s.adding)
    }

    @Test fun quietHoursGivesARowThatOpensItsSettings() = runBlocking {
        val model = BoxModel(graph, null)
        model.type("quiet hours")
        val shown = model.shows { it.found.isNotEmpty() && it.kind == LineKind.SEARCH }
        assertEquals(Route.LogStatus("Digest and notifications"), shown.found.first().rows.single().open)
        model.type("open money limit")
        model.shows { it.kind == LineKind.COMMAND }
        model.on(BoxEvent.Go)
        assertEquals(Route.LogStatus("AI and money"), model.shows { it.go != null }.go)
    }

    @Test fun deleteByTypingDeletesNothingBeforeTheSheetsYes() = runBlocking {
        val id = project("Photo book")
        val model = BoxModel(graph, null)
        model.go("delete photo book", LineKind.COMMAND)
        assertEquals("Photo book", model.shows { it.delete != null }.delete?.title)
        model.on(BoxEvent.CancelDelete)
        assertEquals(listOf(id), all(Tables.project).map { it.id })
        model.go("delete photo book", LineKind.COMMAND)
        model.shows { it.delete != null }
        model.on(BoxEvent.ConfirmDelete)
        val done = model.shows { it.card is BoxCard.Done && !it.busy }.card as BoxCard.Done
        assertEquals(0, all(Tables.project).size)
        model.on(BoxEvent.UndoResult(done.results.single().logId!!))
        model.shows { (it.card as? BoxCard.Done)?.results?.single()?.logId == null }
        assertEquals(1, all(Tables.project).size)
    }

    @Test fun whyFollowsOnUntilANewQuestion() = runBlocking {
        graph.runner.run(Action.AddNote("Paper for the book should be 170 g matte."))
        val model = BoxModel(graph, null)
        model.go("how heavy is the paper?", LineKind.QUESTION)
        model.shows { it.card is BoxCard.Answer && !it.busy }
        model.go("more", LineKind.QUESTION)
        val more = model.shows { (it.card as? BoxCard.Answer)?.question == "more" && !it.busy }.card as BoxCard.Answer
        assertTrue("170 g" in more.answer, more.answer)
        model.on(BoxEvent.NewQuestion)
        model.go("why?", LineKind.QUESTION)
        val fresh = model.shows { (it.card as? BoxCard.Answer)?.question == "why?" && !it.busy }.card as BoxCard.Answer
        assertTrue("170 g" !in fresh.answer, fresh.answer)
    }

    @Test fun tooMuchOffersLessEachWithUndo() = runBlocking {
        val model = BoxModel(graph, null)
        model.go("this is too much", LineKind.QUESTION)
        model.shows { it.card is BoxCard.Less && !it.busy }
        model.on(BoxEvent.Relieve(Relief.DIGEST))
        val card = model.shows { (it.card as? BoxCard.Less)?.choices?.first()?.done != null && !it.busy }.card as BoxCard.Less
        assertEquals(3, graph.settings.get(Settings.digestTop))
        model.on(BoxEvent.UndoResult(card.choices.first().done!!.logId!!))
        model.shows { (it.card as? BoxCard.Less)?.choices?.first()?.done?.logId == null }
        assertEquals(5, graph.settings.get(Settings.digestTop))
        model.on(BoxEvent.Relieve(Relief.TODAY))
        model.shows { (it.card as? BoxCard.Less)?.choices?.get(1)?.done != null && !it.busy }
        assertEquals(listOf("next"), graph.settings.get(Settings.todayBlocks))
    }

    @Test fun aNoteTypedOnAProjectIsSavedUnderItAndCanBeUndone() = runBlocking {
        val id = project("Photo book")
        val model = BoxModel(graph, Kind.PROJECT to id)
        assertEquals("Add to Photo book, or ask anything", model.shows { it.hint != PLAIN_HINT }.hint)
        model.type("Asha liked the blue cover")
        assertEquals("Photo book", model.shows { it.kind == LineKind.NOTE && it.place != null }.place)
        model.on(BoxEvent.Sensitive)
        model.on(BoxEvent.Go)
        val saved = model.shows { it.undo != null && !it.busy }
        assertEquals("", saved.line)
        assertEquals(listOf(true), all(Tables.note).map { it.sensitive })
        assertEquals(1, all(Tables.link).count { it.toId == id })
        model.on(BoxEvent.Undo)
        model.shows { it.undo?.logId == null && !it.busy }
        assertTrue(all(Tables.note).isEmpty())
    }

    // RO-N3, 4
    @Test fun whatIsFoundSaysHowManyAndShowsFiftyMore() = runBlocking {
        graph.store.write(By.ME, Action.AddNote("seed")) {
            did = "Seeded"
            for (i in 1..212) put(Tables.note, Note(id = "n$i", text = "Paper sample $i", createdAt = now - i, updatedAt = now))
        }
        val model = BoxModel(graph, null)
        fun BoxState.rows() = found.sumOf { it.rows.size }
        model.type("paper")
        assertEquals(212, model.shows { it.rows() == 50 }.total)
        model.on(BoxEvent.MoreFound)
        assertEquals(212, model.shows { it.rows() == 100 }.total)
        model.type("paper sample")
        model.shows { it.rows() == 50 }
        Unit
    }

    @Test fun aTaskShowsItsDayAndAKindIChangedIsRemembered() = runBlocking {
        val model = BoxModel(graph, null)
        model.type("Order paper tomorrow")
        assertEquals("Tomorrow", model.shows { it.day != null }.day)
        model.go("call Asha", LineKind.TASK)
        model.shows { it.undo != null && !it.busy }
        model.type("call Asha")
        model.shows { it.kind == LineKind.TASK }
        model.on(BoxEvent.Kind(LineKind.NOTE))
        model.shows { it.kind == LineKind.NOTE }
        model.on(BoxEvent.Go)
        model.shows { it.line.isEmpty() && !it.busy }
        model.type("call Asha again")
        model.shows { it.kind == LineKind.NOTE }
        assertEquals(listOf("call Asha"), all(Tables.note).map { it.text })
        assertEquals(1, all(Tables.task).size)
    }

    @Test fun whatITypeIsFoundAndSavingItAsANoteTeachesNothing() = runBlocking {
        project("Printer shop")
        val model = BoxModel(graph, null)
        model.type("find printer")
        val found = model.shows { it.found.isNotEmpty() }.found.single()
        assertEquals("Projects", found.name)
        assertEquals("Printer shop", found.rows.single().title)
        model.type("find zebras")
        model.shows { it.nothing }
        model.on(BoxEvent.SaveAsNote)
        model.shows { it.undo != null && !it.busy }
        assertEquals(listOf("find zebras"), all(Tables.note).map { it.text })
        model.type("find zebras")
        model.shows { it.kind == LineKind.SEARCH }
        Unit
    }

    @Test fun searchInDigestsFindsAFindingByWhatItSays() = runBlocking {
        graph.store.quiet {
            put(Tables.finding, Finding(id = "f1", kind = FindingKind.entries.first(), topicId = "t1", title = "A closed fellowship", what = "A stipend for bookbinders",
                url = "https://example.org/a", foundAt = graph.clock.now()))
        }
        val model = BoxModel(graph, null)
        model.type("bookbinders")
        val row = model.shows { it.found.isNotEmpty() }.found.single().rows.single()
        assertEquals(Route.OneThing(Kind.FINDING, "f1"), row.open)
    }

    @Test fun aCommandShowsWhatItDidWithUndo() = runBlocking {
        val model = BoxModel(graph, null)
        model.go("new goal: finish the photo book", LineKind.COMMAND)
        val done = model.shows { it.card is BoxCard.Done }.card as BoxCard.Done
        assertEquals("new goal: finish the photo book", done.results.single().said)
        assertEquals(1, all(Tables.goal).size)
        model.on(BoxEvent.UndoResult(done.results.single().logId!!))
        model.shows { (it.card as? BoxCard.Done)?.results?.single()?.logId == null }
        assertTrue(all(Tables.goal).isEmpty())
    }

    @Test fun followShowsThePlan() = runBlocking {
        val model = BoxModel(graph, null)
        model.go("follow small language models", LineKind.FOLLOW)
        assertNotNull(model.shows { it.plan != null }.plan)
        Unit
    }

    @Test fun anAnswerIsKeptSavedOnceAndDeleted() = runBlocking {
        graph.runner.run(Action.AddNote("Printly has matte paper"))
        val model = BoxModel(graph, null)
        model.go("what about matte paper?", LineKind.QUESTION)
        val card = model.shows { it.card is BoxCard.Answer }.card as BoxCard.Answer
        assertEquals("what about matte paper?", card.question)
        assertEquals("note · 5 January", card.from.single().line)
        assertEquals("what about matte paper?", model.shows { it.earlier?.size == 1 }.earlier!!.single().question)
        model.on(BoxEvent.SaveAnswer(card.turnId))
        model.shows { it.undo?.line == "Saved as a note" && !it.busy }
        model.on(BoxEvent.SaveAnswer(card.turnId))
        model.shows { it.undo?.line == "Already saved as a note" && !it.busy }
        assertEquals(2, all(Tables.note).size)
        model.on(BoxEvent.DeleteAnswer(card.turnId))
        val after = model.shows { it.card == null && it.earlier?.isEmpty() == true }
        assertEquals("Deleted an answer", after.undo?.line)
    }

    @Test fun tenPhotosAtMostSavedWithMyLineAsOneNote() = runBlocking {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val model = BoxModel(graph, null, open = { uri -> ByteArrayInputStream(png + uri.lastPathSegment!!.toByteArray()) })
        model.add((1..11).map { Uri.parse("content://pictures/$it") } )
        val got = model.shows { !it.busy && it.undo != null }
        assertEquals(10, got.photos.size, got.undo?.line)
        assertEquals(LineKind.NOTE, got.kind)
        assertEquals("I kept the first 10 photos.", got.undo?.line)
        model.type("Proofs")
        model.on(BoxEvent.Go)
        model.shows { it.photos.isEmpty() && !it.busy && it.line.isEmpty() }
        assertEquals(listOf("Proofs"), all(Tables.note).map { it.text })
        assertEquals(10, all(Tables.photo).size)
    }
}

/** A check from AI: nothing runs before my tap, and walking away leaves it among the questions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoxCheckTest {
    private val net = FakeNet()
    private val graph: AppGraph = PlayGraph(TestClock("2027-01-05T10:00"), net.client(), { true }, FakeMail())

    @Before fun open(): Unit = runBlocking {
        mainInPlace()
        graph.keys.set(KeyName.OPENROUTER, "made-up-key")
        net.on("openrouter.ai/api/v1/endpoints/zdr", FakeModel().providers(graph.settings.get(dev.oneapp.core.settings.Settings.aiModel)))
        for (i in 1..3) graph.runner.run(Action.AddNote("Balcony idea $i", id = "n$i"))
        val actions = (1..3).joinToString { JsonPrimitive("""{"type":"delete","kind":"NOTE","id":"n$it"}""").toString() }
        val said = JsonPrimitive("""{"actions":[$actions],"question":false,"find":[],"say":null}""")
        net.on("openrouter.ai/api/v1/chat/completions", """{"choices":[{"message":{"content":$said}}],"usage":{}}""")
    }

    @After fun close() { endModels(); graph.db.close() }

    private suspend fun BoxModel.shows(that: (BoxState) -> Boolean): BoxState = withTimeout(30_000) { state.first(that) }
    private suspend fun notes(): Int {
        var n = 0
        graph.store.quiet { n = many(Tables.note, "SELECT * FROM note WHERE deletedAt IS NULL").size }
        return n
    }

    private suspend fun asked(): Pair<BoxModel, BoxCard.Check> {
        val model = BoxModel(graph, null)
        model.on(BoxEvent.Type("please delete my balcony notes"))
        model.shows { it.kind == LineKind.COMMAND }
        model.on(BoxEvent.Go)
        return model to model.shows { it.card is BoxCard.Check && !it.busy }.card as BoxCard.Check
    }

    @Test fun nothingIsDeletedBeforeDelete() = runBlocking {
        val (model, check) = asked()
        assertEquals("Delete 3 notes?", check.question)
        assertEquals("Delete" to "Leave them", check.yes to check.no)
        assertEquals(3, notes())
        model.on(BoxEvent.Yes(true))
        model.shows { it.card is BoxCard.Done && !it.busy }
        assertEquals(0, notes())
    }

    @Test fun aSensitiveThingIsAskedAboutFirst() = runBlocking {
        graph.runner.run(Action.AddNote("Matte paper for the will", sensitive = true))
        val model = BoxModel(graph, null)
        model.on(BoxEvent.Type("what about matte paper?"))
        model.shows { it.kind == LineKind.QUESTION }
        model.on(BoxEvent.Go)
        val asked = model.shows { it.card is BoxCard.AskSensitive && !it.busy }
        assertEquals("", asked.line)
        model.on(BoxEvent.Allow(false))
        model.shows { it.card is BoxCard.Answer && !it.busy }
        Unit
    }

    @Test fun leavingACheckStoresItsQuestions() = runBlocking {
        val (model, _) = asked()
        model.on(BoxEvent.Leave)
        assertNull(model.state.value.card)
        val asks = withTimeout(30_000) {
            var found = emptyList<Ask>()
            while (found.size < 3) graph.store.quiet { found = many(Tables.ask, "SELECT * FROM ask WHERE deletedAt IS NULL") }
            found
        }
        assertEquals(List(3) { AskKind.AI_CHECK to "Delete 1 note?" }, asks.map { it.kind to it.title })
        assertEquals(3, notes())
    }
}

/** The box inside the app: Find opens it ready to type, and a half typed line outlives the app being closed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class BoxInTheAppTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var graph: AppGraph

    @Before fun open() {
        mainInPlace()
        graph = testGraph(TestClock("2027-01-05T10:00"))
        runBlocking { graph.status.ok("first:end") }
    }

    @After fun close() {
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        endModels()
        graph.db.close()
    }

    @Test fun findOpensTheBoxReadyToType() {
        compose.setContent { App(graph, Route.BoxScreen("")) }
        compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNodeWithText("Add, find or ask anything").assertIsDisplayed()
    }

    @Test fun aHalfTypedLineComesBack() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { OneTheme { BoxHome(graph, Nav({}, {}), Route.BoxScreen(""), null) } }
        compose.onNode(hasSetTextAction()).performTextInput("half a thought")
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        restoration.emulateSavedInstanceStateRestore()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("half a thought")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun thePlusBesideTheBoxShowsWhatCanBeAdded() {
        compose.setContent { App(graph) }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Add, find or ask anything")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Add something new").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Take a photo")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Choose photos").assertIsDisplayed()
        listOf("Note", "Task", "Reminder", "Project", "Habit").forEach { compose.onNodeWithText(it).assertExists() }
    }
}

/** The pictures of the box, beside drawings/box-*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class BoxPicturesTest {
    @get:Rule val compose = createComposeRule()

    private fun row(title: String, line: String, age: String?) = FoundRow(title, line, age, Route.Notes)
    private val empty = BoxState(earlier = emptyList())
    private val earlier = BoxState(earlier = listOf(Earlier("1", "what did I decide about paper?", "yesterday"), Earlier("2", "what moves gold", "3 weeks ago")), moreEarlier = true)
    private val typing = BoxState(line = "Order paper tomorrow", kind = LineKind.TASK, place = "Photo book", day = "Tomorrow", earlier = emptyList())
    private val results = BoxState(line = "paper", kind = LineKind.SEARCH, found = listOf(
        FoundGroup("Projects", listOf(row("Photo book", "Print the book on matte paper", "2 days ago"))),
        FoundGroup("Notes", listOf(row("Order soil before spring", "…newspaper to line the pots, any paper", "in December"),
            row("Ask about matte paper", "Ask about matte paper", "4 days ago"), row("Compared two printers", "Printly has better matte paper", "2 days ago"))),
    ))
    private val command = BoxState(earlier = emptyList(), card = BoxCard.Done(
        listOf(DoneLine("Japanese policy is paused until 1 March.", "pause Japanese policy until March", "l1")), emptyList()))
    private val check = BoxState(earlier = emptyList(), card = BoxCard.Check("c", "Delete 3 notes about the balcony?", "Delete", "Leave them", emptyList(), "delete them"))
    private val answer = BoxState(earlier = emptyList(), card = BoxCard.Answer("t", "what did I decide about paper?", "You chose Printly for its matte paper, on 29 December.",
        listOf(row("Print with Printly", "decision · 29 December 2026", null), row("Compared two printers", "note · 3 January", null)), findMore = "paper"))
    private val photo = BoxState(menu = true, kind = LineKind.NOTE, photos = listOf(BoxPhoto("a", ImageBitmap(8, 8)), BoxPhoto("b")), earlier = emptyList())
    private val cant = BoxState(line = "tidy the garden things", kind = LineKind.COMMAND, undo = UndoState("Saved", "l"),
        card = BoxCard.Cant("I can't think that through right now, but here's what I found.", "tidy the garden things"),
        found = listOf(FoundGroup("Notes", listOf(row("Garden", "Garden beds", "yesterday")))))

    private fun draw(name: String, state: BoxState, dark: Boolean = false, size: Float = 1f) {
        compose.shot(name, dark, size) { BoxScreen(state, {}) }
        compose.checkRules()
    }

    private val listed = BoxState(earlier = emptyList(), card = BoxCard.Listed("Due this week",
        listOf(row("Pay the rent", "Today", null), row("Order paper", "Tomorrow", null), row("Post the form", "Saturday, 9 January", null)), "Nothing due this week."))
    private val help = BoxState(earlier = emptyList(), card = BoxCard.Help(HelpGroup.entries))
    private val less = BoxState(earlier = emptyList(), card = BoxCard.Less(listOf(
        LessChoice(Relief.DIGEST, "Fewer things in the digest (top 3)", done = DoneLine("Changed a setting", "", "l")),
        LessChoice(Relief.TODAY, "Only what's next on Today"),
        LessChoice(Relief.PAUSE, "Pause what I haven't read for a month", "What moves gold, Small language models"),
    )))
    private val followed = BoxState(earlier = emptyList(), card = (answer.card as BoxCard.Answer).copy(follows = true))

    @Test fun myDay() = draw("box-day", listed)
    @Test fun myDayLarge() = draw("box-day-200", listed, size = 2f)
    @Test fun helpPage() = draw("box-help", help)
    @Test fun helpPageLarge() = draw("box-help-200", help, size = 2f)
    @Test fun showLess() = draw("box-less", less)
    @Test fun showLessLarge() = draw("box-less-200", less, size = 2f)
    @Test fun followUp() = draw("box-follow", followed)
    @Test fun followUpDark() = draw("box-follow-dark", followed, dark = true)

    @Test fun emptyBox() = draw("box-empty", empty)
    @Test fun emptyWithAnswers() = draw("box-earlier", earlier)
    @Test fun emptyDarkLarge() = draw("box-earlier-200-dark", earlier, dark = true, size = 2f)
    @Test fun typingATask() = draw("box-typing", typing)
    @Test fun typingLarge() = draw("box-typing-200", typing, size = 2f)
    @Test fun results() = draw("box-search", results)
    @Test fun resultsDark() = draw("box-search-dark", results, dark = true)
    @Test fun resultsLarge() = draw("box-search-200", results, size = 2f)
    @Test fun command() = draw("box-command", command)
    @Test fun aCheck() = draw("box-check", check)
    @Test fun aCheckLarge() = draw("box-check-200", check, size = 2f)
    @Test fun answer() = draw("box-answer", answer)
    @Test fun answerDark() = draw("box-answer-dark", answer, dark = true)
    @Test fun answerLarge() = draw("box-answer-200", answer, size = 2f)
    @Test fun photos() = draw("box-photo", photo)
    @Test fun photosLarge() = draw("box-photo-200", photo, size = 2f)
    @Test fun withoutAi() = draw("box-cant", cant)
    @Test fun theBar() { compose.shot("box-bar") { BoxBarLook("Add to Photo book, or ask anything", {}, {}) } }
    @Test fun theBarLarge() { compose.shot("box-bar-200", textSize = 2f) { BoxBarLook("Add to Photo book, or ask anything", {}, {}) } }
}
