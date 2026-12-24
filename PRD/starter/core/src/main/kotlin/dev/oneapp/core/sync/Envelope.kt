package dev.oneapp.core.sync

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** File layout: magic "ONE1" (4 bytes), iv (12 bytes), then AES-256-GCM of the gzipped bytes (tag at the end). */
object Envelope {
    private val MAGIC = "ONE1".toByteArray(Charsets.US_ASCII)
    private val AAD = "oneapp-envelope-v1".toByteArray(Charsets.US_ASCII)

    fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun seal(key: ByteArray, plain: ByteArray, random: SecureRandom = SecureRandom()): ByteArray {
        val iv = ByteArray(12).also(random::nextBytes)
        val zipped = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(plain) } }.toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(AAD)
        return MAGIC + iv + cipher.doFinal(zipped)
    }

    fun open(key: ByteArray, sealed: ByteArray): ByteArray {
        require(sealed.size > 32 && sealed.copyOfRange(0, 4).contentEquals(MAGIC)) { "Not a OneApp envelope" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, sealed.copyOfRange(4, 16)))
        cipher.updateAAD(AAD)
        val zipped = cipher.doFinal(sealed.copyOfRange(16, sealed.size))
        return GZIPInputStream(ByteArrayInputStream(zipped)).use { it.readBytes() }
    }
}
