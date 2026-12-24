package dev.oneapp.core.ai

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.*

/** The JSON schema of an answer, made from its class, so the two can't drift apart. Strict: every field is there, null when unknown, and nothing else. */
@OptIn(ExperimentalSerializationApi::class)
fun schemaOf(d: SerialDescriptor): JsonObject = buildJsonObject {
    fun type(name: String) { if (d.isNullable) putJsonArray("type") { add(name); add("null") } else put("type", name) }
    when (val kind = d.kind) {
        PrimitiveKind.STRING -> type("string")
        PrimitiveKind.BOOLEAN -> type("boolean")
        PrimitiveKind.INT, PrimitiveKind.LONG -> type("integer")
        PrimitiveKind.DOUBLE, PrimitiveKind.FLOAT -> type("number")
        SerialKind.ENUM -> { type("string"); putJsonArray("enum") { d.elementNames.forEach { add(it) }; if (d.isNullable) add(JsonNull) } }
        StructureKind.LIST -> { type("array"); put("items", schemaOf(d.getElementDescriptor(0))) }
        StructureKind.CLASS -> {
            type("object"); put("additionalProperties", false)
            putJsonObject("properties") { repeat(d.elementsCount) { put(d.getElementName(it), schemaOf(d.getElementDescriptor(it))) } }
            putJsonArray("required") { d.elementNames.forEach { add(it) } }
        }
        else -> error("Not for AI answers: $kind")
    }
}
