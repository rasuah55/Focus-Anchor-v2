package dev.oneapp.app.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.phone.KeyVault
import dev.oneapp.app.phone.SecretBox
import dev.oneapp.app.shot
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import kotlin.test.assertNull

/** N2.1 on the phone: the switch, the repository and Send now with its sentence. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class DesktopRowsTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private lateinit var graph: AppGraph

    /** Keys kept as they are: the phone's keystore isn't here. */
    private object Plain : SecretBox {
        override fun seal(plain: ByteArray) = plain
        override fun open(sealed: ByteArray) = sealed
    }

    @Before fun open() {
        mainInPlace()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val net = FakeNet().on("api.github.com", "{}", code = 500)
        graph = object : AppGraph(context, TestClock(), db, net.client()) {
            override val keys = KeyVault(folder.newFolder("keys"), Plain)
        }
    }

    @After fun close() { endModels(); graph.db.close() }

    private val items = listOf(SettingItem(Settings.desktopOn, true), SettingItem(Settings.desktopRepo, "me/copy"))

    private fun await(model: DesktopModel, test: (DesktopState) -> Boolean): DesktopState = runBlocking { withTimeout(30_000) { model.state.first(test) } }

    private fun change(model: DesktopModel, key: String, value: String) = model.on(DesktopEvent.Change(Action.ChangeSetting(key, value)))

    @Test fun sendNowIsHiddenUntilTheCopyIsSetUp() {
        val model = DesktopModel(graph)
        change(model, Settings.desktopOn.key, "true")
        change(model, Settings.desktopRepo.key, "\"me/copy\"")
        assertFalse(await(model) { it.items.isNotEmpty() && it.items[1].value == "me/copy" }.ready, "no keys yet")
        compose.setContent { OneTheme { DesktopRows(DesktopState(items), {}) } }
        assertEquals(0, compose.onAllNodesWithText("Send now").fetchSemanticsNodes().size)
    }

    @Test fun sendNowSaysWhatGitHubSaid() {
        graph.keys.set(KeyName.GITHUB, "made-up-1")
        graph.keys.set(KeyName.DESKTOP_PASSPHRASE, "made-up-2")
        val model = DesktopModel(graph)
        change(model, Settings.desktopOn.key, "true")
        change(model, Settings.desktopRepo.key, "\"me/copy\"")
        await(model) { it.ready }
        model.on(DesktopEvent.SendNow)
        val after = await(model) { it.line != null }
        assertEquals("GitHub answered with an error (500).", after.line)
        assertFalse(after.sending)
        assertFalse(after.toString().contains("made-up"), "no key in a state")
        change(model, Settings.desktopOn.key, "false")
        assertNull(await(model) { !it.ready }.line)
    }

    @Test fun theButtonRunsSendNow() {
        val events = mutableListOf<DesktopEvent>()
        compose.setContent { OneTheme { DesktopRows(DesktopState(items, ready = true), { events += it }) } }
        compose.onNodeWithText("Send now").performClick()
        assertEquals(listOf<DesktopEvent>(DesktopEvent.SendNow), events)
    }

    @Test fun whileItSendsTheButtonSaysSo() {
        compose.setContent { OneTheme { DesktopRows(DesktopState(items, ready = true, sending = true), {}) } }
        compose.onNodeWithText("Sending…").assertExists()
        assertEquals(0, compose.onAllNodesWithText("Send now").fetchSemanticsNodes().size)
    }

    private val longest = DesktopState(items, ready = true, line = "That repository is empty. Add a README to it on GitHub, then try again.")

    /** The part on the screen's ground, as Log and status draws it. */
    @Composable private fun OnGround() = Box(Modifier.background(Look.colors.bg).padding(horizontal = Look.space.side)) { DesktopRows(longest, {}) }

    @Test fun picture() {
        compose.shot("desktoprows-full") { OnGround() }
        compose.checkRules()
    }

    @Test fun pictureDark() = compose.shot("desktoprows-full-dark", dark = true) { OnGround() }

    @Test fun pictureLarge() = compose.shot("desktoprows-full-200", textSize = 2f) { OnGround() }
}
