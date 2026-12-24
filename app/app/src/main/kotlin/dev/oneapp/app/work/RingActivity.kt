package dev.oneapp.app.work

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.lifecycleScope
import dev.oneapp.app.OneApp
import dev.oneapp.app.notify.Press
import dev.oneapp.app.notify.Tap
import dev.oneapp.app.notify.Words
import dev.oneapp.app.notify.noticeButton
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.model.*
import kotlinx.coroutines.launch

/** What rings: the timer, its label, and "Time's up" or "Reminder" (null on a sensitive thing). */
data class RingState(val timerId: String, val label: String, val text: String?)

/** Over the lock screen while a countdown or reminder rings. */
class RingActivity : ComponentActivity() {
    private var state by mutableStateOf(RingState("", "", null))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        if ((application as OneApp).updateFailed) return finish()
        read(intent)
        setContent { OneTheme { Ringing(state) { press(it) } } }
        closeWhenStopped()
    }

    // Stop on the notification or on a screen of the app leaves nothing here to press.
    private fun closeWhenStopped() {
        val graph = (application as OneApp).graph
        lifecycleScope.launch {
            graph.store.changed.collect { tables ->
                if (Tables.timer.name !in tables) return@collect
                val timer = graph.store.get(Tables.timer, state.timerId)
                if (timer == null || timer.state == TimerState.DONE) finish()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        val id = intent.getStringExtra(ID) ?: return finish()
        state = RingState(id, intent.getStringExtra(LABEL).orEmpty(), intent.getStringExtra(TEXT))
    }

    // The same way as the notification's buttons.
    private fun press(press: Press) {
        noticeButton(this, Tap(press, state.timerId, "ring:${state.timerId}")).send()
        finish()
    }

    companion object {
        private const val ID = "id"
        private const val LABEL = "label"
        private const val TEXT = "text"

        fun intent(context: Context, state: RingState): Intent = Intent(context, RingActivity::class.java)
            .setIdentifier(state.timerId).putExtra(ID, state.timerId).putExtra(LABEL, state.label).putExtra(TEXT, state.text)
    }
}

@Composable fun Ringing(state: RingState, on: (Press) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = Look.space.side, vertical = Look.space.xxl),
        verticalArrangement = Arrangement.spacedBy(Look.space.l), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(state.label, style = Look.type.display, color = Look.colors.ink, textAlign = TextAlign.Center)
        if (state.text != null) Text(state.text, style = Look.type.reading, color = Look.colors.inkMuted)
        MainButton(Words.STOP, { on(Press.STOP) }, Modifier.fillMaxWidth().padding(top = Look.space.section))
        // A plain button pads only its end; the same before it puts its words in the middle.
        PlainButton(Words.FIVE_MORE, { on(Press.FIVE_MORE) }, Modifier.padding(start = Look.space.m))
    }
}
