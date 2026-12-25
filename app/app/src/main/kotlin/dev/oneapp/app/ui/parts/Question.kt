package dev.oneapp.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.AskKind

/**
 * One sentence, one reason, two buttons; the first one is filled in accent, the others are plain.
 * third is only for a task that keeps slipping. At most one on a screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Question(
    text: String, why: String?, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit,
    third: String? = null, onThird: () -> Unit = {}, yesFilled: Boolean = true, modifier: Modifier = Modifier,
) {
    Column(
        modifier.testTag("question").fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l),
        verticalArrangement = Arrangement.spacedBy(Look.space.s),
    ) {
        Text(text, style = Look.type.title, color = Look.colors.ink)
        if (why != null) Text(why, style = Look.type.caption, color = Look.colors.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            // yesFilled = false while a timer runs above it: the screen then has no filled button of its own.
            if (yesFilled) MainButton(yes, onYes) else PlainButton(yes, onYes)
            PlainButton(no, onNo)
            if (third != null) PlainButton(third, onThird)
        }
    }
}

/** The buttons of a question (S1.5): yes, no, and a third one only for a task that keeps slipping. */
data class Answers(val yes: String, val no: String, val third: String? = null)

/** The two answers to a suggested link, also where several are listed. */
val LINK_ANSWERS = Answers("Link", "Not this")

fun answersFor(ask: Ask): Answers = when (ask.kind) {
    AskKind.AI_CHECK -> Answers(if ("\"type\":\"delete\"" in ask.action) "Delete" else "Do it", "Leave it")
    AskKind.REPEATED_UNDO -> Answers("No, go on by yourself", "Fine")
    AskKind.LINK -> LINK_ANSWERS
    AskKind.SLIPPING_TASK -> Answers("Make it smaller", "Pick a day", "Let it go")
    AskKind.ADD_TASK -> Answers("Add it", "No")
    AskKind.FROM_NOTE -> Answers("Write it", "No")
    AskKind.START_TOPIC -> Answers("Start", "Not now")
    // Three things are asked as KEEP_TOPIC, and yes runs what was stored: a pause, a changed sentence, or going on with a topic.
    AskKind.KEEP_TOPIC -> when {
        "\"type\":\"pause_topic\"" in ask.action -> Answers("Pause it", "Keep it")
        "\"type\":\"correct_topic\"" in ask.action -> Answers("Change it", "Keep it")
        else -> Answers("Keep following", "Let it end")
    }
    AskKind.FOLLOW_SOURCE -> Answers("Follow it", "No")
    AskKind.SPLIT_PROJECT -> Answers("Split it", "Keep it together")
    AskKind.SLEEP_PROJECT -> Answers("Put to sleep", "Keep awake")
    AskKind.TASTE -> Answers(if (ask.title.startsWith("Show less")) "Show less" else "Show more", "Leave it")
    AskKind.PROFILE -> Answers("Add it", "No")
}
