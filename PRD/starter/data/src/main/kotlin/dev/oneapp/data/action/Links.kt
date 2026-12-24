package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.model.*
import dev.oneapp.data.Store

/** Makes sure there is exactly one link of this role between two things, in this state. One that was declined or binned is taken up again. */
suspend fun Store.Tx.link(from: Pair<Kind, String>, to: Pair<Kind, String>, role: LinkRole, by: By, state: LinkState = LinkState.ACTIVE, why: String? = null, score: Double? = null) {
    val id = linkId(from.second, to.second, role)
    val old = any(Tables.link, id)
    put(Tables.link, (old ?: Link(id = id, fromKind = from.first, fromId = from.second, toKind = to.first, toId = to.second, role = role, createdAt = now))
        .copy(state = state, why = why, score = score, by = by, decidedAt = if (state == LinkState.SUGGESTED) null else now, deletedAt = null))
}

suspend fun Store.Tx.unlink(fromId: String, toId: String, role: LinkRole) { get(Tables.link, linkId(fromId, toId, role))?.let { bin(Tables.link, it) } }

/** The same two things and role always give the same id, so there is nothing to look up first. */
fun linkId(fromId: String, toId: String, role: LinkRole) = Ids.from("link|$fromId|$toId|$role")
