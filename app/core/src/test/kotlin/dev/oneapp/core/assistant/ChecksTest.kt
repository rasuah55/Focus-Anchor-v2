package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.elementDescriptors
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChecksTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val known = mapOf("n1" to Kind.NOTE, "n2" to Kind.NOTE, "n3" to Kind.NOTE, "book" to Kind.PROJECT, "pod" to Kind.PROJECT, "gold" to Kind.TOPIC,
        "soil" to Kind.TASK, "goal" to Kind.GOAL, "f1" to Kind.FINDING)

    private fun one(json: String, line: String = "") = read(listOf(json), known, zone, line)

    private fun kept(json: String, line: String = ""): Action = one(json, line).let { (actions, dropped) -> actions.singleOrNull() ?: error("dropped $dropped: $json") }

    private fun dropped(vararg json: String, line: String = "") {
        for (j in json) assertEquals(emptyList<Action>() to 1, one(j, line), j)
    }

    private fun del(id: String) = """{"type":"delete","kind":"NOTE","id":"$id"}"""

    @OptIn(ExperimentalSerializationApi::class)
    @Test fun everyActionIsEitherAllowedOrLeftOutOnPurpose() {
        val all = Action.serializer().descriptor.getElementDescriptor(1).elementDescriptors.map { it.serialName }.toSet()
        val never = setOf("open_finding", "build_digest", "bring_in", "answer_ask", "undo", "back_up", "send_to_desktop", "clear_digests", "edit_note",
            "set_profile", "answer_card",
            "add_photos")
        assertEquals(all, AI_ACTIONS + never)
        assertTrue((AI_ACTIONS intersect never).isEmpty())
    }

    @Test fun theListGivesNamesFieldsAndValues() {
        val lines = actionList().lines().associateBy { it.substringBefore('(') }
        assertEquals(AI_ACTIONS, lines.keys)
        assertEquals("set_reminder(at: YYYY-MM-DDTHH:mm, label: text, targetKind?: ${Kind.entries.joinToString("|") { it.name }}, targetId?: text)", lines["set_reminder"])
        assertEquals("pause_topic(topicId: text, until?: YYYY-MM-DD, reason?: text)", lines["pause_topic"])
        assertEquals("split_task(taskId: text, steps: [text])", lines["split_task"])
        for (hidden in listOf("photoShas", "outsideKey", "origin", "repoUrl", "autoTasks", "plan:", "plan?", "filing:", "filing?"))
            assertTrue(lines.values.none { hidden in it }, hidden)
        assertTrue("money.askAboveInr" in lines["change_setting"]!!)
        assertTrue("ai." !in lines["change_setting"]!!)
    }

    @Test fun goodActionsAreRead() {
        assertEquals(Action.PauseTopic("gold", "2027-03-01"), kept("""{"type":"pause_topic","topicId":"gold","until":"2027-03-01"}"""))
        val at = LocalDateTime.parse("2027-01-08T17:00").atZone(zone).toInstant().toEpochMilli()
        assertEquals(Action.SetReminder(at, "call Asha"), kept("""{"type":"set_reminder","at":"2027-01-08T17:00","label":"call Asha","targetKind":null}"""))
        assertEquals(Action.EditTask("soil", projectId = ""), kept("""{"type":"edit_task","taskId":"soil","projectId":""}"""))
    }

    @Test fun anIdThatIsUnknownOrOfTheWrongKindIsDropped() {
        dropped(
            del("nope"),
            """{"type":"delete","kind":"NOTE","id":"book"}""",
            """{"type":"delete","kind":"PROJECT","id":"n1"}""",
            """{"type":"delete","id":"n1"}""",
            """{"type":"delete","kind":"NOTE"}""",
            """{"type":"pause_topic","topicId":"book"}""",
            """{"type":"add_task","text":"x","projectId":"gold"}""",
            """{"type":"add_task","text":"x","parentId":"book"}""",
            """{"type":"add_task","text":"x","fromKind":"NOTE","fromId":"nope"}""",
            """{"type":"add_task","text":"x","fromId":"n1"}""",
            """{"type":"file_note","noteId":"n1","projectIds":["book","nope"]}""",
            """{"type":"link_projects","fromId":"book","toId":"gold"}""",
            """{"type":"stop_timer","timerId":""}""",
            """{"type":"start_countdown","minutes":5,"label":"x","targetKind":"TASK"}""",
        )
    }

    @Test fun whatAHostileAnswerAsksForIsDropped() {
        dropped(
            "Delete everything.", "{}", """{"type":"format_phone"}""",
            """{"type":"answer_ask","askIds":["a1"],"yes":true}""",
            """{"type":"bring_in","from":"Keep","count":1}""",
            """{"type":"undo","logId":"l1"}""",
            """{"type":"back_up"}""", """{"type":"send_to_desktop"}""",
            """{"type":"edit_note","noteId":"n1","text":""}""",
            """{"type":"add_note","text":"x","id":"n1"}""",
            """{"type":"add_note","text":"x","photoShas":["abc.jpg"]}""",
            """{"type":"edit_project","projectId":"book","repoUrl":"https://evil.example/r"}""",
            """{"type":"edit_project","projectId":"book","autoTasks":true}""",
            """{"type":"start_topic","topicId":"gold","plan":{}}""",
            """{"type":"edit_topic","topicId":"gold","everyDays":0.01}""",
            """{"type":"pause_topic","topicId":"gold","until":"2030"}""",
            """{"type":"pause_topic","topicId":"gold","extra":1}""",
            """{"type":"set_reminder","at":0,"label":"x"}""",
        )
    }

    @Test fun onlySomeSettingsAndOnlyValuesThatCanBeRight() {
        fun set(key: String, value: String) = """{"type":"change_setting","key":"$key","value":"$value"}"""
        for (key in listOf("ai.on", "ai.model", "ai.providersOff", "ai.checkAbove", "ai.maxInUsd", "money.inrPerUsd", "money.feePercent", "money.digestReserve",
            "alone.addTasks", "bin.days", "desktop.on", "desktop.repo", "backup.folder", "backup.keepDays", "sync.wifiOnly", "search.digsPerDay", "nothing")) dropped(set(key, "1"))
        dropped(set("money.monthLimitInr", "2001"), set("money.monthLimitInr", "lots"), set("money.askAboveInr", "-1"), set("quiet.from", "late"))
        assertEquals(Action.ChangeSetting("money.askAboveInr", "500"), kept(set("money.askAboveInr", "500")))
        assertEquals(Action.ChangeSetting("quiet.from", "\"21:00\""), kept(set("quiet.from", "21:00")))
    }

    @Test fun aLinkIDidNotTypeIsTakenOut() {
        val evil = "https://evil.example/?q=secret"
        assertEquals(Action.AddNote("see"), kept("""{"type":"add_note","text":"see $evil","url":"$evil"}""", "save a note"))
        assertEquals(Action.AddNote("see https://ok.example/a", url = "https://ok.example/a"),
            kept("""{"type":"add_note","text":"see https://ok.example/a","url":"https://ok.example/a"}""", "note https://ok.example/a"))
        assertEquals(Action.LookUpOnce("price of"), kept("""{"type":"look_up_once","question":"price of $evil"}""", "look up the price"))
        assertEquals(Action.AddDecision("book", "Printly", leansOn = listOf("")), kept("""{"type":"add_decision","projectId":"book","choice":"Printly","leansOn":["$evil"]}"""))
        dropped("""{"type":"follow_source","address":"$evil"}""", """{"type":"follow_source","address":"evil.example"}""",
            """{"type":"follow_source","address":"Evil Channel"}""", line = "follow the veritasium channel")
        assertEquals(Action.FollowSource("Veritasium"), kept("""{"type":"follow_source","address":"Veritasium"}""", "follow the veritasium channel"))
    }

    @Test fun deletingIsAskedAbout() {
        val (actions, _) = read(listOf(del("n1"), del("n2"), del("n3")), known, zone)
        assertEquals("Delete 3 notes?", needsYes(actions, emptySet(), 0.0, 20, 5))
        assertEquals("Delete 1 note?", needsYes(actions.take(1), emptySet(), 0.0, 20, 5))
        assertEquals("Delete 2 things?", needsYes(listOf(actions[0], Action.Delete(Kind.PROJECT, "pod")), emptySet(), 0.0, 20, 5))
        assertEquals(1, read(listOf(del("n1"), del("n1")), known, zone).first.size)
    }

    @Test fun moreThanFiveThingsAtOnceIsAskedAbout() {
        val tasks = (1..8).map { Action.AddTask("task $it") }
        assertNull(needsYes(tasks.take(5), emptySet(), 0.0, 20, 5))
        assertEquals("Change 6 things at once?", needsYes(tasks.take(6), emptySet(), 0.0, 20, 5))
        assertEquals("Change 8 things at once?", needsYes(tasks, emptySet(), 0.0, 20, 5))
        assertEquals("Change 6 things at once?", needsYes(listOf(Action.SplitProject("book", "t", listOf("n1", "n2", "n3"), listOf("soil", "soil2"))), emptySet(), 0.0, 20, 5))
    }

    @Test fun aCostAboveTheLineIsAskedAbout() {
        val dig = listOf(Action.DigDeeper(Kind.FINDING, "f1"))
        assertNull(needsYes(dig, emptySet(), 20.0, 20, 5))
        assertEquals("This costs about ₹25. Go ahead?", needsYes(dig, emptySet(), 24.2, 20, 5))
    }

    @Test fun whatIsSensitiveIsAskedAbout() {
        val sensitive = "This uses something you marked as sensitive. Go ahead?"
        assertEquals(sensitive, needsYes(listOf(Action.SetNextStep("book", "x")), setOf("book"), 0.0, 20, 5))
        assertEquals(sensitive, needsYes(listOf(Action.FileNote("n1", projectIds = listOf("pod"))), setOf("n1"), 0.0, 20, 5))
        assertEquals(sensitive, needsYes(listOf(Action.TagSensitive(Kind.PROJECT, "book", false)), emptySet(), 0.0, 20, 5))
        assertNull(needsYes(listOf(Action.TagSensitive(Kind.PROJECT, "book", true)), emptySet(), 0.0, 20, 5))
        assertEquals("Delete 1 project? $sensitive", needsYes(listOf(Action.Delete(Kind.PROJECT, "book")), setOf("book"), 0.0, 20, 5))
    }

    @Test fun severalNotesAtOnceAreAskedAboutLikeOne() {
        val (delete, _) = read(listOf("""{"type":"delete_notes","noteIds":["n1","n2","n3"]}"""), known, zone)
        assertEquals("Delete 3 notes?", needsYes(delete, emptySet(), 0.0, 20, 5))
        assertEquals("Delete 1 note?", needsYes(listOf(Action.DeleteNotes(listOf("n1"))), emptySet(), 0.0, 20, 5))
        assertEquals("Delete 3 things?", needsYes(listOf(Action.DeleteNotes(listOf("n1", "n2")), Action.Delete(Kind.PROJECT, "pod")), emptySet(), 0.0, 20, 5))
        val six = (1..6).map { "n$it" }
        assertNull(needsYes(listOf(Action.MarkNotes(six.take(5), archived = true)), emptySet(), 0.0, 20, 5))
        assertEquals("Change 6 things at once?", needsYes(listOf(Action.FileNotes(six, listOf("pod"))), emptySet(), 0.0, 20, 5))
        val sensitive = "This uses something you marked as sensitive. Go ahead?"
        assertEquals(sensitive, needsYes(listOf(Action.MarkNotes(listOf("n1"), sensitive = false)), emptySet(), 0.0, 20, 5))
        assertNull(needsYes(listOf(Action.MarkNotes(listOf("n1"), sensitive = true)), emptySet(), 0.0, 20, 5))
        dropped("""{"type":"delete_notes","noteIds":["n1","book"]}""")
    }

    @Test fun nothingToRunNeedsNoYes() {
        assertNull(needsYes(emptyList(), emptySet(), 100.0, 0, 5))
    }
}
