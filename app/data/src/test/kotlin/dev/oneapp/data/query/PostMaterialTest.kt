package dev.oneapp.data.query

import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.posts.MaterialType
import dev.oneapp.data.Store
import dev.oneapp.data.action.link
import dev.oneapp.data.action.signal
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PostMaterialTest {
    private val clock = TestClock()
    private val store: Store = memoryStore(clock)
    private val material = PostMaterial(store.db, clock)
    private val day = 86_400_000L
    private val now = clock.now()
    private val week = now - 7 * day

    @After fun close() = store.db.close()

    private suspend fun edit(block: suspend Store.Tx.() -> Unit) {
        store.write(By.ME, Action.EditNote("x", "")) { did = "Added a test row"; block() }
    }

    private suspend fun project(id: String, title: String, tagged: Boolean = false, field: String? = null) = edit {
        put(Tables.project, Project(id = id, title = title, field = field, stateSince = now, lastWorkAt = now, sensitive = tagged, createdAt = now, updatedAt = now))
    }

    private suspend fun note(
        id: String, text: String, kind: UpdateKind = UpdateKind.PROGRESS, project: String? = null, tagged: Boolean = false,
        at: Long = now - day, tags: List<String> = emptyList(), about: Pair<Kind, String>? = null,
    ) = edit {
        put(Tables.note, Note(id = id, text = text, updateKind = kind, sensitive = tagged, tags = tags, aboutKind = about?.first, aboutId = about?.second,
            createdAt = at, updatedAt = at))
        if (project != null) link(Kind.NOTE to id, Kind.PROJECT to project, LinkRole.IN, By.ME)
    }

    private suspend fun decision(id: String, projectId: String, choice: String, noteId: String? = null, state: DecisionState = DecisionState.STANDS) = edit {
        put(Tables.decision, Decision(id = id, projectId = projectId, choice = choice, rejected = listOf("Inkhouse", "Mail"), reason = "matte paper is cheaper",
            noteId = noteId, state = state, decidedAt = now - day))
    }

    private suspend fun task(id: String, projectId: String?, text: String, from: Pair<Kind, String>? = null, done: Long = now - day) = edit {
        put(Tables.task, Task(id = id, text = text, projectId = projectId, state = TaskState.DONE, fromKind = from?.first, fromId = from?.second,
            doneAt = done, createdAt = done, updatedAt = done))
    }

    private suspend fun topic(id: String, title: String, tagged: Boolean = false, parent: String? = null) = edit {
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, sensitive = tagged, parentId = parent,
            stateSince = now, createdAt = now, updatedAt = now))
    }

    private suspend fun finding(id: String, topicId: String?, title: String, opened: Long? = now - day, helps: String? = null,
        kind: FindingKind = FindingKind.NEWS, state: FindingState = FindingState.READ) = edit {
        put(Tables.finding, Finding(id = id, kind = kind, title = title, what = "Sales rose 40%.", topicId = topicId, foundAt = now - 3 * day,
            openedAt = opened, publishedAt = now - 2 * day, confirms = 2, state = state))
        if (helps != null) link(Kind.FINDING to id, Kind.PROJECT to helps, LinkRole.HELPS, By.ME)
    }

    private suspend fun ids() = material.gather(week, null).map { it.id }.toSet()

    @Test fun `every kind of material is gathered`() = runBlocking<Unit> {
        project("p1", "Photo book", field = "Publishing")
        topic("parent", "Plants")
        topic("t1", "Ferns", parent = "parent")
        note("n1", "Sent the proofs", project = "p1")
        note("n2", "The colours print dull", kind = UpdateKind.PROBLEM, project = "p1")
        note("n3", "Going with Printly", kind = UpdateKind.DECISION, project = "p1")
        decision("d1", "p1", "Printly")
        task("k1", "p1", "Order a proof")
        finding("f1", "t1", "Ferns like shade")
        note("old1", "Post idea: how I pick paper", kind = UpdateKind.NONE, at = now - 40 * day)

        val all = material.gather(week, null).associateBy { it.id }
        assertEquals(setOf("n1", "n2", "n3", "d1", "k1", "f1", "old1"), all.keys)
        assertEquals(MaterialType.NOTE_PROGRESS, all.getValue("n1").type)
        assertEquals("Publishing", all.getValue("n1").field)
        assertEquals("Photo book", all.getValue("n1").project)
        assertEquals("p1", all.getValue("n1").projectId)
        assertEquals(MaterialType.NOTE_PROBLEM, all.getValue("n2").type)
        assertEquals(MaterialType.DECISION, all.getValue("n3").type)
        assertEquals("Printly", all.getValue("d1").text)
        assertEquals("Inkhouse", all.getValue("d1").rejected)
        assertEquals("matte paper is cheaper", all.getValue("d1").reason)
        assertEquals(MaterialType.TASK_DONE, all.getValue("k1").type)
        assertEquals("Ferns like shade\nSales rose 40%.", all.getValue("f1").text)
        assertEquals("Plants", all.getValue("f1").field)
        assertEquals(2, all.getValue("f1").sources)
        assertEquals(now - 2 * day, all.getValue("f1").publishedAt)
        assertEquals(MaterialType.OLD_IDEA, all.getValue("old1").type)
    }

    @Test fun `nothing sensitive reaches the material`() = runBlocking<Unit> {
        project("tax", "Tax papers", tagged = true)
        project("p1", "Photo book")
        topic("secret", "Health", tagged = true)
        topic("child", "Sleep", parent = "secret")
        topic("t1", "Ferns")
        note("tagged", "a line", tagged = true)
        note("in", "a line", project = "tax")
        note("aboutIt", "a line", about = Kind.PROJECT to "tax")
        note("secretNote", "a line", kind = UpdateKind.NONE, tagged = true)
        decision("d1", "tax", "Claim it")
        decision("d2", "p1", "Printly", noteId = "secretNote")
        task("k1", "tax", "File it")
        task("k2", "p1", "Call them", from = Kind.NOTE to "secretNote")
        finding("f1", "secret", "one")
        finding("f2", "child", "two")
        finding("f3", "t1", "three", helps = "tax")
        note("oldTagged", "Post idea: tax tricks", kind = UpdateKind.NONE, tagged = true, at = now - 40 * day)
        note("oldIn", "Post idea: more tax tricks", kind = UpdateKind.NONE, project = "tax", at = now - 40 * day)
        note("fine", "Sent the proofs", project = "p1")

        assertEquals(setOf("fine"), ids())
        assertTrue(material.gather(week, "tax papers").isEmpty())
    }

    @Test fun `only what happened in the time asked for`() = runBlocking<Unit> {
        project("p1", "Photo book")
        topic("t1", "Ferns")
        note("late", "old progress", at = now - 8 * day)
        note("edge", "on the line", at = week)
        note("kept", "Post idea: kept", kind = UpdateKind.NONE, at = now - day)
        decision("gone", "p1", "Replaced", state = DecisionState.REPLACED)
        task("k1", "p1", "long ago", done = now - 8 * day)
        finding("f1", "t1", "not opened", opened = null)
        finding("f2", "t1", "saved later", opened = null)
        finding("f3", "t1", "dismissed", state = FindingState.DISMISSED)
        finding("f4", "t1", "a job", kind = FindingKind.OPPORTUNITY)
        edit { signal(SignalKind.SAVED, Kind.FINDING to "f2") }

        assertEquals(setOf("edge", "f2"), ids())
    }

    @Test fun `two old content notes, newest first, not ones used in 90 days`() = runBlocking<Unit> {
        note("a", "Write about ferns", kind = UpdateKind.NONE, at = now - 31 * day)
        note("b", "a thread about paper", kind = UpdateKind.NONE, at = now - 50 * day)
        note("c", "Blog about ink", kind = UpdateKind.NONE, at = now - 60 * day)
        note("tag", "ferns", kind = UpdateKind.NONE, at = now - 70 * day, tags = listOf("content idea"))
        note("young", "Essay on light", kind = UpdateKind.NONE, at = now - 30 * day)
        note("plain", "I seriesly doubt it", kind = UpdateKind.NONE, at = now - 80 * day)
        assertEquals(setOf("a", "b"), ids())

        edit { link(Kind.POST_IDEA to "i1", Kind.NOTE to "a", LinkRole.BASED_ON, By.APP) }
        assertEquals(setOf("b", "c"), ids())

        clock.forward(days = 91)
        assertEquals(setOf("young", "a"), material.gather(clock.now() - 7 * day, null).map { it.id }.toSet())
    }

    @Test fun `asked about a project, only its material`() = runBlocking<Unit> {
        project("p1", "Photo book")
        project("p2", "Balcony")
        note("n1", "Sent the proofs", project = "p1")
        note("n2", "Watered the ferns", project = "p2")
        note("n3", "Proofs came back")
        decision("d1", "p1", "Printly")

        assertEquals(setOf("n1", "d1"), material.gather(week, "the photo book").map { it.id }.toSet())
        assertEquals(setOf("n1", "n3"), material.gather(week, "proofs").map { it.id }.toSet())
    }

    @Test fun `open ideas come with their sources and projects`() = runBlocking<Unit> {
        project("p1", "Photo book")
        note("n1", "Sent the proofs", project = "p1")
        decision("d1", "p1", "Printly")
        edit {
            put(Tables.postIdea, PostIdea(id = "i1", point = "A point", whyNow = "now", subject = "proofs", createdAt = now))
            link(Kind.POST_IDEA to "i1", Kind.NOTE to "n1", LinkRole.BASED_ON, By.APP)
            link(Kind.POST_IDEA to "i1", Kind.DECISION to "d1", LinkRole.BASED_ON, By.APP)
        }
        val queries = store.db.postQueries()
        assertEquals(listOf("i1"), queries.open().first().map { it.id })
        assertTrue(queries.kept(50).first().isEmpty())
        assertEquals(setOf("Sent the proofs", "Printly"), queries.sources("").first().map { it.title }.toSet())
        assertEquals(listOf(IdeaProject("i1", "p1", "Photo book")), queries.projects().first())
    }
}
