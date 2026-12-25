package dev.oneapp.data.action

import androidx.room.RoomRawQuery
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.Choice
import dev.oneapp.core.feeds.SourceFinder
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Urls

/** Following and stopping the channels, blogs, podcasts and forums I pick (I7.1). Finding the feed is SourceFinder's; this only keeps the source. */
class SourceActions(private val finder: SourceFinder) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.FollowSource -> follow(action, ctx)
        is Action.StopSource -> stop(action, ctx)
        is Action.SourceInTopic -> inTopic(action, ctx)
        else -> null
    }

    private suspend fun follow(a: Action.FollowSource, ctx: Ctx): Outcome {
        val found = finder.find(a.address)
        val choice = when (found.choices.size) {
            0 -> throw CantDo(found.message ?: "I couldn't find a feed there.")
            1 -> found.choices.single()
            else -> throw CantDo("I found several. Pick one on Following.")
        }
        val same = same(a.address, choice, ctx)
        var id = Ids.from("source|" + choice.address)
        var line = "Following ${choice.title}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            // Read here, not before: another write could come in between. Following twice is one source, kept once.
            // By address: a ready plan's source has an id of its own, and an address is kept only once.
            val old = same?.let { any(Tables.source, it) }
                ?: many(Tables.source, "SELECT * FROM source WHERE address = ?", choice.address).firstOrNull() ?: any(Tables.source, id)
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
                val new = old ?: Source(id = id, kind = choice.kind, title = choice.title, address = choice.address, home = choice.home, createdAt = now)
                put(Tables.source, new
                    .copy(picked = true, state = SourceState.ACTIVE, deletedAt = null))
            }
            a.topicId?.let { link(Kind.TOPIC to it, Kind.SOURCE to id, LinkRole.LOOKS_IN, ctx.by) }
        }
        return Outcome(line, log, listOf(id))
    }

    /**
     * The source that is this feed already, however it was written: by its address, what I typed or where the address led; else one of the
     * same site whose feed shows mostly the same entries. A site's other feeds (another podcast, the comments) show others and stay apart.
     */
    private suspend fun same(typed: String, choice: Choice, ctx: Ctx): String? {
        val kept = ctx.store.db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source WHERE kind != 'NEWSLETTER'"))
        val wanted = setOf(Urls.feed(choice.address), Urls.feed(choice.landed), Urls.feed(if ("://" in typed) typed.trim() else "https://${typed.trim()}"))
        kept.firstOrNull { it.address == choice.address }?.let { return it.id }
        kept.firstOrNull { Urls.feed(it.address) in wanted }?.let { return it.id }
        val home = choice.home?.let(Urls::feed) ?: return null
        return kept.filter { s -> s.home?.let(Urls::feed) == home }.firstOrNull { s ->
            val theirs = finder.feedOf(s.address)?.items.orEmpty()
            theirs.intersect(choice.items).size * 2 > minOf(theirs.size, choice.items.size)
        }?.id
    }

    /** Puts a source under a topic, or takes it from there. It stays followed either way. */
    private suspend fun inTopic(a: Action.SourceInTopic, ctx: Ctx): Outcome {
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val source = get(Tables.source, a.sourceId) ?: throw CantDo("That source is gone.")
            val topic = get(Tables.topic, a.topicId)?.takeIf { it.kind != TopicKind.AREA } ?: throw CantDo("That topic is gone.")
            val there = get(Tables.link, linkId(topic.id, source.id, LinkRole.LOOKS_IN))?.state == LinkState.ACTIVE
            line = when {
                a.on && there -> "${source.title} is under ${topic.title} already."
                a.on -> "Added ${source.title} to ${topic.title}"
                !there -> "${source.title} isn't under ${topic.title}."
                else -> "${source.title} is not for ${topic.title}"
            }
            if (a.on == there) return@write
            did = line; about = Kind.SOURCE to source.id
            if (a.on) link(Kind.TOPIC to topic.id, Kind.SOURCE to source.id, LinkRole.LOOKS_IN, ctx.by) else unlink(topic.id, source.id, LinkRole.LOOKS_IN)
        }
        return Outcome(line, log, listOf(a.sourceId))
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
