package dev.oneapp.app

import android.app.Application
import dev.oneapp.app.ui.note.applyLeftDrafts
import dev.oneapp.app.ui.note.drafts
import dev.oneapp.data.CrashFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** The app's process. Starts nothing that a screen or an alarm doesn't need. */
class OneApp : Application() {
    val graph by lazy { AppGraph(this) }
    private val crash by lazy { CrashFile(File(noBackupFilesDir, "crash")) }

    override fun onCreate() {
        super.onCreate()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            crash.write(e)
            before?.uncaughtException(thread, e)
        }
        // The database is opened only when the last run left a crash or an unsaved text behind.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        if (crash.pending) scope.launch { runCatching { crash.recordPending(graph.status) } }
        if (drafts(this).left().isNotEmpty()) scope.launch { runCatching { applyLeftDrafts(graph) } }
    }
}
