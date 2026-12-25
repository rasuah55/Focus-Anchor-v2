package dev.oneapp.data

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.ModelList
import dev.oneapp.core.ai.ModelRow
import dev.oneapp.core.ai.Provider
import dev.oneapp.core.dayOf
import dev.oneapp.core.net.Http
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.temporal.IsoFields

/**
 * Who may be asked: the list of providers that keep nothing, the choice among them, and who is resting.
 * The list and each week's choices are files in `dir`; rests and sensitive use are rows of `status`.
 */
class AiProviders(private val http: Http, private val settings: SettingsBook, private val status: StatusBook, private val clock: AppClock,
    private val dir: File, private val base: String) {
    private val rests = RestStore(status)
    private val listFile = File(dir, "zdr.json")
    private val pinFile = File(dir, "groups.json")

    /** The providers that may be used now, models in the order they are preferred. Empty when no list younger than 7 days can be had. */
    suspend fun usable(): List<Provider> {
        var at = status.get(LIST)?.at?.takeIf { listFile.isFile }
        if (at == null || clock.now() - at >= DAY_MS) fetch()?.let { at = it }
        val age = at?.let { clock.now() - it } ?: return emptyList()
        return if (age <= 7 * DAY_MS) filtered(listFile.readText()).filter { rests.until("ai:${it.slug}").let { end -> end == null || end <= clock.now() } } else emptyList()
    }

    private suspend fun filtered(zdr: String): List<Provider> {
        val models = listOf(settings.get(Settings.aiModel)) + settings.get(Settings.aiSpareModels)
        return try {
            AiRequest.providers(zdr, models.distinct(), settings.get(Settings.aiMaxInUsd), settings.get(Settings.aiMaxOutUsd), settings.get(Settings.aiProvidersOff))
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Fetches and keeps the list, without a key. The time it was fetched, or null when the answer is no list. */
    private suspend fun fetch(): Long? {
        val text = try {
            http.get("$base/api/v1/endpoints/zdr").takeIf { it.ok }?.text
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (text == null || filtered(text).isEmpty()) return null
        save(listFile, text)
        status.ok(LIST)
        return clock.now()
    }

    /**
     * For ordinary things: one group keeps one provider for a week, picked by hash among the 8 cheapest of the first model that has any.
     * For sensitive ones: the provider used longest ago for anything sensitive, never the one used last.
     */
    suspend fun choose(from: List<Provider>, group: String, sensitive: Boolean): Provider? {
        if (sensitive) {
            val used = sensitiveUse()
            val last = used.filterValues { it > 0 }.maxByOrNull { it.value }?.key
            return from.distinctBy { it.slug }.filter { it.slug != last }.minByOrNull { used[it.slug] ?: 0L }
        }
        val model = from.firstOrNull()?.model ?: return null
        val ofModel = from.filter { it.model == model }
        val week = week(clock.now())
        val pinned = pins()["$week|$group"]
        val pool = ofModel.take(8)
        return ofModel.firstOrNull { it.slug == pinned } ?: pool[Math.floorMod("$week|$group".hashCode(), pool.size)]
    }

    /** Marks a provider as the last to get something sensitive. Returns what takes the mark back, for a request that never left. */
    suspend fun markSensitive(slug: String): suspend () -> Unit {
        val used = sensitiveUse()
        val before = used[slug] ?: 0L
        status.ok(SENSITIVE + slug, ((used.values.maxOrNull() ?: 0L) + 1).toString())
        return { status.ok(SENSITIVE + slug, before.toString()) }
    }

    /** Slug → the order of its last sensitive request: the higher, the later. */
    private suspend fun sensitiveUse(): Map<String, Long> = status.all().first().filter { it.id.startsWith(SENSITIVE) }
        .associate { it.id.removePrefix(SENSITIVE) to (it.detail?.toLongOrNull() ?: 0L) }

    suspend fun rest(slug: String) = rests.rest("ai:$slug", clock.now() + HOUR_MS)

    /** Every model the saved list offers, at its cheapest allowed provider. Empty when there is no list yet. */
    suspend fun models(): List<ModelRow> = try {
        ModelList.models(listFile.readText(), settings.get(Settings.aiMaxInUsd), settings.get(Settings.aiMaxOutUsd))
    } catch (e: Exception) {
        emptyList()
    }

    /** The providers in the saved list. Empty when there is no list yet. */
    suspend fun providerNames(): List<String> = try {
        ModelList.providerNames(listFile.readText(), settings.get(Settings.aiMaxInUsd), settings.get(Settings.aiMaxOutUsd))
    } catch (e: Exception) {
        emptyList()
    }

    /** Keeps where a group went this week. Callers take turns. */
    fun went(group: String, sensitive: Boolean, slug: String) {
        val key = (if (sensitive) "s|" else "") + "${week(clock.now())}|$group"
        val kept = LinkedHashMap(pins())
        if (kept[key] == slug) return
        kept.remove(key)
        kept[key] = slug
        save(pinFile, Json.encodeToString(PINS, kept.entries.toList().takeLast(500).associate { it.key to it.value }))
    }

    fun providerFor(group: String, at: Long): String? = pins().let { it["${week(at)}|$group"] ?: it["s|${week(at)}|$group"] }

    private fun pins(): Map<String, String> = try {
        Json.decodeFromString(PINS, pinFile.readText())
    } catch (e: Exception) {
        emptyMap()
    }

    /** Written beside and moved over, so that a crash can't leave half a file. */
    private fun save(file: File, text: String) {
        dir.mkdirs()
        val part = File(dir, file.name + ".part")
        part.writeText(text)
        if (!part.renameTo(file)) {
            file.delete()
            part.renameTo(file)
        }
    }

    private fun week(at: Long): String = clock.dayOf(at).let { "${it.get(IsoFields.WEEK_BASED_YEAR)}-${it.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}" }

    private companion object {
        const val LIST = "ai:list"
        const val SENSITIVE = "ai:sensitive:"
        val PINS = MapSerializer(String.serializer(), String.serializer())
    }
}
