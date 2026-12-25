package dev.oneapp.app.ui.parts

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** What "Put it in my calendar" hands to the calendar's own new-event window. sensitive = it asks first, as passing on does. */
data class CalendarEvent(
    val title: String, val begin: Long, val end: Long, val allDay: Boolean, val place: String? = null, val link: String? = null,
    val sensitive: Boolean = false,
)

/** The line that offers it, on every screen. */
const val PUT_IN_CALENDAR = "Put it in my calendar"

/** null without a day. [time] = "HH:mm" in [zone] and an hour long; without it the whole day, which Android counts in UTC. */
fun calendarEvent(
    title: String, day: String?, time: String?, zone: ZoneId, place: String? = null, link: String? = null, sensitive: Boolean = false,
): CalendarEvent? {
    val date = day?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    val at = time?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    val begin = (if (at == null) date.atStartOfDay(ZoneOffset.UTC) else date.atTime(at).atZone(zone)).toInstant().toEpochMilli()
    val end = begin + if (at == null) DAY else HOUR
    return CalendarEvent(title, begin, end, at == null, place, link, sensitive)
}

/** Android's "new event" window, filled in. Nothing is written by us, so no permission. */
fun calendarIntent(event: CalendarEvent?): Intent {
    val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
    if (event == null) return intent
    return intent.putExtra(CalendarContract.Events.TITLE, event.title)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end)
        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, event.allDay)
        .putExtra(CalendarContract.Events.EVENT_LOCATION, event.place)
        .putExtra(CalendarContract.Events.DESCRIPTION, event.link)
}

/** Whether an app on this phone takes a new event; without one the line isn't offered. */
@Composable fun calendarThere(): Boolean {
    val context = LocalContext.current
    return remember { calendarIntent(null).resolveActivity(context.packageManager) != null }
}

private fun open(context: Context, event: CalendarEvent) {
    // The app can have gone since the line was drawn.
    runCatching { context.startActivity(calendarIntent(event)) }
}

/** What a tap on it does: the window at once, or first a yes when the thing is sensitive. done = it is over, either way. */
@Composable fun CalendarOut(event: CalendarEvent, done: () -> Unit) {
    val context = LocalContext.current
    fun go() { done(); open(context, event) }
    if (!event.sensitive) LaunchedEffect(Unit) { go() } else Sheet(done) {
        Question("This is marked sensitive. Put it in your calendar anyway?", why = null, yes = "Put it in", no = "Not now", onYes = ::go, onNo = done)
    }
}

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
