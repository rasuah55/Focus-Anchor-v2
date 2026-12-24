package dev.oneapp.desktop

import dev.oneapp.core.sync.Envelope

fun main() {
    val key = Envelope.deriveKey("demo", ByteArray(16), 1_000)
    println(String(Envelope.open(key, Envelope.seal(key, "OneApp desktop starts".toByteArray()))))
}
