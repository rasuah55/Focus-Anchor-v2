package dev.oneapp.app.ui

import android.content.Context
import android.content.Intent
import dev.oneapp.app.MainActivity
import dev.oneapp.core.model.Kind
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** How a screen moves on: go opens a route, back goes one step up (after deleting what the screen showed, for example). */
class Nav(val go: (Route) -> Unit, val back: () -> Unit)

/** Where I am and how I got here. A place starts afresh; anything else goes on top. */
data class Trail(val routes: List<Route> = listOf(Route.Today)) {
    val here: Route get() = routes.last()

    fun go(route: Route): Trail = when {
        route == here -> this
        Tab.entries.any { it.home == route } -> Trail(listOf(route))
        else -> Trail((routes - route + route).takeLast(LONGEST))
    }

    /** One step up; from another place to Today. null = nowhere left to go, so Back leaves the app. */
    fun back(): Trail? = when {
        routes.size > 1 -> Trail(routes.dropLast(1))
        here != Route.Today -> Trail()
        else -> null
    }

    fun toText(): String = Json.encodeToString(ALL, routes)

    companion object {
        private const val LONGEST = 12
        private val ALL = ListSerializer(Route.serializer())
        fun of(text: String): Trail = runCatching { Trail(Json.decodeFromString(ALL, text)) }.getOrDefault(Trail())
    }
}

fun Route.toText(): String = Json.encodeToString(Route.serializer(), this)

/** The thing a screen shows, if it shows one. What I type into the box there belongs to it. */
fun Route.thing(): Pair<Kind, String>? = when (this) {
    is Route.ProjectOf -> Kind.PROJECT to id
    is Route.GoalOf -> Kind.GOAL to id
    is Route.TopicOf -> Kind.TOPIC to id
    is Route.Findings -> Kind.TOPIC to topicId
    is Route.SourceOf -> Kind.SOURCE to id
    is Route.NoteOf -> Kind.NOTE to id
    is Route.Study -> Kind.STUDY_SUBJECT to subjectId
    is Route.OneThing -> kind to id
    else -> null
}

/** The screen of a thing: its own, or the single card. A search result, a line in the log and a notification all open this. */
fun routeTo(kind: Kind, id: String): Route = when (kind) {
    Kind.PROJECT -> Route.ProjectOf(id)
    Kind.GOAL -> Route.GoalOf(id)
    Kind.TOPIC -> Route.TopicOf(id)
    Kind.SOURCE -> Route.SourceOf(id)
    Kind.NOTE -> Route.NoteOf(id)
    Kind.STUDY_SUBJECT -> Route.Study(id)
    Kind.DIGEST -> Route.DigestOf(id)
    else -> Route.OneThing(kind, id)
}

private const val ROUTE = "route"

/** Opens the app at a route: for notifications and the share sheet. The identifier keeps two of these apart in a PendingIntent. */
fun openIntent(context: Context, route: Route): Intent = Intent(context, MainActivity::class.java)
    .setIdentifier(route.toText()).putExtra(ROUTE, route.toText())
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** The route an intent asks for. Anything that isn't one of ours is ignored. */
fun Intent.route(): Route? = getStringExtra(ROUTE)?.let { runCatching { Json.decodeFromString(Route.serializer(), it) }.getOrNull() }
