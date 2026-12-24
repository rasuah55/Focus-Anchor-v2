package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.AppClock
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Spend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import dev.oneapp.data.AppDatabase
import java.time.LocalDate

/** A job's money in the month: rupees and how many calls. */
data class JobLine(val job: String, val inr: Double, val uses: Int)

/** A service's money in the month. AI rows are one line: providers = how many AI providers were used (0 for a search). */
data class ServiceLine(val name: String, val inr: Double, val uses: Int, val providers: Int)

data class DayLine(val day: LocalDate, val inr: Double)
data class MonthLine(val month: String, val inr: Double)

/** What one month cost, and what AI cost in the last 30 days (the base of a model's pace). */
data class MoneyMonth(val month: String, val total: Double, val byJob: List<JobLine>, val byService: List<ServiceLine>, val byDay: List<DayLine>,
    val earlier: List<MonthLine>, val aiRupees30: Double, val aiDays30: Int)

@Dao interface MoneyPageQueries {
    /** Booked spend only: a hold that is still running is set aside, not spent. Binned rows are left out. */
    @Query("SELECT * FROM spend WHERE deletedAt IS NULL AND (refId IS NULL OR refId NOT LIKE 'hold:%') ORDER BY at DESC, id")
    fun spent(): Flow<List<Spend>>
}

/** Turns the booked spend into the money page's figures. AI calls are rows whose service starts with "openrouter:". */
class MoneyPage(private val db: AppDatabase, private val clock: AppClock) {
    fun month(month: String): Flow<MoneyMonth> = db.moneyPageQueries().spent().map { build(it, month) }

    internal fun build(rows: List<Spend>, month: String): MoneyMonth {
        val now = clock.now()
        val here = rows.filter { it.month == month }
        val ai = rows.filter { it.service.startsWith(AI) && now - it.at < THIRTY_DAYS_MS && it.at <= now }
        return MoneyMonth(
            month = month,
            total = here.sumOf { it.inr },
            byJob = here.groupBy { it.job }.map { (job, r) -> JobLine(job, r.sumOf { it.inr }, r.size) }.sortedByDescending { it.inr },
            byService = here.groupBy { it.service.startsWith(AI) }.flatMap { (isAi, r) ->
                if (isAi) listOf(ServiceLine("AI", r.sumOf { it.inr }, r.size, r.map { it.service }.distinct().size))
                else r.groupBy { it.service }.map { (name, s) -> ServiceLine(name, s.sumOf { it.inr }, s.size, 0) }.sortedByDescending { it.inr }
            }.sortedByDescending { it.providers > 0 },
            byDay = here.groupBy { clock.dayOf(it.at) }.map { (day, r) -> DayLine(day, r.sumOf { it.inr }) }.sortedByDescending { it.day },
            earlier = rows.filter { it.month < month }.groupBy { it.month }.map { (m, r) -> MonthLine(m, r.sumOf { it.inr }) }.sortedByDescending { it.month },
            aiRupees30 = ai.sumOf { it.inr },
            aiDays30 = ai.map { clock.dayOf(it.at) }.distinct().size,
        )
    }

    private companion object {
        const val AI = "openrouter:"
        const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000
    }
}
