package dev.oneapp.app.phone

import dev.oneapp.core.net.KeyName
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeyVaultTest {
    @get:Rule val folder = TemporaryFolder()

    /** A stand-in for the Keystore: scrambles the bytes, so a file written through it holds no readable text. */
    private class FakeBox : SecretBox {
        override fun seal(plain: ByteArray): ByteArray = ByteArray(plain.size) { (plain[it].toInt() xor 0x5A).toByte() }
        override fun open(sealed: ByteArray): ByteArray = seal(sealed)
    }

    private val dir: File get() = File(folder.root, "keys")
    private fun vault(box: SecretBox = FakeBox()) = KeyVault(dir, box)

    @Test fun aSavedKeyReadsBackTrimmed() {
        vault().set(KeyName.OPENROUTER, "  SECRET-9f3k-openrouter \n")
        assertEquals("SECRET-9f3k-openrouter", vault().get(KeyName.OPENROUTER))
    }

    @Test fun noFileHoldsAKeyInClearAndEveryKeyReadsBack() {
        val saved = vault()
        KeyName.entries.forEach { saved.set(it, "SECRET-9f3k-${it.name.lowercase()}") }
        val files = dir.listFiles().orEmpty()
        assertEquals(KeyName.entries.size, files.size, "one file per key")
        files.forEach { assertFalse(it.readBytes().toString(Charsets.ISO_8859_1).contains("SECRET-9f3k"), "${it.name} holds a key in clear") }
        KeyName.entries.forEach { assertEquals("SECRET-9f3k-${it.name.lowercase()}", vault().get(it)) }
    }

    @Test fun noPartFileIsLeftBehind() {
        vault().set(KeyName.EXA, "SECRET-9f3k-exa")
        assertEquals(listOf("exa"), dir.list().orEmpty().toList())
    }

    @Test fun aNewKeyReplacesTheOldOne() {
        val v = vault()
        v.set(KeyName.TAVILY, "SECRET-9f3k-old")
        v.set(KeyName.TAVILY, "SECRET-9f3k-new")
        assertEquals("SECRET-9f3k-new", vault().get(KeyName.TAVILY))
    }

    @Test fun aMissingKeyIsNull() {
        assertNull(vault().get(KeyName.BRAVE))
    }

    @Test fun aFileThatWontOpenGivesNull() {
        vault().set(KeyName.GITHUB, "SECRET-9f3k-github")
        val broken = object : SecretBox {
            override fun seal(plain: ByteArray): ByteArray = plain
            override fun open(sealed: ByteArray): ByteArray = throw IOException("bad tag")
        }
        assertNull(vault(broken).get(KeyName.GITHUB))
    }

    @Test fun removeTakesTheKeyAway() {
        val v = vault()
        v.set(KeyName.MAIL_PASSWORD, "SECRET-9f3k-mail")
        v.remove(KeyName.MAIL_PASSWORD)
        assertNull(vault().get(KeyName.MAIL_PASSWORD))
        assertEquals(emptyList(), dir.list().orEmpty().toList())
    }

    @Test fun aBlankKeyTakesTheKeyAway() {
        val v = vault()
        v.set(KeyName.EXA, "SECRET-9f3k-exa")
        v.set(KeyName.EXA, "   ")
        assertNull(vault().get(KeyName.EXA))
    }
}
