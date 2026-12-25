package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Trust
import dev.oneapp.core.text.Facts
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity

/** Adding and editing projects and their decisions (P1.1, P1.3, P2.2). The first rule of each part is in the sheet's "Passes when". */
class ProjectActions : ActionHandler {
    private val like = mapOf(Kind.NOTE to "note", Kind.FINDING to "opportunity", Kind.TOPIC to "topic", Kind.GOAL to "goal", Kind.POST_IDEA to "idea")

    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.AddProject -> addProject(action, ctx)
        is Action.EditProject -> editProject(action, ctx)
        is Action.SetNextStep -> setNextStep(action, ctx)
        is Action.AddDecision -> addDecision(action, ctx)
        is Action.EditDecision -> editDecision(action, ctx)
        is Action.SetProjectState -> setProjectState(action, ctx)
        is Action.SplitProject -> splitProject(action, ctx)
        is Action.LinkFinding -> linkFinding(action, ctx)
        is Action.UnlinkFinding -> unlinkFinding(action, ctx)
        is Action.LinkProjects -> linkProjects(action, ctx)
        else -> null
    }

    private suspend fun addProject(a: Action.AddProject, ctx: Ctx): Outcome {
        val name = cleanName(a.title)
        val id = a.outsideKey?.let { Ids.from("project|$it") } ?: Ids.new()
        val madeFrom = a.madeFromKind
        val madeFromId = a.madeFromId
        val secret = madeFrom != null && madeFromId != null && Sensitivity(ctx.store.db).of(madeFrom, madeFromId)
        val line = if (secret) "Started $name. Sensitive, like the ${like[madeFrom] ?: "one it came from"}." else "Started $name"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            // The same outside thing again: it was added before, so nothing changes.
            if (any(Tables.project, id) != null) return@write
            checkNameFree(name, exceptId = null)
            did = line; about = Kind.PROJECT to id
            put(Tables.project, Project(id = id, title = name, purpose = blankToNull(a.purpose), field = blankToNull(a.field),
                state = if (a.asleep) ProjectState.ASLEEP else ProjectState.ACTIVE, stateSince = now, lastWorkAt = now,
                outsideKey = a.outsideKey, sensitive = secret, createdAt = now, updatedAt = now))
            if (madeFrom != null && madeFromId != null) link(Kind.PROJECT to id, madeFrom to madeFromId, LinkRole.MADE_FROM, ctx.by)
        }
        return Outcome(line, log, listOf(id))
    }

    private suspend fun editProject(a: Action.EditProject, ctx: Ctx): Outcome {
        var name = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val project = get(Tables.project, a.projectId) ?: throw CantDo("That project is gone.")
            name = a.title?.let { cleanName(it) } ?: project.title
            did = "Changed $name"; about = Kind.PROJECT to project.id
            if (name != project.title) checkNameFree(name, exceptId = project.id)
            val purpose = if (a.purpose == null) project.purpose else blankToNull(a.purpose)
            // Only a purpose that was already there counts as changed; the first one is simply written.
            if (purpose != project.purpose && project.purpose != null) {
                put(Tables.projectChange, ProjectChange(id = Ids.new(), projectId = project.id, what = ChangeKind.PURPOSE, before = project.purpose,
                    after = purpose, reason = blankToNull(a.purposeReason), at = now))
            }
            put(Tables.project, project.copy(title = name, purpose = purpose,
                names = a.names?.mapNotNull { blankToNull(it) } ?: project.names,
                field = if (a.field == null) project.field else blankToNull(a.field),
                repoUrl = if (a.repoUrl == null) project.repoUrl else blankToNull(a.repoUrl),
                autoTasks = a.autoTasks ?: project.autoTasks, updatedAt = now))
        }
        return Outcome("Changed $name", log, listOf(a.projectId))
    }

    private suspend fun setNextStep(a: Action.SetNextStep, ctx: Ctx): Outcome {
        val text = blankToNull(a.text)
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val project = get(Tables.project, a.projectId) ?: throw CantDo("That project is gone.")
            line = if (text == null) "Cleared the next step for ${project.title}" else "Next step for ${project.title}: $text"
            did = line; about = Kind.PROJECT to project.id
            // The same step again is no news: nothing to log or undo.
            if (text == project.nextStep) return@write
            put(Tables.project, project.copy(nextStep = text, nextStepAt = if (text == null) null else now, updatedAt = now))
            if (text != null) workedOn(project.id)
        }
        return Outcome(line, log, listOf(a.projectId))
    }

    private suspend fun addDecision(a: Action.AddDecision, ctx: Ctx): Outcome {
        val choice = blankToNull(a.choice) ?: throw CantDo("Write what you chose.")
        val id = Ids.new()
        val line = "Decided: $choice"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val project = get(Tables.project, a.projectId) ?: throw CantDo("That project is gone.")
            did = line; about = Kind.DECISION to id
            val rejected = a.rejected.mapNotNull { blankToNull(it) }
            val reason = blankToNull(a.reason)
            put(Tables.decision, Decision(id = id, projectId = project.id, choice = choice, rejected = rejected, reason = reason,
                leansOn = a.leansOn.ifEmpty { leansOn(choice, reason, rejected, a.noteId) }, noteId = a.noteId, decidedAt = now))
            workedOn(project.id)
        }
        return Outcome(line, log, listOf(id))
    }

    private suspend fun editDecision(a: Action.EditDecision, ctx: Ctx): Outcome {
        val old = ctx.store.get(Tables.decision, a.decisionId) ?: throw CantDo("That decision is gone.")
        // A second tap on Replace: it has its successor already.
        if (a.state == DecisionState.REPLACED && old.state == DecisionState.REPLACED) {
            return Outcome("Replaced a decision", null, listOfNotNull(old.replacedById, old.id))
        }
        if (a.state == DecisionState.REPLACED) return replace(a, old, ctx)
        val line = "Changed a decision"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val old = get(Tables.decision, a.decisionId) ?: throw CantDo("That decision is gone.")
            val choice = a.choice?.let { blankToNull(it) ?: throw CantDo("Write what you chose.") } ?: old.choice
            did = line; about = Kind.DECISION to old.id
            put(Tables.decision, old.copy(choice = choice,
                rejected = a.rejected?.mapNotNull { blankToNull(it) } ?: old.rejected,
                reason = if (a.reason == null) old.reason else blankToNull(a.reason),
                leansOn = a.leansOn ?: old.leansOn, state = a.state ?: old.state))
        }
        return Outcome(line, log, listOf(old.id))
    }

    /** A new decision takes the old one's place; the old one stays, marked as replaced. */
    private suspend fun replace(a: Action.EditDecision, old: Decision, ctx: Ctx): Outcome {
        val choice = blankToNull(a.choice) ?: throw CantDo("What did you choose?")
        val id = Ids.new()
        val line = "Replaced a decision"
        var done: List<String>? = null
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val old = get(Tables.decision, a.decisionId) ?: throw CantDo("That decision is gone.")
            if (old.state == DecisionState.REPLACED) { done = listOfNotNull(old.replacedById, old.id); return@write }
            did = line; about = Kind.DECISION to old.id
            val rejected = a.rejected?.mapNotNull { blankToNull(it) } ?: emptyList()
            val reason = blankToNull(a.reason)
            put(Tables.decision, Decision(id = id, projectId = old.projectId, choice = choice, rejected = rejected, reason = reason,
                leansOn = a.leansOn?.takeIf { it.isNotEmpty() } ?: leansOn(choice, reason, rejected, null), decidedAt = now))
            put(Tables.decision, old.copy(state = DecisionState.REPLACED, replacedById = id))
            workedOn(old.projectId)
        }
        return Outcome(line, log, done ?: listOf(id, old.id))
    }

    /**
     * What a decision leans on, when none was given: names in the choice ("uses Printly"), in the reason, and the pages of its note.
     * Rejected things are left out; three at most.
     */
    private suspend fun Store.Tx.leansOn(choice: String, reason: String?, rejected: List<String>, noteId: String?): List<String> {
        val pages = noteId?.let { many(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'HAS_PAGE' AND deletedAt IS NULL", it) }.orEmpty()
            .mapNotNull { any(Tables.page, it.toId) }.map { it.site ?: Trust.bare(it.url) }
        // Lower case "uses" keeps the choice's first word from reading as the start of a sentence, which would drop a single name.
        return (Facts.names("uses $choice") + Facts.names(reason.orEmpty()) + pages).filter { it !in rejected }.distinct().take(3)
    }

    /** A name is 1 to 80 characters once the spaces at its ends are taken off. */
    internal fun cleanName(raw: String): String {
        val name = raw.trim()
        if (name.isEmpty()) throw CantDo("Give the project a name.")
        if (name.length > NAME_LIMIT) throw CantDo("A project name is at most $NAME_LIMIT characters.")
        return name
    }

    /** No other project, in any case, has this name. Binned ones don't count. */
    internal suspend fun Store.Tx.checkNameFree(name: String, exceptId: String?) {
        val twin = many(Tables.project, "SELECT * FROM project WHERE deletedAt IS NULL").firstOrNull { it.id != exceptId && it.title.equals(name, ignoreCase = true) }
        if (twin != null) throw CantDo("You already have a project called ${twin.title}.")
    }

    internal fun blankToNull(text: String?): String? = text?.trim()?.takeIf { it.isNotEmpty() }

    private companion object { const val NAME_LIMIT = 80 }
}
