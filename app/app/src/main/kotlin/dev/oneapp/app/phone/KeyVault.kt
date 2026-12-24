package dev.oneapp.app.phone

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals and opens bytes. The real one is the Android Keystore (KeystoreBox); tests use a fake. */
interface SecretBox {
    fun seal(plain: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray
}

/** AES-GCM with a key that never leaves the Android Keystore. The random IV is written in front of the sealed bytes. */
class KeystoreBox(private val alias: String = "one.keys") : SecretBox {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun open(sealed: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed.copyOfRange(0, IV_BYTES)))
        return cipher.doFinal(sealed.copyOfRange(IV_BYTES, sealed.size))
    }

    private companion object { const val IV_BYTES = 12 }
}

/**
 * The phone's keys: one encrypted file per key, so a backup or a copy of the files never holds one in clear.
 * A file that won't open gives null. Errors never carry a key's text.
 */
class KeyVault(private val dir: File, private val box: SecretBox = KeystoreBox()) : Keys {
    override fun get(name: KeyName): String? {
        val file = fileOf(name)
        if (!file.isFile) return null
        return try {
            box.open(file.readBytes()).toString(Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    /** Saves the key, trimmed. Blank text takes the key away. The file is written under a .part name and then renamed over the old one. */
    fun set(name: KeyName, value: String) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return remove(name)
        dir.mkdirs()
        val part = File(dir, "${fileOf(name).name}.part")
        part.writeBytes(box.seal(trimmed.toByteArray(Charsets.UTF_8)))
        Files.move(part.toPath(), fileOf(name).toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    /** When the key was last saved, 0 when there is none. Tells a newly typed key from the old one without saying anything about it. */
    fun changedAt(name: KeyName): Long = fileOf(name).lastModified()

    fun remove(name: KeyName) {
        fileOf(name).delete()
    }

    private fun fileOf(name: KeyName): File = File(dir, name.name.lowercase())
}
