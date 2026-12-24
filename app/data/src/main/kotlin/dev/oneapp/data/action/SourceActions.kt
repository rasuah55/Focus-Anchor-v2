package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.SourceFinder
import dev.oneapp.core.model.*

/** Following and stopping the channels, blogs, podcasts and forums I pick (I7.1). Finding the feed is SourceFinder's; this only keeps the source. */
class SourceActions(private val finder: SourceFinder) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.FollowSource -> follow(action, ctx)
        is Action.StopSource -> stop(action, ctx)
        else -> null
    }

    private suspend fun follow(a: Action.FollowSource, ctx: Ctx): Outcome {
        val found = finder.find(a.address)
        val choice = when (found.choices.size) {
            0 -> throw CantDo(found.message ?: "I couldn't find a feed there.")
            1 -> found.choices.single()
            else -> throw CantDo("I found several. Pick one on Following.")
        }
        var id = Ids.from("source|" + choice.address)
        var line = "Following ${choice.title}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            // Read here, not before: another write could come in between. Following twice is one source, kept once.
            // By address: a ready plan's source has an id of its own, and an address is kept only once.
            val old = many(Tables.source, "SELECT * FROM source WHERE address = ?", choice.address).firstOrNull() ?: any(Tables.source, id)
            id = old?.id ?: id
            val followed = old != null && old.deletedAt == null && old.picked && old.state == SourceState.ACTIVE
            val underTopic = a.topicId?.let { get(Tables.link, linkId(it, id, LinkRole.LOOKS_IN))?.state == LinkState.ACTIVE }
            if (followed && underTopic != false) {
                line = "You already follow ${old!!.title}."
                return@write
            }
            did = line; about = Kind.SOURCE to id
            // A followed one that only gets a topic stays as it is; one in the bin comes back.
            if (!followed) {
                put(Tables.source, (old ?: Source(id = id, kind = choice.kind, title = choice.title, address = choice.address, createdAt = now))
                    .copy(picked = true, state = SourceState.ACTIVE, deletedAt = null))
            }
            a.topicId?.let { link(Kind.TOPIC to it, Kind.SOURCE to id, LinkRole.LOOKS_IN, ctx.by) }
        }
        return Outcome(line, log, listOf(id))
    }

    private suspend fun stop(a: Action.StopSource, ctx: Ctx): Outcome {
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val source = get(Tables.source, a.sourceId) ?: throw CantDo("That source is gone.")
            line = "Stopped ${source.title}"
            did = line; about = Kind.SOURCE to source.id
            put(Tables.source, source.copy(state = SourceState.STOPPED))
        }
        return Outcome(line, log, listOf(a.sourceId))
    }
}
