package dev.oneapp.desktop

import dev.oneapp.core.sync.Book
import dev.oneapp.core.model.KeptRow
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.model.Table
import dev.oneapp.core.model.Tables
import dev.oneapp.core.sync.CopyIn
import dev.oneapp.core.sync.Export
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.security.MessageDigest

/** Days a deleted row is kept in the folder; the same as the setting bin.days. */
const val BIN_DAYS = 30

/** The database version a copy is written in; the same number as Export.check gets from the phone. */
const val COPY_SCHEMA = 1

/** The text of "Read me.txt", written once and never changed by the program. */
const val READ_ME = "Changes you make to these files are written over: notes are only changed on the phone. " +
    "To add a note, use the folder Put new notes here. These files aren't encrypted.\n"

/** What the folder keeps in .one/index.json: the path of each note, the binned notes, and every text file it wrote. */
@Serializable
data class Index(
    val notes: Map<String, String> = emptyMap(),
    val binned: Map<String, String> = emptyMap(),
    val texts: List<String> = emptyList(),
    val readme: String? = null,
)

/** What the folder keeps in .one/state.json: the phone and send last applied, and how many notes were live. */
@Serializable
data class State(val phone: Long, val seq: Long, val upTo: Long, val notes: Int)

/** One file operation of a commit. MOVE replaces its target, ASIDE keeps a file that is not ours, DELETE removes a file of ours. */
@Serializable
enum class OpKind { MOVE, ASIDE, DELETE }

/** Paths are relative to the folder, with "/" between names. "to" is empty for DELETE. */
@Serializable
data class Op(val kind: OpKind, val from: String, val to: String = "")

/** The file operations of one commit, kept in .one/commit.json until all of them are done. */
@Serializable
data class Plan(val ops: List<Op>)

/** A row as it is kept: its line, exactly as it came; its id; its rev and deletedAt as the row says them. */
class Row(val line: String, val id: String, val rev: Long, val deletedAt: Long?, val json: JsonObject?)

/** One row of a table. A line that is not a row keeps its place under a key made of its own text. */
fun rowOf(line: String): Row {
    val json = runCatching { RowJson.parseToJsonElement(line).jsonObject }.getOrNull()
    val id = (json?.get("id") as? JsonPrimitive)?.contentOrNull
    return Row(
        line = line,
        id = id ?: "#" + sha(line),
        rev = (json?.get("rev") as? JsonPrimitive)?.longOrNull ?: 0L,
        deletedAt = (json?.get("deletedAt") as? JsonPrimitive)?.longOrNull,
        json = json,
    )
}

/** The tables of a copy, by name, with the rows of each as they are in the copy. */
fun tablesOf(copy: CopyIn): List<String> = copy.paths()
    .filter { it.startsWith("data/") && it.endsWith(".jsonl") }
    .map { it.removePrefix("data/").removeSuffix(".jsonl") }
    .filter { it.isNotEmpty() && '/' !in it }

/** The rows of the table of the copy, as Row. */
fun rowsIn(copy: CopyIn, table: String): List<Row> = Export.rows(copy, table).map(::rowOf).toList()

/** The rows that decode into the app's own rows; a row that doesn't decode is kept in the copy and left out of the readable files. */
fun <T : KeptRow> decoded(table: Table<T>, rows: Collection<Row>): List<T> =
    rows.mapNotNull { row -> row.json?.let { json -> runCatching { table.fromJson(json) }.getOrNull() } }

/** The book of the readable files, made from the rows of the copy. */
fun bookOf(rows: Map<String, Map<String, Row>>): Book = Book(
    notes = decoded(Tables.note, rows["note"].orEmpty().values),
    photos = decoded(Tables.photo, rows["photo"].orEmpty().values),
    links = decoded(Tables.link, rows["link"].orEmpty().values),
    projects = decoded(Tables.project, rows["project"].orEmpty().values),
    topics = decoded(Tables.topic, rows["topic"].orEmpty().values),
    decisions = decoded(Tables.decision, rows["decision"].orEmpty().values),
    findings = decoded(Tables.finding, rows["finding"].orEmpty().values),
    findingSources = decoded(Tables.findingSource, rows["finding_source"].orEmpty().values),
    tasks = decoded(Tables.task, rows["task"].orEmpty().values),
    pages = decoded(Tables.page, rows["page"].orEmpty().values),
)

/**
 * A name that is not taken yet: path itself, or with " 2", " 3"… before the extension. Taken is compared without case,
 * and a name is taken when it is a file or sits inside a folder of that name. The name chosen is added to taken.
 */
fun uniquePath(path: String, taken: MutableSet<String>): String {
    val dot = path.lastIndexOf('.')
    val hasExt = dot > path.lastIndexOf('/')
    val stem = if (hasExt) path.substring(0, dot) else path
    val ext = if (hasExt) path.substring(dot) else ""
    var out = path
    var n = 2
    while (taken.any { it.equals(out, ignoreCase = true) || it.startsWith("$out/", ignoreCase = true) }) {
        out = "$stem $n$ext"
        n++
    }
    taken += out
    return out
}

/** The files of the folder below dir, as paths with "/", without the folder .one. */
fun filesOf(dir: File): List<String> = dir.walkTopDown()
    .onEnter { it == dir || it.name != ".one" }
    .filter { it.isFile }
    .map { it.relativeTo(dir).invariantSeparatorsPath }
    .toList()

/** The sha256 of a file's bytes, in hex. */
fun shaOf(file: File): String = sha(file.readBytes())

fun sha(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private fun sha(text: String): String = sha(text.toByteArray(Charsets.UTF_8))
