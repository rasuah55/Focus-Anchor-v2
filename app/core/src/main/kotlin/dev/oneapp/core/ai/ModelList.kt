package dev.oneapp.core.ai

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One model at its cheapest allowed provider. Prices are dollars per word-piece. */
data class ModelRow(val id: String, val inUsd: Double, val outUsd: Double) {
    /** The price of my usual work: 9 read for every 2 written. */
    val weight: Double get() = 9 * inUsd + 2 * outUsd
}

/** The models on the list that keeps nothing, and what each costs me at my pace. */
object ModelList {
    /** The base a month at my pace starts from, in rupees, when there are under 7 days of AI spend. */
    const val NEW_BASE = 100.0

    /** Every model some allowed provider serves, at its cheapest such provider, in the list's order. */
    fun models(zdr: String, maxInUsd: Double, maxOutUsd: Double): List<ModelRow> {
        val ids = AiRequest.json.parseToJsonElement(zdr).jsonObject["data"]!!.jsonArray
            .mapNotNull { it.jsonObject["model_id"]?.jsonPrimitive?.content }.distinct()
        val allowed = AiRequest.providers(zdr, ids, maxInUsd, maxOutUsd, emptyList())
        return ids.mapNotNull { id ->
            allowed.filter { it.model == id }.minByOrNull { 9 * it.inUsd + 2 * it.outUsd }?.let { ModelRow(id, it.inUsd, it.outUsd) }
        }
    }

    /** The names of the providers that could be asked at these prices: what I can tick as never to use. */
    fun providerNames(zdr: String, maxInUsd: Double, maxOutUsd: Double): List<String> =
        AiRequest.providers(zdr, models(zdr, maxInUsd, maxOutUsd).map { it.id }, maxInUsd, maxOutUsd, emptyList()).map { it.name }.distinct().sorted()

    /** The base: the AI rupees of the last 30 days, or NEW_BASE while there are under 7 days of AI spend. */
    fun base(aiRupees30: Double, daysWithSpend: Int): Double = if (daysWithSpend < 7) NEW_BASE else aiRupees30

    /** A month at my pace on [model], scaled from [current] (the model in use). Null when [current] is not on the list: not known. */
    fun monthAtPace(model: ModelRow, current: ModelRow?, base: Double): Double? =
        current?.weight?.takeIf { it > 0 }?.let { base * model.weight / it }
}
