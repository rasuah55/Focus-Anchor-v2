package dev.oneapp.data

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Rows stored before, where some facts counted their sources from 1, are counted from 0 when the database is next opened, once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FactsFromZeroTest {
    private fun builder() = Room.databaseBuilder(ApplicationProvider.getApplicationContext<android.content.Context>(), AppDatabase::class.java, "facts.db")
    private fun open(): AppDatabase = builder().addCallback(FACTS_FROM_ZERO).build()

    private suspend fun AppDatabase.put(id: String, kind: FindingKind, sources: List<Int>, facts: List<Int>) {
        daoOf(Tables.finding).add(Finding(id = id, kind = kind, title = id, what = id, facts = facts.map { Fact("t$it", it, "q") }, foundAt = 0))
        sources.forEachIndexed { i, at ->
            daoOf(Tables.findingSource).add(FindingSource(id = "$id-$i", findingId = id, position = at, url = "https://a.in/$i", canonicalUrl = "https://a.in/$i",
                title = "s", site = "a.in"))
        }
    }

    private suspend fun AppDatabase.facts(id: String) = daoOf(Tables.finding).many(RoomRawQuery("SELECT * FROM finding WHERE id = '$id'")).single().facts.map { it.source }
    private suspend fun AppDatabase.positions(id: String) =
        daoOf(Tables.findingSource).many(RoomRawQuery("SELECT * FROM finding_source WHERE findingId = '$id' ORDER BY position")).map { it.position }

    @Test fun storedRowsAreCountedFromZeroOnce(): Unit = runBlocking {
        val before = builder().build()      // as it was written before
        before.put("card", FindingKind.NEWS, sources = listOf(0, 1), facts = listOf(1, 2))
        before.put("dig", FindingKind.ANSWER, sources = listOf(1, 2), facts = listOf(1, 2))
        before.put("dug", FindingKind.NEWS, sources = listOf(0, 1, 3), facts = listOf(1, 3))
        before.put("night", FindingKind.ACCOUNT, sources = listOf(0, 1), facts = listOf(0, 1))
        before.put("shift", FindingKind.SHIFT, sources = listOf(0, 1), facts = listOf(0, 1))
        before.put("dugNight", FindingKind.ACCOUNT, sources = listOf(0, 1, 3), facts = listOf(1, 3))
        before.close()
        repeat(2) {
            val db = open()
            assertEquals(listOf(0, 1), db.facts("card"))
            assertEquals(listOf(0, 1), db.facts("dig"))
            assertEquals(listOf(0, 1), db.positions("dig"))
            assertEquals(listOf(0, 2), db.facts("dug"))
            assertEquals(listOf(0, 1, 2), db.positions("dug"))
            assertEquals(listOf(0, 1), db.facts("night"))
            assertEquals(listOf(0, 1), db.facts("shift"))
            assertEquals(listOf(1, 2), db.facts("dugNight"))
            db.close()
        }
    }
}
