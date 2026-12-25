package dev.oneapp.app.ui

import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.status.settingsGroup
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Where

/** Where a tap on a thing that is opened as one thing leads. */
internal sealed interface Stands {
    /** It has a card of its own. */
    data object Card : Stands
    data object Gone : Stands
    /** The page it stands on. */
    data class On(val route: Route) : Stands
    /** A saved page: itself when it is a newsletter's issue, else what has it. */
    data class Issue(val otherwise: Route) : Stands
    /** A place for posts: it is under Notes, "Ideas for posts". */
    data object Places : Stands
}

/** What a thing stands on: a milestone its goal, a study card its subject, a time entry its project. No tap ends on an empty page. */
internal suspend fun standsOn(graph: AppGraph, kind: Kind, id: String): Stands {
    suspend fun <T : KeptRow> then(table: Table<T>, on: suspend (T) -> Stands): Stands = graph.store.get(table, id)?.let { on(it) } ?: Stands.Gone
    suspend fun own(stands: Stands) = if (graph.store.get(Tables.of(kind), id) == null) Stands.Gone else stands
    return when (kind) {
        Kind.PROJECT, Kind.GOAL, Kind.TOPIC, Kind.SOURCE, Kind.NOTE, Kind.STUDY_SUBJECT, Kind.DIGEST -> own(Stands.On(routeTo(kind, id)))
        Kind.DECISION, Kind.TASK, Kind.FINDING, Kind.POST_IDEA, Kind.CHAT_TURN -> own(Stands.Card)
        Kind.PHOTO -> then(Tables.photo) { standsOn(graph, Kind.NOTE, it.noteId) }
        Kind.TIME_ENTRY -> then(Tables.timeEntry) { standsOn(graph, Kind.PROJECT, it.projectId) }
        Kind.MILESTONE -> then(Tables.milestone) { standsOn(graph, Kind.GOAL, it.goalId) }
        Kind.STUDY_CARD -> then(Tables.studyCard) { standsOn(graph, Kind.STUDY_SUBJECT, it.subjectId) }
        // A habit under a goal is on the goal's page; every habit is on Projects.
        Kind.HABIT -> own(Stands.On(linked(graph, "fromId = ? AND role = 'UNDER'", id).firstOrNull { it.toKind == Kind.GOAL }?.let { Route.GoalOf(it.toId) } ?: Route.Projects))
        Kind.PAGE -> own(Stands.Issue(holder(graph, id)))
        Kind.TIMER -> Stands.On(timerOpens(graph, id))
        Kind.POST_PLACE -> own(Stands.Places)
        Kind.PROFILE_FACT -> own(Stands.On(Route.Profile))
        // A question stands on what it is about, else in the project it waits in, else on Today.
        Kind.ASK -> then(Tables.ask) { ask ->
            val about = ask.aboutKind
            val aboutId = ask.aboutId
            val project = ask.heldBy
            when {
                about != null && aboutId != null && about != Kind.ASK ->
                    if (graph.store.get(Tables.of(about), aboutId) == null) Stands.Gone else Stands.On(routeTo(about, aboutId))
                project != null -> standsOn(graph, Kind.PROJECT, project)
                else -> Stands.On(Route.Today)
            }
        }
        // A setting that was never changed has no row, and is not deleted.
        Kind.SETTING -> Stands.On(if (Settings.all.any { it.key == id && it.where == Where.FINE }) Route.FineTuning else Route.LogStatus(settingsGroup(id)))
        Kind.LOG -> Stands.On(Route.LogStatus())
    }
}

/** The note or finding a saved page belongs to; Today when nothing has it. */
private suspend fun holder(graph: AppGraph, pageId: String): Route =
    linked(graph, "toId = ? AND role = 'HAS_PAGE'", pageId).firstOrNull { graph.store.get(Tables.of(it.fromKind), it.fromId) != null }
        ?.let { routeTo(it.fromKind, it.fromId) } ?: Route.Today

private suspend fun linked(graph: AppGraph, which: String, id: String): List<Link> =
    graph.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE $which AND state = 'ACTIVE' AND deletedAt IS NULL ORDER BY id") { it.bindText(1, id) })
