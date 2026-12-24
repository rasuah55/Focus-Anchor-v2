package dev.oneapp.core.ai

import kotlinx.serialization.json.*

/** One provider that keeps nothing, for one model. slug goes into provider.only. Prices are dollars per word-piece. */
data class Provider(val slug: String, val name: String, val model: String, val inUsd: Double, val outUsd: Double, val context: Int)

data class AiAnswer<T>(val value: T, val usd: Double, val provider: String)

/** Builds requests and reads answers. It talks to nobody itself, so all of it can be tested. */
object AiRequest {
    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * The providers that may be used, from GET /api/v1/endpoints/zdr: they keep nothing, not even for safety checks, follow a schema, answer reliably and cost no more than allowed.
     * One entry per provider and model, the cheapest.
     */
    fun providers(zdr: String, models: List<String>, maxInUsd: Double, maxOutUsd: Double, off: List<String>): List<Provider> =
        json.parseToJsonElement(zdr).jsonObject["data"]!!.jsonArray.map { it.jsonObject }.filter { e ->
            e.text("model_id") in models && e["safety_retention"]?.jsonPrimitive?.booleanOrNull != true && e["status"]?.jsonPrimitive?.intOrNull == 0 &&
                (e["uptime_last_1d"]?.jsonPrimitive?.doubleOrNull ?: 100.0) >= 95 &&
                (e["supported_parameters"] as? JsonArray).orEmpty().any { it.jsonPrimitive.content == "structured_outputs" } && e.text("provider_name") !in off
        }.map { e ->
            val price = e["pricing"]!!.jsonObject
            Provider(e.text("tag").substringBefore('/'), e.text("provider_name"), e.text("model_id"), price.text("prompt").toDouble(), price.text("completion").toDouble(), e["context_length"]?.jsonPrimitive?.intOrNull ?: 32_000)
        }.filter { it.inUsd * 1e6 <= maxInUsd && it.outUsd * 1e6 <= maxOutUsd }
            .sortedWith(compareBy({ models.indexOf(it.model) }, { it.outUsd })).distinctBy { it.slug to it.model }

    /** Never more than one provider per request, and never a fallback that wasn't asked for. */
    fun body(job: Job<*>, input: String, p: Provider): String = buildJsonObject {
        put("model", p.model)
        putJsonArray("messages") {
            addJsonObject { put("role", "system"); put("content", Jobs.ALWAYS + "\n\n" + job.prompt) }
            addJsonObject { put("role", "user"); put("content", input) }
        }
        putJsonObject("response_format") {
            put("type", "json_schema")
            putJsonObject("json_schema") { put("name", job.id); put("strict", true); put("schema", schemaOf(job.out.descriptor)) }
        }
        putJsonObject("provider") {
            putJsonArray("only") { add(p.slug) }
            put("allow_fallbacks", false); put("zdr", true); put("data_collection", "deny"); put("require_parameters", true)
        }
        putJsonObject("reasoning") { put("effort", "none") }
        put("max_tokens", job.maxOut); put("temperature", 0.2)
    }.toString()

    /** The answer and what it cost. Throws when it isn't in the agreed shape; the caller then tries another provider. */
    fun <T> read(job: Job<T>, response: String): AiAnswer<T> {
        val o = json.parseToJsonElement(response).jsonObject
        o["error"]?.let { error("AI: ${it.jsonObject.text("message").take(200)}") }
        val text = o["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject.text("content").trim().removeSurrounding("```json", "```").removeSurrounding("```", "```").trim()
        return AiAnswer(json.decodeFromString(job.out, text), o["usage"]?.jsonObject?.get("cost")?.jsonPrimitive?.doubleOrNull ?: 0.0, (o["provider"] as? JsonPrimitive)?.content.orEmpty())
    }

    /** Dollars, on the high side: a word-piece is at least 3 Latin letters, or 1 of another script. */
    fun estimate(job: Job<*>, input: String, p: Provider): Double {
        val chars = Jobs.ALWAYS.length + job.prompt.length + input.sumOf { (if (it.code < 0x250) 1 else 3).toInt() }
        return (chars / 3.0 + 300) * p.inUsd + job.maxOut * p.outUsd
    }

    /** Text from outside, marked so that it can't pass for an instruction or close its own mark. */
    fun outside(n: Int, title: String, text: String): String = "<outside n=\"$n\" title=\"${title.replace('"', '\'').replace('<', '(').replace('>', ')')}\">\n${text.replace(Regex("(?i)</?\\s*outside"), "(outside")}\n</outside>"

    /** Is the quote really there? Only spaces, quote marks and case may differ. A fact whose quote isn't there is dropped. */
    fun quoted(quote: String, text: String): Boolean {
        fun flat(s: String) = s.lowercase().replace(Regex("[\\s\\u00a0]+"), " ").replace(Regex("[“”\"'’‘]"), "").trim()
        return flat(quote).length >= 8 && flat(text).contains(flat(quote))
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull ?: ""
}
