package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Urls
import dev.oneapp.data.DigestBook
import dev.oneapp.data.Store

/**
 * Opening, saving and dismissing findings, and clearing old digests (D4, L1). Building a digest is DigestBook's work.
 * Opening is quiet: it is counted, not logged. Saving and dismissing are logged, and their signals go back with an undo.
 */
class FindingActions(private val book: DigestBook? = null) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.OpenFinding -> open(action, ctx)
        is Action.DismissFinding -> dismiss(action, ctx)
        is Action.SaveFinding -> save(action, ctx)
        is Action.ClearDigests -> clear(action, ctx)
        is Action.MoreLikeThis -> moreOrLess(action, action.kind, action.id, up = true, ctx)
        is Action.LessLikeThis -> moreOrLess(action, action.kind, action.id, up = false, ctx)
        is Action.SetTaste -> setTaste(action, ctx)
        is Action.BuildDigest -> buildDigest(action, ctx)
        else -> null
    }

    private suspend fun buildDigest(a: Action.BuildDigest, ctx: Ctx): Outcome {
        val built = (book ?: DigestBook(ctx.store)).build(a.day)
        val line = if (built.brought == 0) "The digest is ready" else "Brought back ${built.brought} ${if (built.brought == 1) "thing" else "things"} I'd skipped"
        return Outcome(line, built.logId)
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
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val f = get(Tables.finding, a.findingId) ?: throw CantDo("That finding is gone.")
            line = "Won't show “${f.title}” again"
            if (f.state == FindingState.DISMISSED) return@write
            did = line; about = Kind.FINDING to a.findingId
            put(Tables.finding, f.copy(state = FindingState.DISMISSED))
            // On an opportunity it is "Not for me", with no question why.
            get(Tables.opportunity, a.findingId)?.takeIf { it.state != OppState.NOT_FOR_ME && it.state != OppState.DONE }?.let {
                put(Tables.opportunity, it.copy(state = OppState.NOT_FOR_ME))
                dropOpenTask(it.id)
            }
            signal(SignalKind.DISMISSED, Kind.FINDING to a.findingId, topicId = f.topicId, sourceId = sourceOf(a.findingId))
        }
        return Outcome(line, log, listOf(a.findingId))
    }

    private suspend fun save(a: Action.SaveFinding, ctx: Ctx): Outcome {
        val noteId = Ids.from("saved|${a.findingId}")
        var twice = false
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val f = get(Tables.finding, a.findingId) ?: throw CantDo("That finding is gone.")
            val old = any(Tables.note, noteId)
            if (old != null && old.deletedAt == null) { twice = true; return@write }
            line = "Saved “${f.title}” as a note"; did = line; about = Kind.NOTE to noteId
            val projects = many(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = ? AND state = ? AND toKind = ? AND deletedAt IS NULL",
                a.findingId, LinkRole.HELPS.name, LinkState.ACTIVE.name, Kind.PROJECT.name).map { it.toId }
            // A saved note that went to the bin since comes back as it was left, with whatever I wrote in it.
            put(Tables.note, old?.copy(deletedAt = null) ?: Note(id = noteId, text = listOfNotNull(f.what, f.url).joinToString("\n\n"), title = f.title,
                origin = NoteOrigin.FINDING, filing = if (projects.isEmpty()) Filing.WAITING else Filing.BY_ME, createdAt = now, updatedAt = now))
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
        return if (twice) Outcome("Already saved", null, listOf(noteId)) else Outcome(line, log, listOf(noteId))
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

    /**
     * More or Less on a finding, a topic or a source. A finding moves the weights of its topic, source and kind one step each, and its topic's rhythm;
     * a topic or a source moves only its own weight. My tap counts at once, so the weights are set by me.
     */
    private suspend fun moreOrLess(a: Action, kind: Kind, id: String, up: Boolean, ctx: Ctx): Outcome {
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val finding = if (kind == Kind.FINDING) get(Tables.finding, id) ?: throw CantDo("That finding is gone.") else null
            val topicId = when (kind) { Kind.FINDING -> finding?.topicId; Kind.TOPIC -> id; else -> null }
            val sourceId = when (kind) { Kind.FINDING -> sourceOf(id); Kind.SOURCE -> id; else -> null }
            if (kind == Kind.TOPIC && get(Tables.topic, id) == null) throw CantDo("That topic is gone.")
            if (kind == Kind.SOURCE && get(Tables.source, id) == null) throw CantDo("That source is gone.")
            if (kind !in setOf(Kind.FINDING, Kind.TOPIC, Kind.SOURCE)) throw CantDo("Only a finding, a topic or a source can be liked or not.")
            val tasteIds = when (kind) {
                Kind.FINDING -> listOfNotNull(topicId?.let { "topic:$it" }, sourceId?.let { "source:$it" }, "kind:${finding!!.kind.name}")
                Kind.TOPIC -> listOf("topic:$id")
                else -> listOf("source:$id")
            }
            line = if (up) "More like this from now on" else "Less of this from now on"
            did = line; about = kind to id
            signal(if (up) SignalKind.MORE else SignalKind.LESS, kind to id, topicId = topicId, sourceId = sourceId)
            for (tasteId in tasteIds) {
                val label = tasteLabel(tasteId) ?: continue
                // A row in the bin was undone: its weight no longer counts.
                val stepped = nextStep(get(Tables.taste, tasteId)?.takeIf { it.deletedAt == null }?.weight ?: 0.0, up)
                writeTaste(tasteId, label, stepped, By.ME)
            }
            if (kind == Kind.FINDING) topicId?.let { stepRhythm(it, up) }
            if (kind == Kind.TOPIC) stepRhythm(id, up)
        }
        return Outcome(line, log, listOf(id))
    }

    /** A taste row set to one of the five steps by me, or handed back to the app. */
    private suspend fun setTaste(a: Action.SetTaste, ctx: Ctx): Outcome {
        val weight = a.weight
        if (weight != null && weight !in TASTE_STEPS) throw CantDo("That isn't one of the five steps.")
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val label = tasteLabel(a.tasteId) ?: throw CantDo("That's gone.")
            line = if (weight == null) "Let the app decide for $label" else "Set $label to ${tasteWord(weight)}"
            did = line
            if (weight == null) writeTaste(a.tasteId, label, computedWeight(a.tasteId), By.APP)
            else writeTaste(a.tasteId, label, weight, By.ME)
        }
        return Outcome(line, log, listOf(a.tasteId))
    }
}

/** The source of the finding's main article, for the signals. Null when it has none. */
internal suspend fun Store.Tx.sourceOf(findingId: String): String? =
    many(Tables.findingSource, "SELECT * FROM finding_source WHERE findingId = ? AND role = ? AND deletedAt IS NULL ORDER BY position LIMIT 1",
        findingId, SourceRole.MAIN.name).firstOrNull()?.sourceId
