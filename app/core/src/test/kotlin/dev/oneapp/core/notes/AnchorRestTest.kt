package dev.oneapp.core.notes

import dev.oneapp.core.Ids
import dev.oneapp.core.model.*
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnchorRestTest {
    private val now = Instant.parse("2026-12-22T10:00:00Z").toEpochMilli()
    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    private val file = """
{
 "backup_version": 2,
 "domains": [{"id": "d1", "name": "Health", "domain_type": "area", "status": "active"}],
 "goals": [
  {"id": "g1", "title": "Run 5k", "domain_id": "d1", "status": "achieved", "target_date": "2027-03-01", "last_touched_at": "2026-12-01T05:00:00.000Z",
   "milestones": [{"id": "m1", "title": "First 1k", "done": true}, {"id": "m2", "title": "  ", "done": false}, {"id": "m3", "title": "Two k", "done": false}]},
  {"id": "g2", "title": "Dream trip", "status": "dream", "milestones": []},
  {"id": "g3", "title": "Old", "status": "archived", "milestones": []},
  {"id": "g4", "title": "Sample", "status": "active", "sample": true, "milestones": []}
 ],
 "habits": [{"id": "h1", "title": "Walk", "domain_id": "d1", "target_reps": 4, "window_days": 7, "ema_alpha": 0.15,
   "logs": ["2026-12-20", "2026-12-21"], "pause_ranges": [{"from": "2026-12-18", "until": "2026-12-19"}]}],
 "interests": [{"id": "i1", "name": "Rust", "description": "Learn the language", "search_terms": ["rust lang"], "active": true,
   "created_at": "2026-11-01T00:00:00.000Z"}],
 "developments": [
  {"id": "dv1", "interest_id": "i1", "title": "Rust 2.0 out", "summary": "It shipped.", "category": "release",
   "source_urls": ["https://www.example.com/a?utm_source=x", "https://news.example.org/b"],
   "found_at": "2026-12-10T08:00:00.000Z", "published_at": "next week", "importance": "high"},
  {"id": "dv2", "interest_id": "gone", "title": "Orphan", "source_urls": [], "found_at": "2026-12-11T08:00:00.000Z"}
 ],
 "projects": [
  {"id": "p1", "title": "Book", "domain_id": "d1", "goal_id": "g1", "status": "doing", "target_date": "2027-01-01",
   "last_activity_at": "2026-12-15T10:00:00.000Z"},
  {"id": "p2", "title": "Old idea", "status": "done", "goal_id": "missing", "last_activity_at": "2026-01-01T00:00:00.000Z"},
  {"id": "p3", "title": "Dropped", "status": "archived", "last_activity_at": "2026-01-01T00:00:00.000Z"}
 ],
 "tasks": [
  {"id": "t1", "title": "Draft", "notes_md": "Chapter one", "project_id": "p1", "state": "now", "energy": "med", "recurrence_rule": "weekly",
   "duration_mins": 25, "do_date": "2026-12-23", "due_date": "2026-12-30", "delay_count": 2, "is_started": false, "parent_task_id": "t0",
   "note_uid": "keep-1699999999000000", "created_at": "2026-12-01T00:00:00.000Z", "last_touched_at": "2026-12-02T00:00:00.000Z", "priority": "high"},
  {"id": "t2", "title": "Started thing", "state": "later", "is_started": true, "energy": "high"},
  {"id": "t3", "title": "Finished", "state": "done", "completed_at": "2026-12-05T00:00:00.000Z", "project_id": "gone", "energy": "low"},
  {"id": "t4", "title": "Archived", "state": "archived", "is_started": true},
  {"id": "t5", "title": "Unlinked", "state": "inbox", "note_uid": "vault-404"}
 ],
 "activity_log": [
  {"at": "2026-12-20T04:00:00.000Z", "kind": "focus_finished", "project_id": "p1", "task_id": "t1", "minutes": 25, "subject": "Ch1"},
  {"at": "2026-12-20T05:00:00.000Z", "kind": "focus_finished", "project_id": "nope", "minutes": 10},
  {"at": "2026-12-20T06:00:00.000Z", "kind": "task_done", "task_id": "t3"}
 ],
 "attachments": [{"name": "pic.png", "mime_type": "image/png", "data": "aGVsbG8=", "created_at": "2026-12-01T00:00:00.000Z"},
   {"name": "bad.bin", "data": "%%%"}],
 "vault_notes": [{"uid": "keep-1699999999000000", "origin": "keep"}],
 "meta": {"focus_anchor_study_state_v1": {"version": 1, "subjects": {
   "rust": {"subject": "Rust", "project_id": "p1", "approved_at": "2026-11-02T00:00:00.000Z"},
   "go": {"subject": "Go", "project_id": "nope"}}, "concept_schedules": {"x": {"wrong_count": 2}}}}
}
"""

    private val rest by lazy { AnchorRest.rest(file, now) }

    @Test fun habitsKeepTheirDaysAndBreaks() {
        val habit = rest.habits.single()
        assertEquals(Habit(id = Ids.from("fa|habits|h1"), title = "Walk", times = 4, windowDays = 7, createdOn = "2026-12-18"), habit)
        assertEquals(listOf("2026-12-20", "2026-12-21"), rest.habitDays.map { it.day })
        assertEquals("${habit.id}:2026-12-20", rest.habitDays[0].id)
        assertEquals(HabitBreak(id = Ids.from("fa|habit_breaks|h1|0"), habitId = habit.id, fromDay = "2026-12-18", untilDay = "2026-12-19"),
            rest.habitBreaks.single())
        assertTrue(rest.notes.single { it.key == "fa|habits|h1|note" }.text.contains("- ema_alpha: 0.15"))
    }

    @Test fun goalsGetTheirStatesAndMilestones() {
        assertEquals(listOf("Run 5k", "Dream trip", "Old"), rest.goals.map { it.title })
        assertEquals(listOf(GoalState.REACHED, GoalState.ACTIVE, GoalState.DROPPED), rest.goals.map { it.state })
        assertEquals("2027-03-01", rest.goals[0].targetOn)
        assertEquals(at("2026-12-01T05:00:00Z"), rest.goals[0].updatedAt)
        assertEquals(listOf("First 1k", "Two k"), rest.milestones.map { it.title })
        assertEquals(now, rest.milestones[0].doneAt)
        assertNull(rest.milestones[1].doneAt)
        assertEquals(Ids.from("fa|goals|g1"), rest.milestones[0].goalId)
        assertTrue(rest.notes.single { it.key == "fa|goals|g2|note" }.text.contains("- status: dream"))
    }

    @Test fun interestsArePausedFromFocusAnchor() {
        val topic = rest.topics.single()
        assertEquals(Topic(id = Ids.from("fa|interests|i1"), kind = TopicKind.INTEREST, title = "Rust", sentence = "Learn the language",
            state = TopicState.PAUSED, stateWhy = "From FocusAnchor", stateSince = now, createdAt = at("2026-11-01T00:00:00Z"),
            updatedAt = at("2026-11-01T00:00:00Z")), topic)
        val text = rest.notes.single { it.key == "fa|interests|i1|note" }.text
        assertTrue(text.contains("- search_terms: [\"rust lang\"]"))
        assertTrue(text.contains("- active: true"))
    }

    @Test fun developmentsAreReadAndRestedWithTheirSources() {
        val found = rest.findings.single { it.id == Ids.from("fa|developments|dv1") }
        assertEquals(FindingState.READ, found.state)
        assertEquals(Form.RESTED, found.form)
        assertEquals(Ids.from("fa|interests|i1"), found.topicId)
        assertEquals("It shipped.", found.what)
        assertEquals("https://www.example.com/a?utm_source=x", found.url)
        assertNull(found.publishedAt)
        assertEquals(at("2026-12-10T08:00:00Z"), found.foundAt)
        val sources = rest.sources.filter { it.findingId == found.id }
        assertEquals(listOf(SourceRole.MAIN, SourceRole.CONFIRMS), sources.map { it.role })
        assertEquals("https://example.com/a", sources[0].canonicalUrl)
        assertEquals("news.example.org", sources[1].site)
        val text = rest.notes.single { it.key == "fa|developments|dv1|note" }.text
        assertTrue(text.contains("- published_at: next week"))
        assertTrue(text.contains("- importance: high"))
        val orphan = rest.findings.single { it.id == Ids.from("fa|developments|dv2") }
        assertNull(orphan.topicId)
        assertTrue(rest.notes.single { it.key == "fa|developments|dv2|note" }.text.contains("- interest_id: gone"))
    }

    @Test fun studySubjectsAreOffAndKeepTheStateAsANote() {
        assertEquals(2, rest.studySubjects.size)
        val rust = rest.studySubjects[0]
        assertEquals(StudySubject(id = Ids.from("fa|study_subjects|rust"), title = "Rust", forKind = Kind.PROJECT, forId = Ids.from("fa|projects|p1"),
            on = false, createdAt = at("2026-11-02T00:00:00Z")), rust)
        assertNull(rest.studySubjects[1].forId)
        assertNull(rest.studySubjects[1].forKind)
        assertTrue(rest.notes.single { it.key == "fa|study|state|note" }.text.contains("concept_schedules"))
    }

    @Test fun projectsWaitAndAreAsleepFinishedOrDropped() {
        assertEquals(listOf(ProjectState.ASLEEP, ProjectState.FINISHED, ProjectState.DROPPED), rest.apart.projects.map { it.state })
        assertEquals("Health", rest.apart.projects[0].field)
        assertNull(rest.apart.projects[1].field)
        assertEquals(at("2026-12-15T10:00:00Z"), rest.apart.projects[0].lastWorkAt)
        val text = rest.apart.notes.single { it.key == "fa|projects|p1|note" }.text
        assertTrue(text.contains("- status: doing"))
        assertTrue(text.contains("- target_date: 2027-01-01"))
    }

    @Test fun onlyLinksToLiveRecordsAreMade() {
        val link = rest.apart.links.single()
        assertEquals(Link(id = Ids.from("fa|project_goal|p1"), fromKind = Kind.PROJECT, fromId = Ids.from("fa|projects|p1"), toKind = Kind.GOAL,
            toId = Ids.from("fa|goals|g1"), role = LinkRole.UNDER, by = By.ME, createdAt = now), link)
    }

    @Test fun tasksGetTheirStatesAndLinks() {
        val tasks = rest.apart.tasks
        assertEquals(listOf(TaskState.OPEN, TaskState.STARTED, TaskState.DONE, TaskState.DROPPED, TaskState.OPEN), tasks.map { it.state })
        val draft = tasks[0]
        assertEquals(Energy.MEDIUM, draft.energy)
        assertEquals(Repeat.WEEKLY, draft.repeat)
        assertEquals(25, draft.minutes)
        assertEquals("2026-12-23", draft.doOn)
        assertEquals("2026-12-30", draft.dueOn)
        assertEquals(2, draft.putOff)
        assertEquals(Ids.from("fa|projects|p1"), draft.projectId)
        assertNull(draft.parentId)
        assertEquals(Kind.NOTE, draft.fromKind)
        assertEquals(Ids.from("keep:1699999999000000"), draft.fromId)
        assertEquals(Energy.HIGH, tasks[1].energy)
        assertNull(tasks[2].projectId)
        assertEquals(at("2026-12-05T00:00:00Z"), tasks[2].doneAt)
        assertNull(tasks[4].fromId)
        assertNull(tasks[4].fromKind)
    }

    @Test fun taskLeftoversAndNotesStayWhole() {
        val note = rest.apart.notes.single { it.key == "fa|tasks|t1|note" }
        assertEquals("Draft", note.title)
        assertTrue(note.text.startsWith("Chapter one"))
        for (line in listOf("- state: now", "- parent_task_id: t0", "- priority: high")) assertTrue(note.text.contains(line), line)
        assertTrue(rest.apart.notes.single { it.key == "fa|tasks|t5|note" }.text.contains("- note_uid: vault-404"))
    }

    @Test fun focusSessionsBecomeTimeAndTheRestIsKept() {
        val time = rest.apart.times.single()
        assertEquals(TimeEntry(id = Ids.from("fa|activity_log|0"), projectId = Ids.from("fa|projects|p1"), taskId = Ids.from("fa|tasks|t1"),
            day = "2026-12-20", minutes = 25, note = "Ch1", createdAt = at("2026-12-20T04:00:00Z")), time)
        val history = rest.apart.notes.single { it.key == "fa|activity_log|all|note" }.text
        assertTrue(history.contains("\"kind\":\"focus_finished\",\"project_id\":\"nope\""))
        assertTrue(history.contains("\"kind\":\"task_done\""))
    }

    @Test fun attachmentsAreKeptByName() {
        assertEquals(listOf("pic.png", "bad.bin"), rest.attachments.map { it.name })
        assertEquals("hello", rest.attachments[0].bytes!!.decodeToString())
        assertEquals("image/png", rest.attachments[0].mime)
        assertNull(rest.attachments[1].bytes)
    }

    @Test fun whatHasNoTableIsKeptInNotes() {
        val other = AnchorRest.rest("""{"backup_version": 2, "tag_registry": ["area/life", "topic/rust"],
          "chat_threads": [{"id": "c1", "title": "Intake", "messages": [{"role": "user", "text": "Buy seeds"}, {"role": "assistant", "text": "Done"}]}],
          "meta": {"vault_approved_tags": ["area/life", "area/work"], "focus_anchor_intel_instructions_v1": "Only primary sources.",
            "focus_anchor_pkm_thinking_doc_v1": {"openQuestions": [{"question": "Why sleep?"}], "pendingEntries": [], "updatedAt": "x"}}}""", now)
        fun text(key: String) = other.notes.single { it.key == key }.text
        assertEquals("- area/life\n- topic/rust\n- area/work", text("fa|meta|tags|note"))
        assertEquals("Only primary sources.", text("fa|meta|instructions|note"))
        assertEquals("- openQuestions: [{\"question\":\"Why sleep?\"}]", text("fa|meta|thinking|note"))
        assertEquals("Buy seeds", text("fa|chat_threads|c1|note"))
        assertEquals(4, other.notes.size)
    }

    @Test fun aBadEntryCostsOnlyItself() {
        val bad = AnchorRest.rest("""{"backup_version": 2, "habits": [{"id": "h", "title": "Walk", "logs": ["2026-12-20", "yesterday"],
          "pause_ranges": [{"from": "2026-12-01", "until": "2026-12-02"}, {"from": "soon"}]}]}""", now)
        assertEquals(listOf("2026-12-20"), bad.habitDays.map { it.day })
        assertEquals(1, bad.habitBreaks.size)
        val text = bad.notes.single().text
        assertTrue(text.contains("yesterday") && text.contains("soon"), text)
    }

    @Test fun samplesAndOtherFilesGiveNothing() {
        assertTrue(AnchorRest.rest("""{"backup_version": 1, "habits": [{"id": "x"}]}""", now).habits.isEmpty())
        assertTrue(AnchorRest.rest("{broken", now).habits.isEmpty())
        assertTrue(rest.goals.none { it.title == "Sample" })
    }
}
