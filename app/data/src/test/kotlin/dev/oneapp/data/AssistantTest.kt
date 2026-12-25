package dev.oneapp.data

import dev.oneapp.core.action.Action
import dev.oneapp.core.assistant.LineKind
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DELETE_MINE = "delete my notes about the balcony"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AssistantTest {
    @get:Rule val folder = TemporaryFolder()
    private val rig by lazy { AssistantRig(folder.root) }
    private val assistant get() = rig.assistant

    @After fun close() = rig.store.db.close()

    private fun del(id: String, kind: Kind = Kind.NOTE) = """{"type":"delete","kind":"${kind.name}","id":"$id"}"""

    private suspend fun balconyNotes() = rig.put {
        for (i in 1..3) put(Tables.note, rig.note("n$i", "Balcony idea $i"))
    }

    @Test fun deletingThreeNotesWaitsForDelete(): Unit = runBlocking {
        balconyNotes()
        rig.answer = { understood(del("n1"), del("n2"), del("n3")) }
        val asked = assertIs<BoxReply.Confirm>(assistant.submit(DELETE_MINE, null))
        assertEquals("Delete 3 notes?", asked.question)
        assertEquals("Delete" to "Leave them", asked.yes to asked.no)
        assertEquals(3, rig.live(Tables.note).size)
        assertTrue(rig.log().isEmpty())

        val done = assertIs<BoxReply.Did>(assistant.confirm(asked.id, yes = true))
        assertEquals(3, done.results.size)
        assertTrue(rig.live(Tables.note).isEmpty())
        val log = rig.log()
        assertEquals(List(3) { By.AI to DELETE_MINE }, log.map { it.by to it.why })
        // A second tap runs nothing.
        assertIs<BoxReply.Cant>(assistant.confirm(asked.id, yes = true))

        for (result in done.results) rig.runner.run(Action.UndoEntry(assertNotNull(result.logId)))
        assertEquals(3, rig.live(Tables.note).size)
    }

    @Test fun leaveThemChangesNothing(): Unit = runBlocking {
        balconyNotes()
        rig.answer = { understood(del("n1")) }
        val asked = assertIs<BoxReply.Confirm>(assistant.submit(DELETE_MINE, null))
        assertEquals(BoxReply.Did(emptyList()), assistant.confirm(asked.id, yes = false))
        assertIs<BoxReply.Cant>(assistant.confirm(asked.id, yes = true))
        assertEquals(3, rig.live(Tables.note).size)
    }

    @Test fun anUnknownIdIsDroppedAndSaid(): Unit = runBlocking {
        balconyNotes()
        rig.answer = { understood(del("nope")) }
        assertEquals(BoxReply.Cant("I couldn't do that part."), assistant.submit(DELETE_MINE, null))
        assertEquals(3, rig.live(Tables.note).size)

        rig.answer = { understood(del("nope"), """{"type":"add_task","text":"buy twine"}""") }
        val done = assertIs<BoxReply.Did>(assistant.submit("please sort out the twine", null))
        assertEquals(listOf("I couldn't do that part."), done.say)
        assertEquals(listOf("buy twine"), rig.live(Tables.task).map { it.text })
    }

    @Test fun oneThatCannotBeDoneDoesNotStopTheOthers(): Unit = runBlocking {
        rig.answer = { understood("""{"type":"add_note","text":""}""", """{"type":"add_task","text":"buy twine"}""") }
        val done = assertIs<BoxReply.Did>(assistant.submit("please sort out my phones", null))
        assertEquals(1, done.results.size)
        assertEquals(listOf("There's nothing to save yet."), done.say)
        assertEquals(listOf("buy twine"), rig.live(Tables.task).map { it.text })
    }

    @Test fun aKindIChoseIsKeptForTheWording(): Unit = runBlocking {
        val first = assertIs<BoxReply.Saved>(assistant.submit("call Asha", null, LineKind.NOTE))
        assertEquals(LineKind.NOTE, first.kind)
        assertEquals(LineKind.NOTE, assertIs<BoxReply.Saved>(assistant.submit("call Asha again", null)).kind)
        assertEquals(2, rig.live(Tables.note).size)
        assertTrue(rig.live(Tables.task).isEmpty())
        assertEquals("NOTE", StatusBook(rig.store.db, rig.clock).get("box:call asha")?.detail)
    }

    @Test fun whichOneChangesNothingUntilPicked(): Unit = runBlocking {
        rig.put {
            put(Tables.topic, rig.topic("gold", "What moves gold"))
            put(Tables.topic, rig.topic("mine", "Gold mining"))
        }
        val before = rig.live(Tables.topic)
        val asked = assertIs<BoxReply.Choose>(assistant.submit("pause gold until March", null))
        assertEquals("Which one?", asked.question)
        assertEquals(setOf("gold", "mine"), asked.choices.map { it.id }.toSet())
        assertEquals(before, rig.live(Tables.topic))

        assertIs<BoxReply.Did>(assistant.pick(asked, asked.choices.first { it.id == "mine" }))
        val after = rig.live(Tables.topic).associateBy { it.id }
        assertEquals(TopicState.PAUSED to "2027-03-01", after.getValue("mine").state to after.getValue("mine").resumeOn)
        assertEquals(TopicState.ACTIVE, after.getValue("gold").state)
        assertEquals(0, rig.requests())
    }

    @Test fun withoutAiALineIsStillKeptAndAnUnplacedOneShowsWhatWasFound(): Unit = runBlocking {
        for (without in listOf<() -> Unit>({ rig.key = null }, { rig.online = false })) {
            rig.key = "sk-test"; rig.online = true
            without()
            assertIs<BoxReply.Saved>(assistant.submit("Asha liked the blue cover", null))
            val cant = assertIs<BoxReply.Cant>(assistant.submit("please tidy the blue cover", null))
            assertEquals("I can't think that through right now, but here's what I found.", cant.message)
            assertTrue(cant.found.isNotEmpty())
        }
        rig.settings.let { rig.runner.run(Action.ChangeSetting(Settings.monthLimitInr.key, "0")) }
        rig.key = "sk-test"; rig.online = true
        assertIs<BoxReply.Cant>(assistant.submit("please tidy the blue cover", null))
        assertIs<BoxReply.Saved>(assistant.submit("the meeting went well", null))
        assertEquals(0, rig.requests())
        assertEquals(3, rig.live(Tables.note).size)
    }

    @Test fun somethingThatBecameSensitiveWhileItWaitedIsAskedAboutAgain(): Unit = runBlocking {
        rig.put {
            put(Tables.project, rig.project("a", "Balcony garden"))
            put(Tables.project, rig.project("b", "Balcony shed"))
        }
        rig.answer = { understood(del("a", Kind.PROJECT), del("b", Kind.PROJECT)) }
        val asked = assertIs<BoxReply.Confirm>(assistant.submit("please delete both balcony things", null))
        assertEquals("Delete 2 projects?", asked.question)
        rig.runner.run(Action.Delete(Kind.PROJECT, "b"))
        rig.runner.run(Action.TagSensitive(Kind.PROJECT, "a", true))

        val again = assertIs<BoxReply.Confirm>(assistant.confirm(asked.id, yes = true))
        assertEquals("Delete 1 project? This uses something you marked as sensitive. Go ahead?", again.question)
        assertEquals("Go ahead" to "Leave it", again.yes to again.no)
        assertEquals(listOf("a"), rig.live(Tables.project).map { it.id })

        val done = assertIs<BoxReply.Did>(assistant.confirm(again.id, yes = true))
        assertEquals(1, done.results.size)
        assertTrue(rig.live(Tables.project).isEmpty())
    }

    @Test fun raisingAMoneyLimitIsAskedAbout(): Unit = runBlocking {
        rig.answer = { understood("""{"type":"change_setting","key":"money.askAboveInr","value":"500"}""") }
        val asked = assertIs<BoxReply.Confirm>(assistant.submit("please ask me less about costs", null))
        assertEquals("This costs about ₹500. Go ahead?", asked.question)
        assertEquals("Go ahead" to "Not now", asked.yes to asked.no)
        assertEquals(20, rig.settings.get(Settings.askAboveInr))
    }

    /** The searches of a dig count too, once the free ones are used up. */
    @Test fun aDigIsAskedAboutWithItsSearches(): Unit = runBlocking {
        rig.put {
            put(Tables.topic, rig.topic("gold", "What moves gold"))
            put(Tables.setting, SettingRow(Settings.askAboveInr.key, "15", 0L))
        }
        rig.answer = { understood("""{"type":"dig_deeper","kind":"TOPIC","id":"gold"}""") }
        val asked = assertIs<BoxReply.Confirm>(assistant.submit("please find out much more on this one", Kind.TOPIC to "gold").also { rig.freeSearches = 100 })
        assertTrue(asked.question.startsWith("This costs about ₹"), asked.question)
        assertTrue(assistant.submit("please find out even more on this one", Kind.TOPIC to "gold") !is BoxReply.Confirm)
    }

    @Test fun anOpportunitySearchIsAboutTheNoteOnScreen(): Unit = runBlocking {
        rig.put {
            put(Tables.note, rig.note("n", "Seed library for balconies\nmore words"))
            put(Tables.note, rig.note("s", "Private matter").copy(sensitive = true))
        }
        assertIs<BoxReply.Did>(assistant.submit("find me a grant for this", Kind.NOTE to "n"))
        assertEquals(listOf("Seed library for balconies"), rig.live(Tables.topic).map { it.sentence })
        assertEquals(BoxReply.Cant("In a few words, what should I look for?"), assistant.submit("find me a grant for this", Kind.NOTE to "s"))
        assertEquals(1, rig.live(Tables.topic).size)
    }

    @Test fun aSensitiveThingOnScreenGoesWithoutItsTitleOrAList(): Unit = runBlocking {
        rig.put {
            put(Tables.project, rig.project("a", "Clinic visits", sensitive = true))
            put(Tables.project, rig.project("b", "Balcony garden"))
        }
        val open = assistant.understandInput("please tidy this", Kind.PROJECT to "b")
        assertTrue("Clinic" !in open.text)
        assertNull(open.known["a"])
        val private = assistant.understandInput("please tidy this", Kind.PROJECT to "a")
        assertTrue(private.sensitive)
        assertTrue("Clinic" !in private.text && "Balcony" !in private.text)
        assertEquals(mapOf("a" to Kind.PROJECT), private.known)
    }

    @Test fun atMostSixtyThingsTheOnesSharingWordsFirst(): Unit = runBlocking {
        rig.put {
            for (i in 1..70) put(Tables.project, rig.project("p$i", "Thing $i"))
            put(Tables.project, rig.project("z", "Balcony garden"))
        }
        val input = assistant.understandInput("please tidy the balcony garden", null)
        assertEquals(60, input.known.size)
        assertTrue(input.text.lines().first { it.startsWith("- ") }.contains("Balcony garden"))
        assertTrue(input.text.startsWith("TODAY\n2027-01-05 Tuesday\nLINE\nplease tidy the balcony garden\nHERE\nnothing\nTHINGS\n"))
    }
}
