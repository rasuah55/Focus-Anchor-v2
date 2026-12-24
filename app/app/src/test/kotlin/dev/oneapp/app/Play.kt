package dev.oneapp.app

import android.os.BatteryManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.oneapp.app.ui.digest.DigestEvent
import dev.oneapp.app.ui.digest.DigestModel
import dev.oneapp.app.ui.digest.DigestState
import dev.oneapp.app.ui.today.TodayEvent
import dev.oneapp.app.ui.today.TodayModel
import dev.oneapp.app.ui.today.TodayState
import dev.oneapp.app.work.conditions
import dev.oneapp.core.FakeNet
import dev.oneapp.core.MadeUp
import dev.oneapp.core.Scenes
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.at
import dev.oneapp.core.model.Digest
import dev.oneapp.core.model.SourceKind
import dev.oneapp.core.model.Tables
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.today
import dev.oneapp.data.Fill
import dev.oneapp.data.action.Outcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.robolectric.Shadows.shadowOf
import java.time.Instant
import java.time.LocalTime

/**
 * The whole app, played over days (09-tests.md, "Moving time"): the real graph, the real night and the screens' own models. Only the clock,
 * the network, the model, the mailbox and what the phone says are pretended. It puts the main thread in place itself, so a test needs
 * only `@After fun close() = play.close()`. size or scene = what is there before the first day; ai = a key and the fake [model].
 */
class Play(start: String = "2027-01-04T07:30", size: MadeUp.Size? = null, scene: String? = null, ai: Boolean = false) {
    val clock = TestClock(start)
    val net = FakeNet()
    val model = FakeModel()
    val mail = FakeMail()
    private val answers = PlayAnswers(net, clock, model)
    private var online = true
    val graph: AppGraph

    init {
        val app = ApplicationProvider.getApplicationContext<OneApp>()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        shadowOf(app.getSystemService(BatteryManager::class.java)).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 80)
        mainInPlace()
        // net stays last: it answers or refuses, and never passes a request on.
        graph = PlayGraph(clock, net.client().newBuilder().apply { interceptors().add(0, answers) }.build(), { online }, mail)
        mail.keys = graph.keys
        runBlocking {
            size?.let { Fill.into(graph.db, MadeUp.data(it, clock.now())) }
            scene?.let { Fill.into(graph.db, Scenes.of(it, clock.now())) }
            // The first start is done, or no night is ever due.
            graph.status.ok("first:end")
            if (ai) {
                graph.keys.set(KeyName.OPENROUTER, "made-up-key")
                net.on("openrouter.ai/api/v1/endpoints/zdr", model.providers(graph.settings.get(dev.oneapp.core.settings.Settings.aiModel)))
            }
        }
    }

    /** From now on every news search and every source has [perDay] new items each day. */
    fun news(perDay: Int = 6) {
        answers.perDay = perDay
    }

    /** Runs the night at the next 05:00, then it is 07:30. Offline, any request fails as it would on the phone. */
    suspend fun night(online: Boolean = true) {
        val fiveToday = clock.at(clock.today(), NIGHT)
        val day = if (fiveToday > clock.now()) clock.today() else clock.today().plusDays(1)
        clock.set("${day}T$NIGHT")
        this.online = online
        net.offline = !online
        try {
            // Off the test's own dispatcher: in runTest's skipped time every step would run out of time at once.
            withContext(Dispatchers.Default) {
                answers.feeds = graph.db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source WHERE deletedAt IS NULL") {})
                    .filter { it.kind != SourceKind.NEWSLETTER }.map { it.address.replace("http://", "https://") }.toSet()
                graph.searchDesk.newRun()
                graph.night.run(conditions(graph))
            }
        } finally {
            this.online = true
            net.offline = false
        }
        clock.set("${day}T07:30")
    }

    /** A night, then what I do that morning. */
    suspend fun day(block: suspend Play.() -> Unit) {
        night()
        block()
    }

    /** Nights with nothing opened. */
    suspend fun skip(days: Int, online: Boolean = true) = repeat(days) { night(online) }

    /** Today, looked at for 5 seconds: then its screen says the digest is opened. */
    suspend fun openToday(): TodayState {
        val model = TodayModel(graph)
        val state = loaded(model.state) { !it.loading }
        forward(5)
        state.digest?.let { d -> send(model) { model.on(TodayEvent.Opened(d.id)) } }
        end(model)
        return state
    }

    /** The newest day's digest, read for 60 seconds with every card that is unfolded seen. */
    suspend fun openDigest(): DigestState {
        val day = withContext(Dispatchers.Default) { graph.db.findingQueries().latestDigest().first()?.day } ?: clock.today().toString()
        val model = DigestModel(graph, day)
        loaded(model.state) { !it.loading }
        send(model) { model.on(DigestEvent.Shown) }
        val state = loaded(model.state) { !it.loading }
        model.on(DigestEvent.Saw(state.sections.flatMap { section -> section.rows.map { it.id } }.toSet()))
        forward(60)
        send(model) { model.on(DigestEvent.Left) }
        end(model)
        return state
    }

    suspend fun run(action: Action): Outcome = withContext(Dispatchers.Default) { graph.runner.run(action) }

    /** What the month "2027-01" has cost, in rupees. */
    suspend fun spentInr(month: String): Double = withContext(Dispatchers.Default) {
        graph.db.daoOf(Tables.spend).many(RoomRawQuery("SELECT * FROM spend WHERE deletedAt IS NULL AND month = ?") { it.bindText(1, month) }).sumOf { it.inr }
    }

    /** The daily digests there are, the oldest first. */
    suspend fun dailyDigests(): List<Digest> = withContext(Dispatchers.Default) {
        graph.db.daoOf(Tables.digest).many(RoomRawQuery("SELECT * FROM digest WHERE kind = 'DAILY' AND deletedAt IS NULL ORDER BY day") {})
    }

    fun close() {
        endModels()
        graph.db.close()
    }

    private suspend fun <T> loaded(state: StateFlow<T>, ready: (T) -> Boolean): T = withContext(Dispatchers.Default) { withTimeout(30_000) { state.first(ready) } }

    /** Sends an event and waits for the work it started, not for what the model watches all the time. */
    private suspend fun send(model: ViewModel, event: () -> Unit) {
        val scope = checkNotNull(model.viewModelScope.coroutineContext[Job])
        val before = scope.children.toSet()
        event()
        (scope.children.toSet() - before).forEach { it.join() }
    }

    /** The screen is left for good: its model stops watching, or fourteen days of them would all work at once. */
    private suspend fun end(model: ViewModel) = checkNotNull(model.viewModelScope.coroutineContext[Job]).cancelAndJoin()

    private fun forward(seconds: Long) = clock.set(Instant.ofEpochMilli(clock.now() + seconds * 1000).atZone(clock.zone()).toLocalDateTime().toString())

    private companion object { val NIGHT: LocalTime = LocalTime.of(5, 0) }
}
