package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.money.*
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.YearMonth

/** A call that is allowed and set aside, until it is booked at its real cost or released. */
class Held(val id: String, val service: String, val job: String, val what: For)

/**
 * The month's money. A call is held (checked against the limit and today's share, then written at once), made, and booked at its real cost.
 * Holds and bookings run one at a time, so two calls at once can't both be promised the same money.
 */
class MoneyBook(private val store: Store, private val settings: SettingsBook, private val rates: Rates) {
    private val clock: AppClock get() = store.clock
    private val status = StatusBook(store.db, clock)
    private val lock = Mutex()

    /** What is left this month, as the clock is now. */
    suspend fun now(): Budget {
        val limit = settings.get(Settings.monthLimitInr).toDouble()
        val reserve = settings.get(Settings.digestReserve)
        val now = clock.now()
        val rows = store.db.daoOf(Tables.spend).many(RoomRawQuery(CANDIDATES) { it.bindText(1, monthAt(now)) })
        return budgetOf(rows, now, clock, limit, reserve)
    }

    /** Sets money aside for one call. Null = not now. A free call (usd 0) is always granted. */
    suspend fun hold(usd: Double, service: String, job: String, what: For): Held? {
        val inr = inrOfUsd(usd)
        val limit = settings.get(Settings.monthLimitInr).toDouble()
        val reserve = settings.get(Settings.digestReserve)
        return lock.withLock {
            // A caller stopped while the row is being written would never hear of its hold.
            withContext(NonCancellable) {
                var granted: Held? = null
                store.quiet {
                    val now = clock.now()
                    val rows = candidatesAt(now)
                    if (usd == 0.0 || budgetOf(rows, now, clock, limit, reserve).may(inr, what)) {
                        granted = writeHold(monthOf(rows, now, clock), now, service, job, usd, inr, what)
                    }
                }
                granted
            }
        }
    }

    /** Books the real cost of a held call. Booking twice counts once. A hold that is gone is written anew: the money was spent. */
    suspend fun book(held: Held, usd: Double, units: Int) {
        val inr = inrOfUsd(usd)
        lock.withLock {
            store.quiet {
                val now = clock.now()
                val row = any(Tables.spend, held.id)
                if (row == null || row.deletedAt != null) {
                    val month = monthOf(candidatesAt(now), now, clock)
                    put(Tables.spend, spendRow(held.id, now, month, held.service, held.job, units, usd, inr, held.what.name))
                } else if (row.refId?.startsWith(HOLD) == true) {
                    put(Tables.spend, row.copy(usd = usd, inr = inr, units = units, refId = held.what.name))
                }
            }
        }
    }

    /** Gives a hold back. Only for a call that never went out. */
    suspend fun release(held: Held) {
        lock.withLock {
            store.quiet {
                val row = get(Tables.spend, held.id)
                if (row != null && row.refId?.startsWith(HOLD) == true) bin(Tables.spend, row)
            }
        }
    }

    private suspend fun Store.Tx.candidatesAt(now: Long): List<Spend> = many(Tables.spend, CANDIDATES, monthAt(now))

    private suspend fun Store.Tx.writeHold(month: String, now: Long, service: String, job: String, usd: Double, inr: Double, what: For): Held {
        val id = Ids.new()
        put(Tables.spend, spendRow(id, now, month, service, job, 0, usd, inr, HOLD + what.name))
        return Held(id, service, job, what)
    }

    /** What a price in dollars costs me, at the rate a hold would use. */
    internal suspend fun inrOfUsd(usd: Double): Double =
        inrOf(usd, rupeesPerDollar(), settings.get(Settings.feePercent), settings.get(Settings.taxPercent))

    /** Fetched at most once a day, kept in status "rate" (detail = the rate). A rate older than 7 days gives way to the setting. */
    private suspend fun rupeesPerDollar(): Double {
        val now = clock.now()
        val tried = status.get(RATE_TRIED)
        if (tried == null || now - tried.at >= DAY_MS) {
            status.ok(RATE_TRIED)
            rates.fetch()?.let { status.ok(RATE, it.toString()) }
        }
        val kept = status.get(RATE)
        val fresh = kept != null && now - kept.at <= 7 * DAY_MS
        return kept?.detail?.toDoubleOrNull()?.takeIf { fresh } ?: settings.get(Settings.inrPerUsd)
    }

    private fun monthAt(at: Long): String = YearMonth.from(clock.dayOf(at)).toString()

    private fun spendRow(id: String, at: Long, month: String, service: String, job: String, units: Int, usd: Double, inr: Double, refId: String) =
        Spend(id = id, at = at, month = month, service = service, job = job, units = units, usd = usd, inr = inr, refId = refId)

    private companion object {
        /** Rows of this month and of any later month: the month counted in is the later of the clock's and the newest row's. */
        const val CANDIDATES = "SELECT * FROM spend WHERE deletedAt IS NULL AND month >= ?"
        const val HOLD = "hold:"
        const val RATE = "rate"
        const val RATE_TRIED = "rate.tried"
    }
}

/** The month money is counted in: the later of the clock's and the newest row's. A clock set back keeps the later month. */
internal fun monthOf(rows: List<Spend>, now: Long, clock: AppClock): String {
    val clockMonth = YearMonth.from(clock.dayOf(now)).toString()
    return maxOf(clockMonth, rows.maxOfOrNull { it.month } ?: clockMonth)
}

/**
 * The month's budget from its rows. When the month is later than the clock, the day is the 1st.
 * An open hold younger than an hour is held; an older one counts as spent. Today's share is only what was spent today.
 */
internal fun budgetOf(rows: List<Spend>, now: Long, clock: AppClock, limit: Double, reserve: Double): Budget {
    val today = clock.dayOf(now)
    val clockMonth = YearMonth.from(today).toString()
    val month = monthOf(rows, now, clock)
    val (young, spent) = rows.filter { it.month == month }.partition { it.refId?.startsWith("hold:") == true && now - it.at < HOUR_MS }
    val spentToday = spent.filter { clock.dayOf(it.at) == today }
    return Budget(
        limit = limit,
        spent = spent.sumOf { it.inr },
        held = young.sumOf { it.inr },
        dayOfMonth = if (month > clockMonth) 1 else today.dayOfMonth,
        daysInMonth = YearMonth.parse(month).lengthOfMonth(),
        spentToday = spentToday.sumOf { it.inr },
        otherToday = spentToday.filter { it.refId?.removePrefix("hold:") == For.OTHER.name }.sumOf { it.inr },
        digestReserve = reserve,
    )
}
