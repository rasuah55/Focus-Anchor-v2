package dev.oneapp.app

import androidx.compose.runtime.MonotonicFrameClock
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.AppClock
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.SettingRow
import dev.oneapp.core.model.Tables
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.AppDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.coroutines.CoroutineContext

/**
 * A whole app for one test: database in memory, a clock the test moves, no internet but what the test lays ready. AI is off and there are
 * no keys (C4.1): an AI test switches both on for itself. Close graph.db in @After.
 */
fun testGraph(clock: AppClock = TestClock(), net: FakeNet = FakeNet()): AppGraph =
    AppGraph(ApplicationProvider.getApplicationContext(), clock, Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build(), net.client())
        .also { runBlocking { it.db.daoOf(Tables.setting).add(SettingRow(Settings.aiOn.key, Settings.aiOn.write(false))) } }

/** The scopes that did anything on the main thread since [mainInPlace]: those of the test's models. */
private val models: MutableSet<Job> = ConcurrentHashMap.newKeySet()

/** One thing at a time, as on the phone's main thread: two at once would write the same state and lose half of it. */
private val turn = ReentrantLock()

/** In @Before of a test with a model: what the model does on the main thread runs right where it is. */
@OptIn(ExperimentalCoroutinesApi::class)
fun mainInPlace() = Dispatchers.setMain(object : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        // What a drawn screen does itself carries its frame clock, and ends with the screen.
        if (context[MonotonicFrameClock] == null) context[Job]?.let { job -> models += generateSequence(job) { it.parent }.last() }
        turn.withLock { block.run() }
    }
})

/** First thing in @After: ends the work of the test's models and waits for it. Left running, it fails on the closed database, and a later test gets the blame. */
@OptIn(ExperimentalCoroutinesApi::class)
fun endModels() {
    // Cancelled while it's their turn: a model that watches WorkManager is woken in WorkManager's own lock, and would wait there for a turn whose owner waits for that lock.
    turn.withLock { models.forEach { it.cancel() } }
    runBlocking { withTimeout(30_000) { models.forEach { it.join() } } }
    models.clear()
    Dispatchers.resetMain()
}
