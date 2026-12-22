package dev.oneapp.data

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RestStoreTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)

    @After fun close() = store.db.close()

    @Test fun aHostsRestIsStillThereAfterANewRestBookIsMade() = runTest {
        val until = clock.now() + DAY_MS
        RestStore(status).rest("example.com", until)
        assertEquals(until, RestStore(StatusBook(store.db, clock)).until("example.com"))
    }

    @Test fun aHostThatNeverRestedHasNoRest() = runTest {
        assertNull(RestStore(status).until("example.com"))
    }

    @Test fun restsAreKeptPerHost() = runTest {
        val book = RestStore(status)
        book.rest("example.com", clock.now() + DAY_MS)
        assertNull(book.until("export.arxiv.org"))
    }

    @Test fun aLaterRestReplacesTheEarlierOne() = runTest {
        val book = RestStore(status)
        book.rest("example.com", clock.now() + DAY_MS)
        book.rest("example.com", clock.now() + 2 * DAY_MS)
        assertEquals(clock.now() + 2 * DAY_MS, book.until("example.com"))
    }
}
