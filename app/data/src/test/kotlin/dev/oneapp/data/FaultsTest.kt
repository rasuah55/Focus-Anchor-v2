package dev.oneapp.data

import dev.oneapp.core.TestClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FaultsTest {
    private val db = memoryDb()
    private val status = StatusBook(db, TestClock())
    @get:Rule val folder = TemporaryFolder()

    @After fun close() = db.close()

    @Test fun aFaultIsKeptWithItsClassAndPlaceButNeverItsMessage() = runTest {
        val e = IllegalStateException("Balcony garden")
        fault(status, e)
        val row = assertNotNull(status.get(faultId(e)))
        assertEquals("IllegalStateException", row.detail)
        assertFalse(status.all().first().any { it.detail.orEmpty().contains("Balcony garden") || it.id.contains("Balcony garden") })
    }

    @Test fun aFaultWithNoOwnCodeInItsTraceIsKeptAsUnknown() = runTest {
        val e = RuntimeException("x").apply { stackTrace = arrayOf(StackTraceElement("java.lang.Thread", "run", null, 1)) }
        fault(status, e)
        assertEquals("RuntimeException", assertNotNull(status.get("fault:unknown")).detail)
    }

    @Test fun aCrashLeftBehindIsRecordedAtTheNextStartAndRemoved() = runTest {
        val file = File(folder.root, "crash")
        val crash = CrashFile(file)
        val e = IllegalArgumentException("secret words")
        crash.write(e)
        assertTrue(file.exists())
        assertTrue(crash.recordPending(status))
        assertEquals("IllegalArgumentException", assertNotNull(status.get(faultId(e))).detail)
        assertFalse(file.exists())
        assertFalse(crash.recordPending(status))
    }

    @Test fun nothingPendingIsNothingToRecord() = runTest {
        assertFalse(CrashFile(File(folder.root, "crash")).recordPending(status))
        assertNull(status.get("fault:unknown"))
    }
}
