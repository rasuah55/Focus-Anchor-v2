package dev.oneapp.app.ui.money

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.AppGraph
import dev.oneapp.app.phone.KeyVault
import dev.oneapp.app.phone.SecretBox
import dev.oneapp.app.shot
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.net.KeyName
import dev.oneapp.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A stand-in for the Keystore: reverses the bytes, so a key is never readable in its file. Made-up keys only. */
private object ReverseBox : SecretBox {
    override fun seal(plain: ByteArray): ByteArray = plain.reversedArray()
    override fun open(sealed: ByteArray): ByteArray = sealed.reversedArray()
}

private const val FAKE_KEY = "SECRET-9f3k-OPENROUTER"

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class KeysScreenTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock()
    private var net = FakeNet()
    private lateinit var graph: AppGraph
    private lateinit var model: KeysModel

    @Before fun open() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        graph = object : AppGraph(context, clock, db, net.client()) {
            override val keys = KeyVault(folder.newFolder("keys"), ReverseBox)
        }
        model = KeysModel(graph)
    }

    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    private fun waitForResult(name: KeyName): String? = runBlocking { withTimeout(10_000) { model.state.first { s -> s.services.any { it.name == name && it.result != null } }.services.first { it.name == name }.result } }

    private fun row(name: KeyName) = runBlocking { withTimeout(10_000) { model.state.first { s -> s.services.isNotEmpty() }.services.first { it.name == name } } }

    @Test fun aFakeRefusedKeySaysThatKeyWasntAccepted() {
        net = FakeNet().on("openrouter.ai/api/v1/key", "{}", code = 401)
        graph = object : AppGraph(ApplicationProvider.getApplicationContext(), clock, graph.db, net.client()) {
            override val keys = KeyVault(folder.newFolder("keys2"), ReverseBox)
        }
        model = KeysModel(graph)
        model.on(KeysEvent.Save(KeyName.OPENROUTER, "  $FAKE_KEY  "))
        model.on(KeysEvent.Test(KeyName.OPENROUTER))
        assertEquals("That key wasn't accepted.", waitForResult(KeyName.OPENROUTER))
    }

    @Test fun aSavedKeyIsTrimmedAndNeverShownAgain() {
        model.on(KeysEvent.Save(KeyName.OPENROUTER, "  $FAKE_KEY  "))
        assertEquals(FAKE_KEY, graph.keys.get(KeyName.OPENROUTER))
        assertTrue(row(KeyName.OPENROUTER).saved)
        assertFalse(model.state.value.toString().contains("SECRET-9f3k"))
        compose.shot("keys-saved") { KeysScreen(model.state.value) {} }
        assertEquals(0, compose.onAllNodesWithText("SECRET-9f3k", substring = true).fetchSemanticsNodes().size)
    }

    @Test fun removingAKeyTakesItAway() {
        model.on(KeysEvent.Save(KeyName.EXA, FAKE_KEY))
        model.on(KeysEvent.Remove(KeyName.EXA))
        assertEquals(null, graph.keys.get(KeyName.EXA))
        assertFalse(row(KeyName.EXA).saved)
    }

    @Test fun aFieldWithoutATestHasNoTestButton() {
        assertFalse(row(KeyName.MAIL_PASSWORD).testable)
    }

    @Test fun light() = compose.shot("keys-light") { KeysScreen(picture) {} }
    @Test fun dark() = compose.shot("keys-dark", dark = true) { KeysScreen(picture) {} }
    @Test fun largeText() = compose.shot("keys-200", textSize = 2f) { KeysScreen(picture) {} }

    @Test fun testItTellsWhatCameBack() {
        val events = mutableListOf<KeysEvent>()
        compose.shot("keys-test") { KeysScreen(picture) { events += it } }
        compose.onAllNodesWithText("Test it").onFirst().performClick()
        assertEquals(listOf<KeysEvent>(KeysEvent.Test(KeyName.OPENROUTER)), events.take(1))
        compose.onNodeWithText("That key wasn't accepted.").assertIsDisplayed()
    }

    /** A picture of the page with one key saved, one refused, and the rest empty. No key text anywhere. */
    private val picture = KeysState(KeysModel.PAGE.map { p ->
        ServiceRow(p.name, p.title, p.forAndCost, p.getAt, saved = p.name == KeyName.EXA, result = "That key wasn't accepted.".takeIf { p.name == KeyName.OPENROUTER },
            testable = p.name in KeysModel.TESTABLE)
    })
}
