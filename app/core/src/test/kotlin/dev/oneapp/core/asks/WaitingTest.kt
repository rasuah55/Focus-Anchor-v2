package dev.oneapp.core.asks

import dev.oneapp.core.model.*
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WaitingTest {
    private fun ask(id: String, kind: AskKind, state: AskState = AskState.WAITING) =
        Ask(id = id, kind = kind, title = id, why = "", action = "{}", state = state, createdAt = 0, fadesAt = 0)

    private fun help(id: String, to: String, state: LinkState = LinkState.SUGGESTED, role: LinkRole = LinkRole.HELPS) =
        Link(id = id, fromKind = Kind.FINDING, fromId = "f-$id", toKind = Kind.PROJECT, toId = to, role = role, state = state, createdAt = 0)

    @Test fun everyKindHasAPlaceInTheOrder() = assertEquals(AskKind.entries.toSet(), Waiting.ORDER.toSet())

    @Test fun sevenKindsShowFiveGroupsInOrderAndFoldTwo() {
        val asks = listOf(
            ask("p", AskKind.PROFILE), ask("s", AskKind.SPLIT_PROJECT), ask("a", AskKind.AI_CHECK), ask("t", AskKind.START_TOPIC),
            ask("r", AskKind.REPEATED_UNDO), ask("k", AskKind.KEEP_TOPIC), ask("f", AskKind.FOLLOW_SOURCE), ask("d", AskKind.ADD_TASK),
        )
        val w = Waiting.group(asks, emptyList(), shown = 5)
        assertEquals(listOf("a", "r", "d", "t", "k"), w.shown.map { it.ids.single() })
        assertEquals(listOf("f", "s", "p"), w.folded.map { it.ids.single() })
    }

    @Test fun helpsLinksAreOneGroupPerProjectAndHeldOrAnsweredRowsAreLeftOut() {
        val asks = listOf(ask("held", AskKind.SLEEP_PROJECT, AskState.HELD), ask("yes", AskKind.TASTE, AskState.YES))
        val links = listOf(help("l1", "p2"), help("l2", "p1"), help("l3", "p1"), help("l4", "p1", LinkState.DECLINED), help("l5", "p3", role = LinkRole.IN))
        val w = Waiting.group(asks, links, shown = 9)
        assertEquals(listOf(WaitingGroup(AskKind.LINK, "p1", listOf("l2", "l3")), WaitingGroup(AskKind.LINK, "p2", listOf("l1"))), w.shown)
        assertTrue(w.folded.isEmpty())
    }
}
