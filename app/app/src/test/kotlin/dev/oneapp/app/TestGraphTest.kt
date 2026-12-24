package dev.oneapp.app

import dev.oneapp.core.net.KeyName
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TestGraphTest {
    /** C4.1, 3: the whole suite runs without AI and without keys. */
    @Test fun theTestGraphStartsWithAiOffAndNoKeys() = runBlocking {
        val graph = testGraph()
        try {
            assertEquals(false, SettingsBook(graph.store).get(Settings.aiOn))
            for (name in KeyName.entries) assertNull(graph.keys.get(name), name.name)
        } finally {
            graph.db.close()
        }
    }
}
