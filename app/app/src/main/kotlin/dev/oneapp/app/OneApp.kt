package dev.oneapp.app

import android.app.Application
import dev.oneapp.app.phone.drawDayWidget
import dev.oneapp.app.phone.lastGoodVersion
import dev.oneapp.app.phone.openSafely
import dev.oneapp.app.ui.following.readMailIfDue
import dev.oneapp.app.ui.note.applyLeftDrafts
import dev.oneapp.app.ui.note.drafts
import dev.oneapp.app.work.FeedsWorker
import dev.oneapp.app.work.nightAlarms
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.core.model.Undo
import dev.oneapp.data.CrashFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The app's process. Starts nothing that a screen or an alarm doesn't need. */
class OneApp : Application() {
    val graph by lazy { AppGraph(this) }
    private val crash by lazy { CrashFile(File(noBackupFilesDir, "crash")) }

    /** True when an update didn't work. Then nothing may touch the database: every service, receiver and worker returns at once. */
    var updateFailed = false
        private set

    override fun onCreate() {
        super.onCreate()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            crash.write(e)
            before?.uncaughtException(thread, e)
        }
        start()
    }

    /** Opens the database, with a copy first after an update (B3.2), and then what a killed run left behind. False when the update didn't work. */
    fun start(): Boolean {
        val app = packageManager.getPackageInfo(packageName, 0)
        val last = lastGoodVersion(this)
        val code = app.longVersionCode.toInt()
        updateFailed = openSafely(this, code) { openOnce() } == null
        if (updateFailed) return false
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        if (last in 1 until code) scope.launch { runCatching { logUpdate(app.versionName.orEmpty()) } }
        if (crash.pending) scope.launch { runCatching { crash.recordPending(graph.status) } }
        if (drafts(this).left().isNotEmpty()) scope.launch { runCatching { applyLeftDrafts(graph) } }
        graph.smallJobs.follow(graph.store.changed, scope)
        graph.smallJobs.kickAll()
        graph.dueWork.register(graph.alarmCalls)
        nightAlarms(graph)
        // "My day" on the home screen (K2.2): drawn with the day's alarms, and on changes while one is placed.
        graph.alarmCalls.onEvery("widget") { drawDayWidget(graph) }
        graph.dayWidget.follow()
        FeedsWorker.schedule(this)
        graph.alarmPlanner.follow(graph.store.changed, scope)
        graph.runningNotes.follow(graph.store.changed, scope)
        graph.oppChecks.follow(graph.store.changed, scope)
        graph.postGuard.follow(graph.store.changed, scope)
        graph.alarmPlanner.planSoon()
        return true
    }

    fun readMail() {
        if (!updateFailed) CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { graph.jobs.job { readMailIfDue(graph) } } }
    }

    /** Opens and closes: any change to the database's shape happens here, while there is a copy to go back to. */
    private fun openOnce() {
        val db = AppGraph.open(this)
        try { db.openHelper.writableDatabase } finally { db.close() }
    }

    private suspend fun logUpdate(version: String) {
        graph.store.write(By.APP, Action.CheckNow()) { did = "Updated to $version"; undo = Undo.NEVER }
    }
}
