package dev.oneapp.app.ui.firststart

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.phone.Step
import dev.oneapp.app.phone.makerIntents
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look

/**
 * One question per page; the words and buttons are in FirstStartModel.page. Holds no logic: the permission, battery and folder
 * launchers are the only things it does, and it reports each answer to the model. A page whose button opens a place hands over to it with go.
 */
@Composable fun FirstStartScreen(state: FirstStartState, on: (FirstStartEvent) -> Unit, go: (Route) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { on(FirstStartEvent.Shown) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> on(FirstStartEvent.Answer(Step.NOTIFY, granted)) }
    val battery = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val ignoring = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        on(FirstStartEvent.Answer(Step.BATTERY, ignoring))
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        on(FirstStartEvent.Folder(uri?.toString()))
    }

    val page = state.page ?: return
    // Words above, buttons at the bottom; at large text the whole page scrolls, so nothing overlaps.
    BoxWithConstraints(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.padding(top = Look.space.xxl * 3), verticalArrangement = Arrangement.spacedBy(Look.space.l)) {
                Text(page.title, Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
                page.without?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
            }
            Column(Modifier.fillMaxWidth().padding(top = Look.space.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
                val secondButton: @Composable () -> Unit = {
                    page.second?.let { second ->
                        PlainButton(second, {
                            if (page.step == Step.WHAT) go(Route.Restore) else on(FirstStartEvent.Answer(page.step, true))
                        })
                    }
                }
                if (page.step == Step.WHAT) secondButton()
                MainButton(page.primary, {
                    when (page.step) {
                        Step.WHAT -> on(FirstStartEvent.Answer(Step.WHAT, true))
                        Step.NOTIFY -> if (Build.VERSION.SDK_INT < 33) on(FirstStartEvent.Answer(Step.NOTIFY, true)) else notify.launch(Manifest.permission.POST_NOTIFICATIONS)
                        Step.BATTERY -> try {
                            battery.launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                        } catch (e: ActivityNotFoundException) { on(FirstStartEvent.Answer(Step.BATTERY, false)) }
                        Step.MAKER -> openMakerSettings(context, on)
                        Step.FOLDER -> folder.launch(null)
                        Step.NOTES -> { on(FirstStartEvent.Opened(Step.NOTES)); go(Route.Import) }
                        // Following is one of the places: there is no coming back from it, so going there answers the page.
                        Step.FOLLOW -> { on(FirstStartEvent.Answer(Step.FOLLOW, true)); go(Route.Following) }
                    }
                })
                if (page.step != Step.WHAT) secondButton()
                if (page.skippable) PlainButton("Skip", { on(FirstStartEvent.Answer(page.step, false)) })
            }
        }
    }
}

/** The first intent of the maker's page that opens is used; the app's own settings page is the last of them. Nothing opens: skipped. */
private fun openMakerSettings(context: android.content.Context, on: (FirstStartEvent) -> Unit) {
    val opened = makerIntents(Build.MANUFACTURER.lowercase(), context.packageName).any { intent ->
        try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }
    }
    if (!opened) on(FirstStartEvent.Answer(Step.MAKER, false))
}
