package dev.oneapp.data.action

import dev.oneapp.core.action.Action
import dev.oneapp.data.work.DesktopSync

/** Send now (N2.1). Not logged: a log row would itself need sending. */
class DesktopActions(private val sync: () -> DesktopSync) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        Action.SendToDesktop -> Outcome(sync().run())
        else -> null
    }
}
