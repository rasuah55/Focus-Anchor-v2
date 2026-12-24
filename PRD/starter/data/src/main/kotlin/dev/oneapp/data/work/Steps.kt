package dev.oneapp.data.work

import dev.oneapp.core.AppClock

/** What a step is told: the day its digest is for, when it has to hand over, and whether it may search. */
class StepContext(val day: String, val endsAt: Long, val online: Boolean, val clock: AppClock) { fun over(): Boolean = clock.now() >= endsAt }

/** One part of the night's work. name = one of the names in the table of areas/research.md, R1.1, which also gives the order and the minutes. */
class NightStep(val name: String, val run: suspend (StepContext) -> Unit)

/** One part of the work done every two hours. Names in PK-R4. */
class FeedsStep(val name: String, val run: suspend (StepContext) -> Unit)
