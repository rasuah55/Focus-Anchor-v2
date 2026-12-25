package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.search.Spot
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The table of typed lines (RO-A1, RO-A2): what each one is taken for and what it does. */
class TypedLinesTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.parse("2027-01-05T10:00")     // a Tuesday

    private val book = Named(Kind.PROJECT, "book", "Photo book")
    private val things = listOf(
        book, Named(Kind.PROJECT, "tax", "Tax papers"), Named(Kind.TOPIC, "gold", "What moves gold"), Named(Kind.TOPIC, "grants", "Grants for artists"),
        Named(Kind.TASK, "sketch", "Finish the sketch"), Named(Kind.TASK, "report", "Write the report"), Named(Kind.TASK, "chapter", "Read the book chapter"),
        Named(Kind.TIMER, "tm", "Photo book"),
    )
    private val reminders = listOf(Named(Kind.TIMER, "r1", "call mum"))
    private fun ctx(here: Pair<Kind, String>? = null) = RouteContext(here, things, now, zone, "log-1", 25, reminders)
    private fun read(line: String) = route(line, ctx(), emptyMap())
    private fun at(local: String) = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    private var lines = 0

    private fun does(expected: Action, vararg said: String) = said.forEach { line ->
        lines++
        val r = read(line)
        assertEquals(listOf(expected), r.actions, "$line -> $r")
        assertEquals(LineKind.COMMAND, r.kind, line)
    }

    private fun tasks(expected: Action.AddTask, vararg said: String) = said.forEach { line ->
        lines++
        val r = read(line)
        assertEquals(listOf<Action>(expected), r.actions, "$line -> $r")
        assertEquals(LineKind.TASK, r.kind, line)
    }

    private fun about(expected: About, kind: LineKind, vararg said: String) = said.forEach { line ->
        lines++
        val r = read(line)
        assertEquals(expected, r.about, "$line -> $r")
        assertEquals(kind, r.kind, line)
        assertEquals(emptyList(), r.actions, line)
    }

    private fun asks(question: String, vararg said: String) = said.forEach { line ->
        lines++
        val r = read(line)
        assertEquals(question, r.ask, "$line -> $r")
        assertEquals(emptyList(), r.actions, line)
    }

    private fun notes(vararg said: String) = said.forEach { line ->
        lines++
        val r = read(line)
        assertEquals(LineKind.NOTE, r.kind, "$line -> $r")
        assertEquals(listOf<Action>(Action.AddNote(line)), r.actions, line)
        assertNull(r.about, line)
    }

    @Test fun reminders() {
        does(Action.SetReminder(at("2027-01-06T17:00"), "call mum"), "remind me tomorrow at 5 call mum", "please remind me to call mum tomorrow at 5",
            "can you remind me call mum at 5 tomorrow")
        does(Action.SetReminder(at("2027-01-08T09:00"), "the dentist"), "remind me about the dentist on Friday", "remind me on Friday about the dentist",
            "remind me of the dentist on Friday")
        does(Action.SetReminder(at("2027-01-08T09:00"), "call Asha on Friday about the loan"), "remind me to call Asha on Friday about the loan")
        asks("When should I remind you?", "remind me to call Asha", "remind me about the dentist", "remind me", "remind me to send the Friday report")
    }

    @Test fun timers() {
        does(Action.StartCountdown(10, "Timer"), "start a timer for 10 minutes", "set a timer for 10 minutes", "10 min timer", "timer 10",
            "please set a 10 minute timer", "timer for ten minutes")
        does(Action.StartCountdown(60, "Timer"), "1 hour timer")
        does(Action.StartCountdown(10, "Photo book", Kind.PROJECT, "book"), "set a timer for 10 minutes on the photo book")
        does(Action.StopTimer("tm"), "stop the timer", "stop the timer please", "can you stop my timer", "cancel the timer")
        does(Action.Delete(Kind.TIMER, "r1"), "cancel the reminder", "delete my reminder", "please remove the reminder to call mum")
        asks("No reminder is waiting.", "cancel the reminder about tax")
    }

    @Test fun undoStudyAndFollowing() {
        does(Action.UndoEntry("log-1"), "undo it", "undo the last one", "undo the last thing", "please undo that")
        tasks(Action.AddTask("study for exam", doOn = "2027-01-06"), "study for exam tomorrow")
        tasks(Action.AddTask("follow up with Asha", doOn = "2027-01-06"), "follow up with Asha tomorrow")
        tasks(Action.AddTask("track my expenses"), "track my expenses")
        tasks(Action.AddTask("follow up on the invoice"), "follow up on the invoice")
        for (line in listOf("track gold prices", "keep up with Japanese policy until March", "follow small language models")) {
            lines++
            assertEquals(listOf<Action>(Action.PlanTopic(line)), read(line).actions, line)
        }
    }

    @Test fun addingTasksAndProjects() {
        tasks(Action.AddTask("buy milk"), "add a task to buy milk", "new task: buy milk", "please add task: buy milk", "can you add the task buy milk",
            "add buy milk to my tasks")
        tasks(Action.AddTask("x-ray results", doOn = "2027-01-06"), "new task: x-ray results tomorrow")
        does(Action.AddProject("Audio diary"), "new project: Audio diary", "please create a project called Audio diary")
        tasks(Action.AddTask("dentist", doOn = "2027-01-08", dueAt = "15:00"), "dentist friday 3pm")
        tasks(Action.AddTask("Asha's birthday", doOn = "2027-01-12"), "Asha's birthday 12 January")
        tasks(Action.AddTask("pick up parcel", doOn = "2027-01-06"), "pick up parcel tomorrow")
        for (line in listOf("get milk", "collect the prints", "drop off the form", "renew the passport", "return the library book", "order paper",
            "post the parcel", "wash the car", "clean the desk", "water the plants", "charge the camera", "print the proofs", "scan the receipts",
            "sign the lease", "submit the form", "apply for the grant", "register for the course", "cancel the subscription", "check in for the flight")) {
            tasks(Action.AddTask(line), line)
        }
    }

    @Test fun openingThings() {
        about(About.Open(null, book), LineKind.COMMAND, "open photo book", "go to the photo book", "please open my photo book")
        val screens = mapOf("tasks" to Spot.TASKS, "notes" to Spot.NOTES, "projects" to Spot.PROJECTS, "following" to Spot.FOLLOWING,
            "digest" to Spot.DIGEST, "settings" to Spot.SETTINGS, "log" to Spot.LOG)
        for ((word, spot) in screens) about(About.Open(spot, null), LineKind.COMMAND, "open $word", "go to the $word")
        for (line in listOf("quiet hours", "money limit", "keys", "back up", "my profile", "fine tuning")) {
            lines++
            val r = read(line)
            assertEquals(LineKind.SEARCH, r.kind, line)
            assertEquals(emptyList(), r.actions, line)
        }
    }

    @Test fun topicsTasksAndTheRest() {
        does(Action.StopTopic("gold"), "unfollow gold", "please unfollow gold")
        does(Action.PauseTopic("gold", "2027-03-01"), "pause gold till March", "can you pause gold until March")
        does(Action.PauseTopic("gold", "2027-01-19"), "pause gold for two weeks", "please pause gold for 2 weeks")
        does(Action.PauseTopic("grants"), "pause grants for artists")
        does(Action.SetTaskState("sketch", TaskState.DONE), "I finished the sketch task", "Finish the sketch is done",
            "I've done finish the sketch")
        does(Action.SetTaskState("report", TaskState.DONE), "the report is done", "I finished the report")
        does(Action.EditTask("report", doOn = "2027-01-06"), "snooze the report", "please snooze the report")
        does(Action.EditTask("report", doOn = "2027-01-08"), "snooze the report till Friday")
        does(Action.BackUp, "back up now", "please backup now")
        does(Action.SendToDesktop, "send to my desktop", "send to desktop")
        does(Action.SuggestPosts(), "give me post ideas", "can you give me ideas for posts")
    }

    @Test fun aboutMyDay() {
        about(About.Day(DayAsk.NEXT), LineKind.QUESTION, "what should I do", "what should I do now?", "what's next", "what do I need to do?")
        about(About.Day(DayAsk.DUE_WEEK), LineKind.QUESTION, "what's due", "what's due this week")
        about(About.Day(DayAsk.DUE_TODAY), LineKind.QUESTION, "what's due today?", "what is due today")
        about(About.Day(DayAsk.DUE_TOMORROW), LineKind.QUESTION, "what’s due tomorrow")
        about(About.Day(DayAsk.NEW), LineKind.QUESTION, "what did I miss?", "what's new")
        about(About.Day(DayAsk.TASKS), LineKind.QUESTION, "show my tasks", "please show me my tasks")
        about(About.Day(DayAsk.REMINDERS), LineKind.QUESTION, "my reminders", "show my reminders")
    }

    @Test fun helpAndTooMuch() {
        about(About.Help(HelpGroup.entries), LineKind.QUESTION, "help", "what can you do?")
        about(About.Help(listOf(HelpGroup.FOLLOW)), LineKind.QUESTION, "how do I pause a topic?")
        about(About.Help(listOf(HelpGroup.REMIND)), LineKind.QUESTION, "how do I get reminded")
        about(About.Help(listOf(HelpGroup.UNDO)), LineKind.QUESTION, "how do I bring back a deleted note?")
        about(About.TooMuch, LineKind.QUESTION, "this is too much", "too many things", "it's too much")
        lines++
        assertNull(read("how do I fix the balcony drain?").about)
    }

    @Test fun whatStaysANote() {
        notes(
            "Remind me of Goa, that light", "The timer in the oven is broken", "Track 3 is the best on this album", "The oven timer rang after 10 minutes",
            "Lovely walk today", "Met Asha on Friday", "The meeting on Friday went well", "Rain all day today", "I finished the intro",
            "The cake is done", "I finished the book", "Water was off all morning", "Post office was closed today", "Return flight was delayed",
            "Get well wishes from Asha", "Charge was 400 rupees", "Scan showed nothing", "Sign of spring on the balcony", "Open windows make the room cold",
            "Snooze button is stuck", "Unfollow your heart, she said", "Back up north the light is different", "Timer 10 on the old camera is stuck",
            "Undo is what I wanted to say to him", "Too much salt in the soup", "Help was on the way", "New project ideas came up in the shower",
            "It was cold in Delhi on 3 January", "Goa was lovely in March",
        )
        assertEquals(29, lines)
    }
}
