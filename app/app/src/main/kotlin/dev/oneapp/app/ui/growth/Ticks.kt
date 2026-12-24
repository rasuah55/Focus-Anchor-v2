package dev.oneapp.app.ui.growth

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Fires at once and then every half minute, so that a new day or a new hour is noticed while a screen is open. */
internal fun halfMinute(): Flow<Unit> = flow { while (true) { emit(Unit); delay(30_000) } }
