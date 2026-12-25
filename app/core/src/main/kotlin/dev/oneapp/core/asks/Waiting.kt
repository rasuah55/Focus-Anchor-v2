package dev.oneapp.core.asks

import dev.oneapp.core.model.*

/** Questions shown together. kind = LINK for suggested links; project = set only for those, one group per project. */
data class WaitingGroup(val kind: AskKind, val project: String?, val ids: List<String>)

/** The questions that wait for a yes, in order: the first ask.shown groups show, the rest fold. */
class Waiting(val shown: List<WaitingGroup>, val folded: List<WaitingGroup>) {
    companion object {
        /** The order the kinds are shown in. */
        val ORDER: List<AskKind> = listOf(
            AskKind.AI_CHECK, AskKind.REPEATED_UNDO, AskKind.LINK, AskKind.SLIPPING_TASK, AskKind.ADD_TASK, AskKind.FROM_NOTE, AskKind.START_TOPIC,
            AskKind.KEEP_TOPIC, AskKind.FOLLOW_SOURCE, AskKind.SPLIT_PROJECT, AskKind.SLEEP_PROJECT, AskKind.TASTE, AskKind.PROFILE,
        )

        /** Only WAITING asks and SUGGESTED HELPS links count: HELD, faded and answered ones are left out. */
        fun group(asks: List<Ask>, links: List<Link>, shown: Int): Waiting {
            val helps = links.filter { it.role == LinkRole.HELPS && it.state == LinkState.SUGGESTED && it.deletedAt == null }
            val groups = mutableListOf<WaitingGroup>()
            for (kind in ORDER) {
                val ids = asks.filter { it.kind == kind && it.state == AskState.WAITING && it.deletedAt == null }.map { it.id }
                if (ids.isNotEmpty()) groups += WaitingGroup(kind, null, ids)
                if (kind == AskKind.LINK) {
                    helps.groupBy { it.toId }.toSortedMap().forEach { (project, list) -> groups += WaitingGroup(kind, project, list.map { it.id }) }
                }
            }
            return Waiting(groups.take(shown), groups.drop(shown))
        }
    }
}
