package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Urls
import dev.oneapp.data.Store

/**
 * Opening, saving and dismissing findings, and clearing old digests (D4, L1). Build of a digest is not here: another package writes it.
 * Opening is quiet: it is counted, not logged. Saving and dismissing are logged, and their signals go back with an undo.
 */
class FindingActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.OpenFinding -> open(action, ctx)
        is Action.DismissFinding -> dismiss(action, ctx)
        is Action.SaveFinding -> save(action, ctx)
        is Action.ClearDigests -> clear(action, ctx)
        else -> null
    }

    private suspend fun open(a: Action.OpenFinding, ctx: Ctx): Outcome {
        ctx.store.quiet {
            val f = get(Tables.finding, a.findingId) ?: throw CantDo("That finding is gone.")
            put(Tables.finding, f.copy(openedAt = f.openedAt ?: now, state = if (f.state == FindingState.NEW) FindingState.READ else f.state))
            // Having opened it now means it was not "left closed" any more.
            many(Tables.signal, "SELECT * FROM signal WHERE itemKind = ? AND itemId = ? AND kind = ? AND deletedAt IS NULL",
                Kind.FINDING.name, a.findingId, SignalKind.LEFT_CLOSED.name).forEach { bin(Tables.signal, it) }
            signal(SignalKind.OPENED, Kind.FINDING to a.findingId, topicId = f.topicId, sourceId = sourceOf(a.findingId))
        }
        return Outcome("Opened", null, listOf(a.findingId))
    }

    private suspend fun dismiss(a: Action.DismissFinding, ctx: Ctx): Outcome {
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val f = get(Tables.finding, a.findingId) ?: throw CantDo("That finding is gone.")
            did = "Dismissed a finding"; about = Kind.FINDING to a.findingId
            put(Tables.finding, f.copy(state = FindingState.DISMISSED))
            signal(SignalKind.DISMISSED, Kind.FINDING to a.findingId, topicId = f.topicId, sourceId = sourceOf(a.findingId))
        }
        return Outcome("Dismissed", log, listOf(a.findingId))
    }

    private suspend fun save(a: Action.SaveFinding, ctx: Ctx): Outcome {
        val noteId = Ids.from("saved|${a.findingId}")
        var twice = false
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val f = get(Tables.finding, a.findingId) ?: throw CantDo("That finding is gone.")
            // Saved before, also when the note is in the bin since: nothing is made again.
            if (any(Tables.note, noteId) != null) { twice = true; return@write }
            did = "Saved a finding as a note"; about = Kind.NOTE to noteId
            val projects = many(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = ? AND state = ? AND toKind = ? AND deletedAt IS NULL",
                a.findingId, LinkRole.HELPS.name, LinkState.ACTIVE.name, Kind.PROJECT.name).map { it.toId }
            put(Tables.note, Note(id = noteId, text = listOfNotNull(f.what, f.url).joinToString("\n\n"), title = f.title, origin = NoteOrigin.FINDING,
                filing = if (projects.isEmpty()) Filing.WAITING else Filing.BY_ME, createdAt = now, updatedAt = now))
            projects.forEach { projectId ->
                link(Kind.NOTE to noteId, Kind.PROJECT to projectId, LinkRole.IN, ctx.by)
                workedOn(projectId)
            }
            f.url?.let { url ->
                val pageId = Ids.from("page|" + Urls.canonical(url))
                if (any(Tables.page, pageId) == null) put(Tables.page, Page(id = pageId, url = url, canonicalUrl = Urls.canonical(url)))
                link(Kind.NOTE to noteId, Kind.PAGE to pageId, LinkRole.HAS_PAGE, ctx.by)
            }
            signal(SignalKind.SAVED, Kind.FINDING to a.findingId, topicId = f.topicId, sourceId = sourceOf(a.findingId))
        }
        return if (twice) Outcome("Already saved", null, listOf(noteId)) else Outcome("Saved", log, listOf(noteId))
    }

    private suspend fun clear(a: Action.ClearDigests, ctx: Ctx): Outcome {
        var line = "Nothing to clear"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            // Digests are ISO dates, so comparing the text compares the days. The day given is not cleared.
            val old = many(Tables.digest, "SELECT * FROM digest WHERE day < ? AND deletedAt IS NULL", a.before)
            if (old.isEmpty()) return@write
            line = "Cleared ${old.size} old ${if (old.size == 1) "digest" else "digests"}"
            did = line
            old.forEach { bin(Tables.digest, it) }
        }
        return Outcome(line, log)
    }

    /** The source of the finding's main article, for the signals. Null when it has none. */
    private suspend fun Store.Tx.sourceOf(findingId: String): String? =
        many(Tables.findingSource, "SELECT * FROM finding_source WHERE findingId = ? AND role = ? AND deletedAt IS NULL ORDER BY position LIMIT 1",
            findingId, SourceRole.MAIN.name).firstOrNull()?.sourceId
}
