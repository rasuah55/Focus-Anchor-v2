package dev.oneapp.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.TextView
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.notify.tapped
import dev.oneapp.app.phone.DayShown
import dev.oneapp.app.phone.DayWidget
import dev.oneapp.app.phone.DayWidgetFollow
import dev.oneapp.app.phone.dayShown
import dev.oneapp.app.phone.dayViews
import dev.oneapp.app.phone.drawDayWidget
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.route
import dev.oneapp.app.work.AlarmCalls
import dev.oneapp.app.work.Moment
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.today
import dev.oneapp.data.Store
import java.io.File
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DayWidgetTest {
    private val app = ApplicationProvider.getApplicationContext<OneApp>()
    private val clock = TestClock("2027-01-04T09:00")
    private val graph = testGraph(clock)
    private val component = ComponentName(app, DayWidget::class.java)

    @After fun close() {
        graph.dayWidget.stop()
        graph.db.close()
    }

    private fun place() {
        val manager = AppWidgetManager.getInstance(app)
        shadowOf(manager).setAllowedToBindAppWidgets(true)
        assertTrue(manager.bindAppWidgetIdIfAllowed(7, component))
    }

    private suspend fun task(text: String, doOn: String = "2027-01-04", projectId: String? = null): String {
        clock.forward(minutes = 1)      // each is older than the next one
        return graph.runner.run(Action.AddTask(text, projectId = projectId, doOn = doOn)).ids.single()
    }

    private suspend fun titles() = dayShown(graph).tasks.map { it.text }

    private suspend fun change(block: suspend Store.Tx.() -> Unit) = graph.store.write(By.ME, Action.CheckNow()) {
        block()
        did = "Changed for the test"
    }

    private suspend fun finding(id: String, title: String, topicId: String? = null) = graph.store.quiet {
        put(Tables.finding, Finding(id, FindingKind.entries.first(), title, "What happened.", topicId = topicId, foundAt = clock.now()))
    }

    private suspend fun digest(day: String, vararg ids: String) = graph.store.quiet {
        val entries = ids.map { DigestEntry(Kind.FINDING, it, Form.FULL, "A line about $it") }
        val own = DigestPart("today", "Your day", listOf(DigestEntry(Kind.TASK, "t", Form.ONE_LINE, "Due today: x")))
        put(Tables.digest, Digest(day, DigestKind.DAILY, day, clock.now(), standing = "Nothing urgent.", parts = listOf(own, DigestPart("top", "Most important", entries))))
    }

    private fun shown(shown: DayShown, small: Boolean = false): View = dayViews(app, shown, small).apply(app, FrameLayout(app))
    private fun View.text(id: Int) = findViewById<TextView>(id).text.toString()
    private fun View.visible(id: Int) = findViewById<View>(id).visibility == View.VISIBLE
    private fun clicked(view: View, id: Int): Intent {
        view.findViewById<View>(id).performClick()
        val activity = shadowOf(app).nextStartedActivity
        return activity ?: shadowOf(app).broadcastIntents.last()
    }

    @Test fun aTickFinishesTheTaskAndTheNextOneMovesUp() = runTest {
        val first = task("Order the paper")
        task("Call the printer")
        task("Sort the photos")
        task("Buy stamps")
        assertEquals(listOf("Order the paper", "Call the printer", "Sort the photos"), titles())

        val view = shown(dayShown(graph))
        assertEquals("Done: Order the paper", view.findViewById<CheckBox>(R.id.tick1).contentDescription)
        tapped(graph, clicked(view, R.id.tick1))

        assertEquals(TaskState.DONE, graph.store.get(Tables.task, first)!!.state)
        val entry = graph.db.daoOf(Tables.log).many(RoomRawQuery("SELECT * FROM log ORDER BY rev DESC LIMIT 1")).single()
        assertEquals(By.ME, entry.by)
        assertEquals(Undo.CAN, entry.undo)
        assertEquals(listOf("Call the printer", "Sort the photos", "Buy stamps"), titles())
        dayViews(app, dayShown(graph), small = false).reapply(app, view)
        assertEquals("Call the printer", view.text(R.id.task1))
        assertFalse(view.findViewById<CheckBox>(R.id.tick1).isChecked)

        graph.runner.run(Action.UndoEntry(entry.id))
        assertEquals(listOf("Order the paper", "Call the printer", "Sort the photos"), titles())
    }

    @Test fun aTaskFromASensitiveProjectIsNotThere() = runTest {
        val project = graph.runner.run(Action.AddProject("Health")).ids.single()
        task("See the doctor", projectId = project)
        task("Buy stamps")
        assertTrue("See the doctor" in titles())

        graph.runner.run(Action.TagSensitive(Kind.PROJECT, project, true))
        assertEquals(listOf("Buy stamps"), titles())
    }

    @Test fun afterMidnightTheNewDaysTasksAreThere() = runTest {
        task("Tomorrow's thing", doOn = "2027-01-06")
        clock.set("2027-01-05T23:59")
        digest("2027-01-05", "a")
        finding("a", "Yesterday's news")
        assertEquals("Yesterday's news", dayShown(graph).headline?.title)
        graph.runner.run(Action.AddTask("Planned for the fifth", doOn = "2027-01-05"))
        assertEquals(listOf("Planned for the fifth"), titles())

        clock.set("2027-01-06T00:01")
        // What was left over is the next step now, and leads as it does in "Your day".
        assertEquals(listOf("Planned for the fifth", "Tomorrow's thing"), titles())
        assertNull(dayShown(graph).headline)
    }

    @Test fun everyAlarmCanDrawIt() = runTest {
        val calls = AlarmCalls()
        var drawn = 0
        calls.onEvery("widget") { drawn++ }
        calls.on(Moment.NIGHT) { }
        Moment.entries.forEach { calls.ring(it, emptyList()) }
        assertEquals(Moment.entries.size, drawn)
    }

    @Test fun withNoWidgetPlacedNothingIsWorkedOut() = runTest {
        graph.db.close()        // any query would now fail
        drawDayWidget(graph)
        graph.dayWidget.follow()
        assertFalse(graph.dayWidget.following)
    }

    @Test fun aPlacedOneIsDrawnOnAChangeAtMostOnceASecond() {
        place()
        val drawn = Channel<Unit>(Channel.UNLIMITED)
        val next = Channel<Unit>(Channel.UNLIMITED)
        val follow = DayWidgetFollow(graph) {
            drawn.send(Unit)
            next.receive()
        }
        follow.follow()
        assertTrue(follow.following)
        runBlocking {
            withTimeout(20_000) {
                task("One")
                drawn.receive()
                task("Two")
                task("Three")
                assertTrue(drawn.tryReceive().isFailure)        // the second is not over
                next.send(Unit)
                drawn.receive()
                next.send(Unit)
                // Both changes are in that one drawing: nothing else is waiting.
                task("Four")
                drawn.receive()
                assertTrue(drawn.tryReceive().isFailure)
            }
        }
        follow.stop()
        assertFalse(follow.following)
    }

    @Test fun whatItSaysWithoutTasksAndWhereTheTapsLead() = runTest {
        val empty = shown(dayShown(graph))
        assertEquals("Add a note", empty.text(R.id.add))
        assertEquals("Nothing planned for today.", empty.text(R.id.none))
        assertTrue(empty.visible(R.id.none))
        assertFalse(empty.visible(R.id.row1))
        assertFalse(empty.visible(R.id.headline))
        val add = clicked(empty, R.id.add)
        assertEquals(ShareActivity.NEW_NOTE, add.action)
        assertEquals(ShareActivity::class.java.name, add.component?.className)

        val id = task("Order the paper")
        finding("a", "Paper got cheaper")
        digest(clock.today().toString(), "a")
        val view = shown(dayShown(graph))
        assertFalse(view.visible(R.id.none))
        assertEquals("Order the paper", view.text(R.id.task1))
        assertEquals("Paper got cheaper", view.text(R.id.headline))
        assertEquals(Route.OneThing(Kind.TASK, id), clicked(view, R.id.task1).route())
        assertEquals(Route.OneThing(Kind.FINDING, "a"), clicked(view, R.id.headline).route())
    }

    @Test fun theSmallestSizeIsTheBarAlone() = runTest {
        task("Order the paper")
        val view = shown(dayShown(graph), small = true)
        assertTrue(view.visible(R.id.add))
        listOf(R.id.row1, R.id.row2, R.id.row3, R.id.none, R.id.headline).forEach { assertFalse(view.visible(it)) }
    }

    @Test fun aSensitiveOrDismissedHeadlineIsPassedOver() = runTest {
        change {
            put(Tables.topic, Topic("secret", TopicKind.entries.first(), "Health", "my health", sensitive = true, stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
        }
        finding("a", "About my health", topicId = "secret")
        finding("b", "Dismissed news")
        finding("c", "Plain news")
        change { put(Tables.finding, graph.store.get(Tables.finding, "b")!!.copy(state = FindingState.DISMISSED)) }
        digest("2027-01-04", "a", "b", "c")
        assertEquals("Plain news", dayShown(graph).headline?.title)
    }

    @Test fun onlyTheSystemReachesIt() {
        val info = app.packageManager.getReceiverInfo(component, android.content.pm.PackageManager.GET_META_DATA)
        assertFalse(info.exported)
        assertEquals(R.xml.day_widget, info.metaData.getInt(AppWidgetManager.META_DATA_APPWIDGET_PROVIDER))
    }

    private fun picture(name: String, shown: DayShown, small: Boolean, night: Boolean, scale: Float) {
        RuntimeEnvironment.setQualifiers(if (night) "+night" else "+notnight")
        RuntimeEnvironment.setFontScale(scale)
        val view = shown(shown, small)
        fun dp(value: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), app.resources.displayMetrics).toInt()
        // The two sizes as the home screen would give them: 4 x 1 and 4 x 3 cells.
        val width = dp(320)
        val height = dp(if (small) 56 else 280)
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/shots/$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue((view as ViewGroup).childCount > 0)
    }

    @Test fun pictures() = runTest {
        val none = dayShown(graph)
        task("Order the paper for the photo book before the shop closes")
        task("Call the printer")
        task("Sort the photos")
        finding("a", "A new small model reads handwriting on the phone, without a connection")
        digest(clock.today().toString(), "a")
        val full = dayShown(graph)
        for (night in listOf(false, true)) {
            val tone = if (night) "dark" else "light"
            picture("widget-$tone", full, small = false, night = night, scale = 1f)
            picture("widget-bar-$tone", full, small = true, night = night, scale = 1f)
            picture("widget-empty-$tone", none, small = false, night = night, scale = 1f)
            picture("widget-200-$tone", full, small = false, night = night, scale = 2f)
        }
        picture("widget-bar-200", full, small = true, night = false, scale = 2f)
    }
}
