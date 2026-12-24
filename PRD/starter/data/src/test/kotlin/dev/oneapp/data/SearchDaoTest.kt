package dev.oneapp.data

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.SearchEntry
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicPlan
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchDaoTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()

    @After fun close() = db.close()

    @Test fun findsByPrefixAndIgnoresAccents() = runTest {
        db.search().put(SearchEntry(kind = Kind.NOTE, refId = "1", title = "Café planters", body = "Measure the balcony railing", at = 2))
        db.search().put(SearchEntry(kind = Kind.NOTE, refId = "2", title = "सोना", body = "Central banks", at = 1))
        assertEquals(listOf("1"), db.search().find("cafe* rail*", 10).map { it.refId })
        assertEquals(listOf("2"), db.search().find("सोना*", 10).map { it.refId })
    }

    @Test fun aRowComesBackAsItWas() = runTest {
        val topic = Topic(id = "t1", kind = TopicKind.INTEREST, title = "Gold", sentence = "what moves gold", stateSince = 5, createdAt = 5, updatedAt = 5,
            plan = TopicPlan(lookFor = listOf("Central banks buying"), queries = listOf(PlanQuery("central bank gold purchases"))))
        db.topic().add(topic)
        assertEquals(topic, db.topic().one(RoomRawQuery("SELECT * FROM topic WHERE id = ?") { it.bindText(1, "t1") }))
    }
}
