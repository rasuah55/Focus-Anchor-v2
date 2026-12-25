package dev.oneapp.app

import android.app.Notification
import android.app.NotificationManager
import dev.oneapp.app.notify.Words
import dev.oneapp.app.notify.tapped
import dev.oneapp.app.ui.share.ShareModel
import dev.oneapp.app.ui.share.ShareState
import dev.oneapp.app.ui.share.Shared
import dev.oneapp.app.notify.Due
import dev.oneapp.app.notify.DueKind
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The share window and a notification's tick while a copy is being brought back: they say so, and save once it is in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RestoreWaitTest {
    private val graph = testGraph(TestClock("2027-01-04T09:00"))

    @Before fun open() = mainInPlace()

    @After fun close() {
        endModels()
        graph.db.close()
    }

    @Test fun whatIShareWaitsWithAWordAndIsSavedAfterwards() = runBlocking<Unit> {
        withTimeout(60_000) {
            val go = CompletableDeferred<Unit>()
            val restoring = launch(Dispatchers.Default) { graph.store.bringingBack { go.await() } }
            graph.store.shut.first { it }
            val model = ShareModel(graph, "n1", Shared("Buy tape", null, emptyList()), { null }, { false })
            model.state.first { it.waiting }
            delay(300)
            assertNull(graph.store.get(Tables.note, "n1"))
            go.complete(Unit)
            restoring.join()
            model.state.first { !it.loading && !it.waiting }
            assertEquals("Buy tape", graph.store.get(Tables.note, "n1")!!.text)
            model.on(dev.oneapp.app.ui.share.ShareEvent.Close)
            model.state.first { state: ShareState -> state.closed }
        }
    }

    @Test fun aTickInANotificationWaitsWithAWordAndIsDoneAfterwards() = runBlocking<Unit> {
        val manager = graph.context.getSystemService(NotificationManager::class.java)
        fun shown(): Notification = shadowOf(manager).allNotifications.single()
        fun title() = shown().extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val id = graph.runner.run(Action.AddTask("Order the paper", doOn = "2027-01-04", dueOn = "2027-01-08")).ids.single()
        graph.notifier.deadlines(listOf(Due(DueKind.TASK, id, "Order the paper", LocalDate.parse("2027-01-05"), false)))
        val done = shadowOf(shown().actions.first { it.title == "Done" }.actionIntent).savedIntent
        withTimeout(60_000) {
            val go = CompletableDeferred<Unit>()
            val restoring = launch(Dispatchers.Default) { graph.store.bringingBack { go.await() } }
            graph.store.shut.first { it }
            val tap = launch(Dispatchers.Default) { tapped(graph, done) }
            while (title() != Words.WAITS) delay(20)
            delay(200)
            assertEquals(TaskState.OPEN, graph.store.get(Tables.task, id)!!.state)
            go.complete(Unit)
            restoring.join()
            tap.join()
        }
        assertEquals(TaskState.DONE, graph.store.get(Tables.task, id)!!.state)
        assertEquals("Done: Order the paper", title())
    }
}
