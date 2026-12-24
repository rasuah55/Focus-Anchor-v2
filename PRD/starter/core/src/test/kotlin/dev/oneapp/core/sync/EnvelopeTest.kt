package dev.oneapp.core.sync

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFails

class EnvelopeTest {
    private val key = Envelope.deriveKey("correct horse battery staple", ByteArray(16) { 7 }, 1_000)

    @Test fun roundTrip() {
        val text = "नमस्ते ₹2,000 – one app".toByteArray()
        assertContentEquals(text, Envelope.open(key, Envelope.seal(key, text)))
    }

    @Test fun wrongKeyFails() {
        val other = Envelope.deriveKey("wrong", ByteArray(16) { 7 }, 1_000)
        assertFails { Envelope.open(other, Envelope.seal(key, "x".toByteArray())) }
    }
}
