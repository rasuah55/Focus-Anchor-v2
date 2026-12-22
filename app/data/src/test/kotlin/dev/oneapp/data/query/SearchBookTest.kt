package dev.oneapp.data.query

import androidx.room.withTransaction
import dev.oneapp.core.TestClock
import dev.oneapp.core.at
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.SearchEntry
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.memoryDb
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchBookTest {
    private val clock = TestClock("2027-01-10T09:00")
    private val db: AppDatabase = memoryDb()
    private val book = SearchBook(db, clock)

    @After fun close() = db.close()

    private suspend fun put(kind: Kind, id: String, title: String, body: String = "", day: LocalDate = LocalDate.of(2027, 1, 2)) =
        db.search().put(SearchEntry(kind = kind, refId = id, title = title, body = body, at = clock.at(day, LocalTime.NOON)))

    @Test fun cafeFindsCafeAndPrefixesFindPrinter() = runTest {
        put(Kind.NOTE, "cafe", "Café plan")
        put(Kind.NOTE, "printer", "printer")
        assertEquals(listOf("cafe"), book.find("cafe").map { it.refId })
        assertEquals(listOf("printer"), book.find("printr").map { it.refId })
        assertEquals(listOf("printer"), book.find("prin").map { it.refId })
    }

    @Test fun hindiAndChineseWordsAreFound() = runTest {
        put(Kind.NOTE, "hindi", "किताब का कागज़")
        put(Kind.NOTE, "japanese", "日本の政策")
        assertEquals(listOf("hindi"), book.find("किताब").map { it.refId })
        assertEquals(listOf("japanese"), book.find("政策").map { it.refId })
    }

    @Test fun kindAndLastMonthGiveOnlyDecemberNotesWithPrinter() = runTest {
        clock.set("2027-01-10T09:00")
        put(Kind.NOTE, "dec", "Printer", "bought a printer", LocalDate.of(2026, 12, 5))
        put(Kind.NOTE, "nov", "Printer", "bought a printer", LocalDate.of(2026, 11, 20))
        put(Kind.NOTE, "decNoPrinter", "Balcony", "planters", LocalDate.of(2026, 12, 10))
        put(Kind.PROJECT, "decProject", "Printer project", "printer", LocalDate.of(2026, 12, 6))
        put(Kind.NOTE, "jan", "Printer", "printer", LocalDate.of(2027, 1, 3))
        assertEquals(listOf("dec"), book.find("notes about printers last month").map { it.refId })
    }

    @Test fun aPluralInIesFindsBothForms() = runTest {
        put(Kind.NOTE, "one", "Rent policy")
        put(Kind.NOTE, "many", "Old policies")
        assertEquals(setOf("one", "many"), book.find("policies").map { it.refId }.toSet())
    }

    @Test fun anOldNoteIsStillFoundBehindSixHundredNewerProjects() = runTest {
        put(Kind.NOTE, "old", "printer", day = LocalDate.of(2026, 3, 3))
        db.withTransaction { repeat(600) { put(Kind.PROJECT, "p$it", "printer") } }
        assertEquals(listOf("old"), book.find("notes printer").map { it.refId })
    }

    @Test fun aHundredThousandEntriesAreSearchedInUnder300Ms() = runTest {
        db.withTransaction {
            repeat(100_000) { i -> db.search().add(SearchEntry(kind = Kind.NOTE, refId = "r$i", title = "Entry $i word${i % 500}", body = "text about things $i", at = i.toLong())) }
        }
        val started = System.nanoTime()
        val hits = book.find("word7")
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(50, hits.size)
        assertTrue(elapsedMs < 300, "took $elapsedMs ms")
    }
}
