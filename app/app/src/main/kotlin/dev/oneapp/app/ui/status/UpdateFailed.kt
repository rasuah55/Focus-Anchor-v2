package dev.oneapp.app.ui.status

import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.AppClock
import dev.oneapp.core.model.Status
import dev.oneapp.core.report.ReportFacts
import dev.oneapp.core.report.report
import java.io.File
import java.io.RandomAccessFile

/** report = the text of "Make a report" once it has been made. */
data class UpdateFailedState(val report: String? = null)

sealed interface UpdateFailedEvent {
    data object TryAgain : UpdateFailedEvent
    data object MakeReport : UpdateFailedEvent
    data object Copy : UpdateFailedEvent
    data object Share : UpdateFailedEvent
}

/** The one screen there is while an update doesn't work (B3.2). It reads nothing from the database. */
@Composable fun UpdateFailed(state: UpdateFailedState, on: (UpdateFailedEvent) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = Look.space.side, vertical = Look.space.xl),
        verticalArrangement = Arrangement.spacedBy(Look.space.l),
    ) {
        Text("The update didn't work, so I've gone back. Nothing was lost.", style = Look.type.title, color = Look.colors.ink)
        MainButton("Try again", { on(UpdateFailedEvent.TryAgain) })
        val report = state.report
        if (report == null) PlainButton("Make a report", { on(UpdateFailedEvent.MakeReport) }) else {
            PlainButton("Copy", { on(UpdateFailedEvent.Copy) })
            PlainButton("Share", { on(UpdateFailedEvent.Share) })
            Text(report, style = Look.type.body, color = Look.colors.ink)
        }
    }
}

/** The report without a database: the phone, the version, and the fault the failed start left in the crash file. */
fun updateReport(context: Context, clock: AppClock): String {
    val app = context.packageManager.getPackageInfo(context.packageName, 0)
    // Two lines, the class and the place (CrashFile).
    val crash = runCatching { File(context.noBackupFilesDir, "crash").readLines() }.getOrDefault(emptyList())
    val fault = if (crash.size >= 2) listOf(Status(id = "fault:${crash[1]}", ok = false, at = clock.now(), detail = crash[0], fails = 1)) else emptyList()
    return report(ReportFacts(madeAt = clock.now(), appVersion = app.versionName.orEmpty(), appCode = app.longVersionCode.toInt(),
        dataVersion = dataVersion(context.getDatabasePath("one.db")), phone = "${Build.MANUFACTURER} ${Build.MODEL}", android = Build.VERSION.RELEASE,
        model = null, statuses = fault), clock.zone())
}

/** SQLite keeps the data's version at byte 60 of the file; 0 when there is no file to read. */
private fun dataVersion(database: File): Int = runCatching { RandomAccessFile(database, "r").use { it.seek(60); it.readInt() } }.getOrDefault(0)
