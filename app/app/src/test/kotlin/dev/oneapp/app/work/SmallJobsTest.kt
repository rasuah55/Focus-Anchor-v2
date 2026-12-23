package dev.oneapp.app.work

import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import dev.oneapp.app.OneApp
import dev.oneapp.app.testGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Tables
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SmallJobsTest {
    private val graph = testGraph()

    @After fun close() = graph.db.close()

    private suspend fun waitingNote(text: String): String = graph.runner.run(Action.AddNote(text)).ids.single()

    private suspend fun filingOf(id: String): Filing = graph.store.get(Tables.note, id)!!.filing

    @Test fun aNoteLeftWaitingByAKillIsFiledAtStart() = runTest {
        val id = waitingNote("Paper for the photo book: 170 g, matte")
        assertEquals(Filing.WAITING, filingOf(id))
        fileWaiting(graph)
        assertNotEquals(Filing.WAITING, filingOf(id))
    }

    @Test fun theFileWorkFilesWhatTheAppItselfLeftWaiting() = runTest {
        val app = ApplicationProvider.getApplicationContext<OneApp>()
        val id = app.graph.runner.run(Action.AddNote("Left by a kill")).ids.single()
        TestListenableWorkerBuilder.from(app, FileWorker::class.java).build().doWork()
        assertNotEquals(Filing.WAITING, app.graph.store.get(Tables.note, id)!!.filing)
    }

    @Test fun aHeldNoteIsNotFiledUntilTheSheetLetsItGo() = runTest {
        val id = waitingNote("Paper for the photo book: 170 g, matte")
        graph.smallJobs.held.add(id)
        fileWaiting(graph)
        assertEquals(Filing.WAITING, filingOf(id))
        graph.smallJobs.held.remove(id)
        fileWaiting(graph)
        assertNotEquals(Filing.WAITING, filingOf(id))
    }

    @Test fun aHeldNoteDoesNotKeepTheOthersFromBeingFiled() = runTest {
        val held = waitingNote("Held one")
        val free = waitingNote("Free one")
        graph.smallJobs.held.add(held)
        fileWaiting(graph)
        assertEquals(Filing.WAITING, filingOf(held))
        assertNotEquals(Filing.WAITING, filingOf(free))
    }

    @Test fun kickingQueuesTheThreeWorksAndReleasingQueuesTheFileWork() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
        val work = WorkManager.getInstance(ApplicationProvider.getApplicationContext())
        graph.smallJobs.kickAll()
        for (name in listOf(SmallJobs.FILE, SmallJobs.PAGES, SmallJobs.WORDS)) {
            assertTrue(work.getWorkInfosForUniqueWork(name).get().isNotEmpty(), "no $name work")
        }
        graph.smallJobs.held.add("n")
        graph.smallJobs.release("n")
        assertTrue("n" !in graph.smallJobs.held)
    }

    @Test fun aPageThatIsDueLaterWaitsInItsOwnQueue() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
        val work = WorkManager.getInstance(ApplicationProvider.getApplicationContext())
        graph.smallJobs.pagesLater(60 * 60_000L)
        val waiting = work.getWorkInfosForUniqueWork(SmallJobs.PAGES_WAIT).get().single()
        assertEquals(WorkInfo.State.ENQUEUED, waiting.state)
    }
}
