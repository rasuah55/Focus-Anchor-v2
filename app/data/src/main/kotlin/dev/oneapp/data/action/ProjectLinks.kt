package dev.oneapp.data.action

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.Store

/**
 * Linking a finding to projects and to a decision it changes, and taking such a link away (X1.1); one project learning from another (X2.1).
 * Only a link that is active already is left as it is: a write that changes nothing is not logged.
 */
internal suspend fun ProjectActions.linkFinding(a: Action.LinkFinding, ctx: Ctx): Outcome {
    if (ctx.by == By.APP && a.projectIds.isNotEmpty()) throw CantDo("The app only links a finding to a change.")
    if (a.projectIds.isEmpty() && a.decisionId == null) throw CantDo("Choose a project or a decision.")
    val names = a.projectIds.distinct().map { id -> ctx.store.get(Tables.project, id)?.title ?: throw CantDo("That project is gone.") }
    val line = if (names.isNotEmpty()) "Linked a finding to ${inWords(names)}" else "Linked a finding to a decision"
    val log = ctx.store.write(ctx.by, a, ctx.why) {
        did = line; about = Kind.FINDING to a.findingId
        val finding = get(Tables.finding, a.findingId) ?: throw CantDo("That finding is gone.")
        var added = false
        for (projectId in a.projectIds.distinct()) {
            if (isLinked(finding.id, projectId, LinkRole.HELPS)) continue
            // What the offer said stays: the project's page shows why the finding helps.
            link(Kind.FINDING to finding.id, Kind.PROJECT to projectId, LinkRole.HELPS, ctx.by, why = any(Tables.link, linkId(finding.id, projectId, LinkRole.HELPS))?.why)
            added = true
        }
        a.decisionId?.let { decisionId ->
            get(Tables.decision, decisionId) ?: throw CantDo("That decision is gone.")
            // The app never brings back a link I took away; I can.
            val taken = ctx.by == By.APP && any(Tables.link, linkId(finding.id, decisionId, LinkRole.CHANGES)) != null
            if (!taken && !isLinked(finding.id, decisionId, LinkRole.CHANGES)) {
                link(Kind.FINDING to finding.id, Kind.DECISION to decisionId, LinkRole.CHANGES, ctx.by)
                added = true
            }
        }
        // The app noticing a change is not me using the finding: it stays new, and says nothing about what I like.
        if (ctx.by == By.APP || (!added && finding.state == FindingState.USED)) return@write
        put(Tables.finding, finding.copy(state = FindingState.USED))
        signal(SignalKind.LINKED, Kind.FINDING to finding.id, topicId = finding.topicId, sourceId = sourceOf(finding.id))
    }
    return Outcome(line, log, listOf(a.findingId))
}

/** "No": a suggestion becomes declined, so it is never suggested again; a link I approved is taken away. */
internal suspend fun ProjectActions.unlinkFinding(a: Action.UnlinkFinding, ctx: Ctx): Outcome {
    val project = ctx.store.get(Tables.project, a.projectId) ?: throw CantDo("That project is gone.")
    val line = "Didn't link a finding to ${project.title}"
    val log = ctx.store.write(ctx.by, a, ctx.why) {
        did = line; about = Kind.FINDING to a.findingId
        val old = any(Tables.link, linkId(a.findingId, a.projectId, LinkRole.HELPS))?.takeIf { it.deletedAt == null } ?: return@write
        when (old.state) {
            // The row keeps its "why", so the log and a later look still know what was offered.
            LinkState.SUGGESTED -> put(Tables.link, old.copy(state = LinkState.DECLINED, by = ctx.by, decidedAt = now))
            LinkState.ACTIVE -> unlink(a.findingId, a.projectId, LinkRole.HELPS)
            else -> Unit
        }
    }
    return Outcome(line, log, listOf(a.findingId))
}

/** [Action.LinkProjects.fromId] is the project that taught, [Action.LinkProjects.toId] the one that learns from it. */
internal suspend fun ProjectActions.linkProjects(a: Action.LinkProjects, ctx: Ctx): Outcome {
    val teacher = ctx.store.get(Tables.project, a.fromId) ?: throw CantDo("That project is gone.")
    val learner = ctx.store.get(Tables.project, a.toId) ?: throw CantDo("That project is gone.")
    if (teacher.id == learner.id) throw CantDo("A project can't learn from itself.")
    val line = if (a.on) "Linked ${learner.title} to ${teacher.title}" else "Unlinked ${learner.title} from ${teacher.title}"
    val log = ctx.store.write(ctx.by, a, ctx.why) {
        did = line; about = Kind.PROJECT to learner.id
        if (!a.on) unlink(teacher.id, learner.id, LinkRole.TEACHES)
        else if (!isLinked(teacher.id, learner.id, LinkRole.TEACHES)) link(Kind.PROJECT to teacher.id, Kind.PROJECT to learner.id, LinkRole.TEACHES, ctx.by)
    }
    return Outcome(line, log, listOf(learner.id))
}

/** Whether the link is there and active, in this write. A binned or declined one is not. */
internal suspend fun Store.Tx.isLinked(fromId: String, toId: String, role: LinkRole): Boolean =
    any(Tables.link, linkId(fromId, toId, role))?.let { it.deletedAt == null && it.state == LinkState.ACTIVE } == true
