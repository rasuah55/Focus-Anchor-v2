package dev.oneapp.data

import androidx.room.TypeConverter
import dev.oneapp.core.model.*
import kotlinx.serialization.json.Json

/** Lists and small parts are stored as JSON text. Enums are stored by Room under their names. */
class Converters {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    @TypeConverter fun strings(v: List<String>): String = json.encodeToString(v)
    @TypeConverter fun toStrings(v: String): List<String> = json.decodeFromString(v)
    @TypeConverter fun plan(v: TopicPlan): String = json.encodeToString(v)
    @TypeConverter fun toPlan(v: String): TopicPlan = json.decodeFromString(v)
    @TypeConverter fun facts(v: List<Fact>): String = json.encodeToString(v)
    @TypeConverter fun toFacts(v: String): List<Fact> = json.decodeFromString(v)
    @TypeConverter fun keep(v: KeyFacts): String = json.encodeToString(v)
    @TypeConverter fun toKeep(v: String): KeyFacts = json.decodeFromString(v)
    @TypeConverter fun conditions(v: List<Condition>): String = json.encodeToString(v)
    @TypeConverter fun toConditions(v: String): List<Condition> = json.decodeFromString(v)
    @TypeConverter fun needs(v: List<Need>): String = json.encodeToString(v)
    @TypeConverter fun toNeeds(v: String): List<Need> = json.decodeFromString(v)
    @TypeConverter fun parts(v: List<DigestPart>): String = json.encodeToString(v)
    @TypeConverter fun toParts(v: String): List<DigestPart> = json.decodeFromString(v)
    @TypeConverter fun fits(v: List<PostFit>): String = json.encodeToString(v)
    @TypeConverter fun toFits(v: String): List<PostFit> = json.decodeFromString(v)
    @TypeConverter fun sources(v: List<AnswerSource>): String = json.encodeToString(v)
    @TypeConverter fun toSources(v: String): List<AnswerSource> = json.decodeFromString(v)
}
