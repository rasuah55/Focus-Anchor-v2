package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RouterTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.parse("2027-01-05T10:00")     // a Tuesday

    private val things = listOf(
        Named(Kind.PROJECT, "book", "Photo book"), Named(Kind.PROJECT, "tax", "Tax papers"), Named(Kind.PROJECT, "pod", "Podcast plan"),
        Named(Kind.PROJECT, "garden", "Balcony garden"),
        Named(Kind.TOPIC, "jp", "Japanese policy"), Named(Kind.TOPIC, "gold", "What moves gold"), Named(Kind.TOPIC, "slm", "Small language models"),
        Named(Kind.TOPIC, "phones", "Phones", listOf("mobile")), Named(Kind.TASK, "soil", "Buy soil"), Named(Kind.TIMER, "tm", "Photo book"),
    )

    private val onBook = Kind.PROJECT to "book"
    private val onGold = Kind.TOPIC to "gold"
    private val onFinding = Kind.FINDING to "f1"
    private val onNote = Kind.NOTE to "n1"

    private fun ctx(here: Pair<Kind, String>? = null, all: List<Named> = things) = RouteContext(here, all, now, zone, "log-1", 25)

    private fun read(line: String, here: Pair<Kind, String>? = null) = route(line, ctx(here), emptyMap())

    private fun at(local: String) = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    private fun action(line: String, here: Pair<Kind, String>? = null): Action = read(line, here).let { r -> r.actions.singleOrNull() ?: error("$line -> $r") }

    @Test fun notesLinksSearchesAndQuestions() {
        val table = mapOf(
            LineKind.NOTE to listOf("Paper for the photo book: 170 g, matte", "Asha liked the blue cover", "balcony garden", "finished the intro, stuck on the chart",
                "decided to go with Printly", "the meeting went well", "read this https://example.org/a later"),
            LineKind.LINK to listOf("https://example.org/a"),
            LineKind.SEARCH to listOf("find printers", "notes about printers last month", "show me the tax papers", "where is the planter sketch"),
            LineKind.QUESTION to listOf("what did I decide about paper?", "what moves gold", "what do I need to do?", "what should I do", "क्या मैंने कागज़ चुना था",
                "日本の政策はどうですか"),
            LineKind.FOLLOW to listOf("follow small language models", "keep up with Japanese policy until March", "find me design fellowships"),
        )
        for ((kind, lines) in table) for (line in lines) {
            val r = read(line)
            assertEquals(kind, r.kind, line)
            assertTrue(!r.needsAi, line)
        }
        assertEquals(Action.AddNote("read this https://example.org/a later"), action("read this https://example.org/a later"))
        assertEquals(Action.AddNote("https://example.org/a", url = "https://example.org/a"), action("https://example.org/a"))
        assertEquals(Action.PlanTopic("keep up with Japanese policy until March"), action("keep up with Japanese policy until March"))
        assertEquals("find printers", read("find printers").query)
        assertEquals("what did I decide about this?", read("what did I decide about this?", onBook).query)
        assertEquals(LineKind.QUESTION, read("what did I decide about this?", onBook).kind)
    }

    @Test fun aNoteOnAProjectOrTopicGoesUnderIt() {
        assertEquals(Action.AddNote("Asha liked the blue cover", projectId = "book"), action("Asha liked the blue cover", onBook))
        assertEquals(Action.AddNote("Asha liked the blue cover", topicId = "gold"), action("Asha liked the blue cover", onGold))
        assertEquals(Action.AddNote("Asha liked the blue cover"), action("Asha liked the blue cover", onNote))
    }

    @Test fun tasks() {
        assertEquals(Action.AddTask("buy soil for the balcony", doOn = "2027-01-06"), action("buy soil for the balcony tomorrow"))
        assertEquals(Action.AddTask("need to renew the library card", dueOn = "2027-01-08"), action("need to renew the library card by Friday"))
        assertEquals(Action.AddTask("call Asha"), action("call Asha"))
        assertEquals(Action.AddTask("scan receipts"), action("todo: scan receipts"))
        assertEquals(Action.AddTask("print the proofs"), action("- [ ] print the proofs"))
        assertEquals(LineKind.TASK, read("call Asha").kind)
    }

    @Test fun aTaskHasAtMostTwelveWords() {
        assertEquals(LineKind.TASK, read("need to one two three four five six seven eight nine ten").kind)
        assertEquals(LineKind.NOTE, read("need to one two three four five six seven eight nine ten eleven").kind)
    }

    @Test fun theCommandExamples() {
        assertEquals(Action.PauseTopic("jp", until = "2027-03-01"), action("pause Japanese policy until March"))
        assertEquals(Action.PauseTopic("gold", until = "2027-03-01"), action("pause gold until March"))
        assertEquals(Action.ResumeTopic("gold"), action("resume What moves gold"))
        assertEquals(Action.StopTopic("slm"), action("stop following small language models"))
        assertEquals(Action.UndoEntry("log-1"), action("undo"))
        assertEquals(Action.UndoEntry("log-1"), action("undo that"))
        assertEquals(Action.SetReminder(at("2027-01-08T17:00"), "call Asha"), action("remind me on Friday at 5 to call Asha"))
        assertEquals(Action.StartCountdown(25, "Photo book", Kind.PROJECT, "book"), action("start 25 minutes on the photo book"))
        assertEquals(Action.StartWork("tax"), action("start work on tax papers"))
        assertEquals(Action.StopTimer("tm"), action("stop the timer"))
        assertEquals(Action.CorrectTopic("gold", "less about mining companies"), action("less about mining companies", onGold))
        assertEquals(Action.DigDeeper(Kind.FINDING, "f1"), action("dig deeper into this one", onFinding))
        assertEquals(Action.SuggestPosts(), action("ideas for posts"))
        assertEquals(Action.SuggestPosts("Photo book"), action("what could I post about the photo book"))
        assertEquals(Action.PlanTopic("Photo book", TopicKind.OPPORTUNITY, forKind = Kind.PROJECT, forId = "book"), action("find me a grant for this", onBook))
        assertEquals(Action.FollowSource("https://example.org/feed.xml"), action("follow https://example.org/feed.xml"))
        assertEquals(Action.PauseTopic("phones", until = "2027-03-01"), action("pause phones until March"))
        assertEquals(Action.SetProjectState("book", ProjectState.ASLEEP), action("put the photo book to sleep"))
        assertEquals(Action.SetProjectState("pod", ProjectState.ACTIVE), action("wake the podcast plan"))
        assertEquals(Action.SetNextStep("book", "order paper"), action("next step: order paper", onBook))
        assertEquals(Action.AddGoal("finish the photo book"), action("new goal: finish the photo book"))
        assertEquals(Action.AddHabit("sketch", times = 4), action("new habit: sketch 4 times a week"))
        assertEquals(Action.AddHabit("go for a walk", times = 3), action("new habit: go for a walk three times a week"))
        assertEquals(Action.AddHabit("stretch", times = 7), action("new habit: stretch every day"))
        assertEquals(Action.AddProject("Kitchen shelf"), action("new project Kitchen shelf"))
        assertEquals(LineKind.NOTE, read("new project idea came up on the train").kind)
        assertEquals(Action.AddStudy("statistics"), action("study statistics"))
        assertEquals(Action.Delete(Kind.NOTE, "n1"), action("delete this", onNote))
        assertEquals(Action.TagSensitive(Kind.NOTE, "n1", true), action("this is sensitive", onNote))
        assertEquals(Action.FileNote("n1", projectIds = listOf("garden")), action("move this to balcony garden", onNote))
        assertEquals(LineKind.COMMAND, read("pause gold until March").kind)
    }

    @Test fun theOtherCommandWordings() {
        assertEquals(Action.PauseTimer("tm"), action("pause the timer"))
        assertEquals(Action.ResumeTimer("tm"), action("resume the timer"))
        assertEquals(Action.StartCountdown(25, "Timer"), action("start a timer"))
        assertEquals(Action.StartCountdown(40, "Timer"), action("start a 40 minute timer"))
        assertEquals(Action.MoreLikeThis(Kind.FINDING, "f1"), action("more like this", onFinding))
        assertEquals(Action.LessLikeThis(Kind.FINDING, "f1"), action("less like this", onFinding))
        assertEquals(Action.CorrectTopic("gold", "more about central banks"), action("more about central banks", onGold))
        assertEquals(Action.LinkFinding("f1", listOf("book")), action("link this to photo book", onFinding))
        assertEquals(Action.SaveFinding("f1"), action("save this", onFinding))
        assertEquals(Action.SaveAnswer("c1"), action("save this", Kind.CHAT_TURN to "c1"))
        assertEquals(Action.DismissFinding("f1"), action("not interested", onFinding))
        assertEquals(Action.SetTaskState("soil", TaskState.DONE), action("done with buy soil"))
        assertEquals(Action.SetTaskState("soil", TaskState.DONE), action("tick buy soil"))
        assertEquals(Action.Delete(Kind.PROJECT, "pod"), action("delete the podcast plan"))
        assertEquals(Action.TagSensitive(Kind.PROJECT, "book", false), action("not sensitive", onBook))
        assertEquals(Action.TagSensitive(Kind.PROJECT, "book", true), action("mark this sensitive", onBook))
        assertEquals(Action.SetProjectState("book", ProjectState.FINISHED), action("finish the photo book"))
        assertEquals(Action.SetProjectState("book", ProjectState.DROPPED), action("drop the photo book"))
        assertEquals(Action.FileNote("n1", topicIds = listOf("gold")), action("file this under gold", onNote))
        assertEquals(Action.CheckNow(), action("look now"))
        assertEquals(Action.CheckNow("gold"), action("check gold now"))
        assertEquals("printer notes", read("bring back printer notes").query)
        assertEquals(LineKind.COMMAND, read("bring back printer notes").kind)
    }

    @Test fun reminders() {
        assertEquals(Action.SetReminder(at("2027-01-06T09:00"), "call Asha"), action("remind me to call Asha tomorrow"))
        assertEquals(Action.SetReminder(at("2027-01-08T09:00"), "review Monday's numbers"), action("remind me on Friday to review Monday's numbers"))
        assertEquals("When should I remind you?", read("remind me to call Asha").ask)
        assertTrue(read("remind me to call Asha").actions.isEmpty())
    }

    @Test fun untilAMonthMeansTheNextOne() {
        val march = ctx().copy(now = LocalDateTime.parse("2027-03-10T10:00"))
        assertEquals(listOf<Action>(Action.PauseTopic("phones", until = "2028-03-01")), route("pause phones until March", march, emptyMap()).actions)
        assertEquals(Action.PauseTopic("phones"), action("pause phones"))
    }

    @Test fun severalMatchesAreAskedAbout() {
        val two = things + Named(Kind.TOPIC, "mine", "Gold mining")
        val r = route("pause gold until March", ctx(all = two), emptyMap())
        assertEquals("Which one?", r.ask)
        assertEquals(listOf("gold", "mine"), r.choices.map { it.id })
        assertTrue(r.actions.isEmpty())
        assertNull(r.query)
    }

    @Test fun aNameThatMatchesNothingGoesOn() {
        assertTrue(read("pause knitting").needsAi)
        assertTrue(read("wake up early was the plan").needsAi)
        assertTrue(read("delete this").needsAi)
        assertEquals(LineKind.NOTE, read("less about mining companies").kind)
    }

    @Test fun whatNeedsAi() {
        for (line in listOf("rename the podcast plan to Audio diary", "please tidy my garden tasks")) {
            val r = read(line)
            assertEquals(LineKind.COMMAND, r.kind, line)
            assertTrue(r.needsAi, line)
            assertTrue(r.actions.isEmpty(), line)
        }
    }

    @Test fun aPasteIsNeverACommand() {
        val long = "delete the podcast plan " + "and so on ".repeat(20)
        assertEquals(LineKind.NOTE, read(long).kind)
        assertEquals(LineKind.NOTE, read("delete the podcast plan\nplease").kind)
        assertEquals(LineKind.NOTE, route(long, ctx(), mapOf(wording(long) to LineKind.COMMAND)).kind)
        assertEquals(LineKind.COMMAND, read("please " + "x".repeat(193)).kind)
        assertEquals(LineKind.NOTE, read("please " + "x".repeat(194)).kind)
    }

    @Test fun aKindIChoseIsKeptForTheWording() {
        assertEquals("call asha", wording("Call Asha again"))
        assertEquals("pay ##", wording("Pay 45 now"))
        val chosen = mapOf(wording("call Asha") to LineKind.NOTE)
        assertEquals(LineKind.NOTE, route("call Asha again", ctx(), chosen).kind)
        assertEquals(listOf<Action>(Action.AddNote("call Asha again")), route("call Asha again", ctx(), chosen).actions)
        val follow = route("https://example.org/feed.xml", ctx(), mapOf(wording("https://example.org/feed.xml") to LineKind.FOLLOW))
        assertEquals(listOf<Action>(Action.FollowSource("https://example.org/feed.xml")), follow.actions)
    }
}
