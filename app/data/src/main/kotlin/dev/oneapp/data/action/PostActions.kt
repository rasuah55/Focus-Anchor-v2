package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.posts.Places
import dev.oneapp.data.Store
import dev.oneapp.data.work.MadeIdeas

/**
 * The actions of areas/posts.md (A1, A2). SuggestPosts hands the work to [maker], which writes the ideas and their log itself.
 * NoteActions is the example for the rest.
 */
class PostActions(private val maker: suspend (about: String?, by: By) -> MadeIdeas = { _, _ -> MadeIdeas(emptyList(), null) }) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.SuggestPosts -> suggest(action, ctx)
        is Action.SetPostIdea -> setIdea(action, ctx)
        is Action.SetPostPlace -> setPlace(action, ctx)
        else -> null
    }

    private suspend fun suggest(a: Action.SuggestPosts, ctx: Ctx): Outcome {
        seedPlaces(ctx.store)
        val made = maker(a.about, ctx.by)
        val ids = made.ids + made.open
        val line = when {
            ids.size == 1 -> "Came up with 1 idea for posts"
            ids.isNotEmpty() -> "Came up with ${ids.size} ideas for posts"
            a.about != null -> "Nothing on ${a.about} to build an idea on yet."
            else -> "Nothing new worth posting about this week."
        }
        return Outcome(line, logId = made.logId, ids = ids)
    }

    private suspend fun setIdea(a: Action.SetPostIdea, ctx: Ctx): Outcome {
        val line = IDEA_LINES.getValue(a.state)
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val idea = get(Tables.postIdea, a.ideaId) ?: throw CantDo("That idea is gone.")
            if (idea.state == a.state) return@write
            did = line; about = Kind.POST_IDEA to idea.id
            when (a.state) {
                PostIdeaState.KEPT -> put(Tables.postIdea, idea.copy(state = a.state, decidedAt = now, noteId = keepNote(idea, ctx.by)))
                PostIdeaState.USED, PostIdeaState.TURNED_DOWN -> put(Tables.postIdea, idea.copy(state = a.state, decidedAt = now))
                PostIdeaState.FADED, PostIdeaState.NEW -> put(Tables.postIdea, idea.copy(state = a.state))
            }
        }
        return Outcome(line, log, listOf(a.ideaId))
    }

    /** The note of a kept idea: one per idea, the same one again when it comes back after an undo. */
    private suspend fun Store.Tx.keepNote(idea: PostIdea, by: By): String {
        val id = Ids.from("postnote|${idea.id}")
        val old = any(Tables.note, id)
        if (old == null) {
            val fits = idea.fits.mapNotNull { fit -> any(Tables.postPlace, fit.placeId)?.let { fit to it } }
                .map { (fit, place) -> "${place.name} ${place.format} · ${fit.shape}" + if (fit.angle.isBlank()) "" else ": ${fit.angle}" }
            val text = (listOf(idea.point, idea.whyNow) + fits).joinToString("\n")
            put(Tables.note, Note(id = id, text = text, origin = NoteOrigin.POST_IDEA, filing = Filing.BY_ME, createdAt = now, updatedAt = now))
        } else if (old.deletedAt != null) {
            unbin(Tables.note, old)
        }
        link(Kind.NOTE to id, Kind.POST_IDEA to idea.id, LinkRole.MADE_FROM, by)
        return id
    }

    private suspend fun setPlace(a: Action.SetPostPlace, ctx: Ctx): Outcome {
        val name = clean(a.name)
        val format = clean(a.format)
        if (name.isEmpty() || format.isEmpty()) throw CantDo("Give it a name and a format.")
        val account = a.account?.let(::clean)?.takeIf { it.isNotEmpty() }
        val subjects = a.subjects.map { it.trim() }.filter { it.isNotEmpty() }
        val id = a.placeId ?: Ids.new()
        val startingFor = Places.STARTING.firstOrNull { it.format == format }
        val line = if (a.placeId == null) "Added a place for posts" else "Changed a place for posts"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val old = a.placeId?.let { get(Tables.postPlace, it) ?: throw CantDo("That place is gone.") }
            did = line; about = Kind.POST_PLACE to id
            val shape = when {
                a.shape.isNotBlank() -> a.shape.trim()
                old != null -> old.shape
                else -> startingFor?.shape ?: ""
            }
            val needs = if (old != null && old.format == format) old.needs else startingFor?.needs ?: listOf("opinion", "story")
            val position = if (old != null) old.position else newPosition()
            val place = PostPlace(id, name, format, account, subjects, shape, needs, position, a.on)
            put(Tables.postPlace, place)
        }
        return Outcome(line, log, listOf(id))
    }

    /** Before LinkedIn: LinkedIn and the places after it move one down. Without LinkedIn, at the end. */
    private suspend fun Store.Tx.newPosition(): Int {
        val all = many(Tables.postPlace, "SELECT * FROM post_place")
        val linkedIn = all.firstOrNull { it.id == LINKEDIN && it.deletedAt == null } ?: return (all.maxOfOrNull { it.position } ?: -1) + 1
        for (p in all) if (p.position >= linkedIn.position) put(Tables.postPlace, p.copy(position = p.position + 1))
        return linkedIn.position
    }

    private companion object {
        const val LINKEDIN = "place-linkedin"
        val IDEA_LINES = mapOf(
            PostIdeaState.KEPT to "Kept an idea for a post", PostIdeaState.USED to "Marked as used",
            PostIdeaState.TURNED_DOWN to "Turned down an idea", PostIdeaState.FADED to "Faded an idea", PostIdeaState.NEW to "Brought an idea back",
        )
    }
}

/** Trimmed and cut to 40 letters: how names, formats and accounts are kept. */
private fun clean(text: String): String = text.trim().take(40).trim()

/**
 * The usual places, once: only when there is no place row at all, binned ones counted, so a place I removed stays removed.
 * Writes one line the app can't take back.
 */
suspend fun seedPlaces(store: Store) {
    store.write(By.APP, Action.SuggestPosts()) {
        if (many(Tables.postPlace, "SELECT * FROM post_place LIMIT 1").isNotEmpty()) return@write
        undo = Undo.NEVER
        did = "Added the usual places for posts"
        Places.STARTING.forEach { put(Tables.postPlace, it) }
    }
}
