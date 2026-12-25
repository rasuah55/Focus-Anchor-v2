package dev.oneapp.desktop

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.sync.Ack
import dev.oneapp.core.sync.BatchHead
import dev.oneapp.core.sync.CopyIn
import dev.oneapp.core.sync.CopyPath
import dev.oneapp.core.sync.Export
import dev.oneapp.core.sync.Manifest
import dev.oneapp.core.sync.Readable
import dev.oneapp.core.sync.ZipOut
import kotlinx.serialization.KSerializer
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.ZoneId

private typealias Rows = LinkedHashMap<String, LinkedHashMap<String, Row>>

private const val APP = "desktop"

/** What applying a batch told the desktop to do. */
sealed interface Applied {
    /** The folder has the batch: the phone gets this ack. Also when the batch was applied before. */
    data class Done(val ack: Ack) : Applied

    /** A new phone's first batch has under half the notes the folder has: nothing changes until "Use the new phone". */
    data class Ask(val newNotes: Int, val oldNotes: Int) : Applied

    /** Not now: a part is missing, or the batch doesn't follow on from what the folder holds. */
    data object Wait : Applied
}

/**
 * The desktop's copy of the phone, as files the user can read. [apply] takes one batch and writes it in: every file of the
 * change is first written to .one/stage, the list of moves is kept in .one/commit.json, and only then the moves are made.
 * A kill in the middle is finished by the next call. A file the program did not write is never replaced or deleted:
 * one that is in the way is moved to old/. [step] is called before each move (for tests that cut an apply short).
 */
class Folder(private val dir: File, private val clock: AppClock, private val step: (Int) -> Unit = {}) {
    private val one = File(dir, ".one")
    private val stage = File(one, "stage")
    private val commitFile = File(one, "commit.json")

    /** Applies one batch: head[i] is the header of parts[i], in order. confirmed = "Use the new phone" for a smaller new phone. */
    fun apply(head: List<BatchHead>, parts: List<CopyIn>, confirmed: Boolean = false): Applied {
        one.mkdirs()
        finishCommit()
        if (!complete(head, parts)) return Applied.Wait
        val first = head[0]
        val held = readState(dir)
        val newPhone = held != null && held.phone != first.phone
        if (held != null && !newPhone) {
            if (first.seq <= held.seq) return Applied.Done(ack(first))
            if (first.from > held.upTo) return Applied.Wait
        } else if (first.from != 0L) {
            return Applied.Wait
        }
        val rows = mergedRows(parts, if (first.from == 0L) Rows() else readRows())
        val live = bookOf(rows).notes.count { it.deletedAt == null }
        if (held != null && newPhone && live * 2 < held.notes && !confirmed) return Applied.Ask(live, held.notes)
        stage.deleteRecursively()
        val day = clock.dayOf(first.at).toString()
        commit(Planner(dir, first, parts, rows, newPhone, clock.zone(), day, readmeOf(dir)).plan())
        return Applied.Done(ack(first))
    }

    /** Writes the copy of the folder as one zip for a new phone: manifest.json, data/ and photos/. The file must not exist yet. */
    fun zip(to: File) {
        finishCommit()
        val manifest = ownManifest(dir) ?: throw IOException("The folder has no copy yet")
        if (to.exists()) throw IOException("${to.name} is already there")
        // Beside the target, so the last step is a rename also on another drive; the name is new, so nothing of mine is hit.
        val tmp = File.createTempFile("one-", ".part", to.absoluteFile.parentFile)
        ZipOut(FileOutputStream(tmp)).use { zip ->
            zip.file("manifest.json") { it.write(File(dir, "manifest.json").readBytes()) }
            for (path in manifest.files.keys.sorted()) {
                zip.file(path) { out -> File(dir, path).inputStream().use { it.copyTo(out) } }
            }
        }
        Files.move(tmp.toPath(), to.toPath(), ATOMIC_MOVE)
    }

    /** Whether the phone's copy holds this note, also in its bin: either way the note has reached the phone. */
    fun has(noteId: String): Boolean = readIndex(dir).let { noteId in it.notes || noteId in it.binned }

    /** "at" is the time of the copy the folder now has, not of answering. */
    private fun ack(first: BatchHead): Ack = Ack(first.phone, first.seq, first.upTo, first.at)

    private fun complete(head: List<BatchHead>, parts: List<CopyIn>): Boolean {
        if (head.isEmpty() || head.size != parts.size) return false
        val first = head[0]
        return head.withIndex().all { (i, h) ->
            h.part == i + 1 && h.parts == head.size && h.phone == first.phone && h.seq == first.seq &&
                h.from == first.from && h.upTo == first.upTo
        }
    }

    /** The rows of the base, with each row of the parts that has a rev as high as the row it replaces; then the bin's rows past BIN_DAYS are dropped. */
    private fun mergedRows(parts: List<CopyIn>, base: Rows): Rows {
        for (part in parts) {
            for (table in tablesOf(part)) {
                val map = base.getOrPut(table) { LinkedHashMap() }
                for (row in rowsIn(part, table)) {
                    val before = map[row.id]
                    if (before == null || before.rev <= row.rev) map[row.id] = row
                }
            }
        }
        val cutoff = clock.now() - BIN_DAYS * DAY_MS
        for (map in base.values) map.values.removeAll { row -> row.deletedAt?.let { it < cutoff } == true }
        return base
    }

    /** The rows the folder holds now, from its own data files; a file that isn't listed in the manifest is not read. */
    private fun readRows(): Rows {
        val rows = Rows()
        for (path in ownManifest(dir)?.files?.keys.orEmpty().sorted()) {
            if (!path.startsWith("data/") || !path.endsWith(".jsonl")) continue
            val file = File(dir, path)
            if (!file.isFile) continue
            val map = rows.getOrPut(path.removePrefix("data/").removeSuffix(".jsonl")) { LinkedHashMap() }
            for (line in file.readText(Charsets.UTF_8).split('\n').filter { it.isNotEmpty() }) {
                val row = rowOf(line)
                map[row.id] = row
            }
        }
        return rows
    }

    private fun commit(plan: Plan) {
        writeWhole(commitFile, RowJson.encodeToString(Plan.serializer(), plan))
        run(plan)
        finish()
    }

    /** A commit that was cut short is finished before anything else is done. */
    private fun finishCommit() {
        if (!commitFile.isFile) return
        run(RowJson.decodeFromString(Plan.serializer(), commitFile.readText(Charsets.UTF_8)))
        finish()
    }

    private fun finish() {
        Files.deleteIfExists(commitFile.toPath())
        stage.deleteRecursively()
    }

    private fun run(plan: Plan) {
        plan.ops.forEachIndexed { i, op ->
            step(i)
            when (op.kind) {
                OpKind.MOVE -> move(op, replace = true)
                OpKind.ASIDE -> move(op, replace = false)
                OpKind.DELETE -> delete(op)
            }
        }
    }

    /** A file that is already in place was moved by an earlier run of the same plan: then there is nothing to move. */
    private fun move(op: Op, replace: Boolean) {
        val source = File(dir, op.from)
        if (!source.isFile) return
        val target = File(dir, op.to)
        target.parentFile.mkdirs()
        // A file set aside has a name chosen free: if it is taken now, an earlier run of this plan did this step,
        // and what lies at the source is the new file.
        if (!replace && target.exists()) return
        if (replace) Files.move(source.toPath(), target.toPath(), REPLACE_EXISTING, ATOMIC_MOVE) else Files.move(source.toPath(), target.toPath(), ATOMIC_MOVE)
    }

    /** Only a file of the program's is deleted; a folder is removed only when it is empty. */
    private fun delete(op: Op) {
        val file = File(dir, op.from)
        if (!file.isFile) return
        Files.deleteIfExists(file.toPath())
        val parent = file.parentFile
        if (parent != dir) try { Files.deleteIfExists(parent.toPath()) } catch (e: IOException) { }
    }
}

/**
 * Plans one commit. The new copy goes to .one/stage (mirroring the folder), and the ops say which files move where:
 * the names are chosen here, against what the folder holds, so that a run that is finished later makes the same folder.
 */
private class Planner(
    private val dir: File,
    private val first: BatchHead,
    private val parts: List<CopyIn>,
    rows: Rows,
    private val newPhone: Boolean,
    private val zone: ZoneId,
    private val day: String,
    private val readme: String?,
) {
    private val old = readIndex(dir)
    private val oldFiles: Set<String> = ownManifest(dir)?.files?.keys.orEmpty()
    private val rows: Map<String, Map<String, Row>> = rows
    private val book = bookOf(rows)
    private val taken = LinkedHashSet(filesOf(dir).filter { it !in oldFiles && it !in old.texts })
    private val ops = mutableListOf<Op>()
    private val texts = LinkedHashMap<String, String>()
    private val notes = LinkedHashMap<String, String>()
    private val binned = LinkedHashMap<String, String>()
    private val counts = LinkedHashMap<String, Int>()
    private val files = LinkedHashMap<String, String>()
    private val asides = HashSet<String>()
    private val asideTargets = HashSet<String>()

    fun plan(): Plan {
        placeNotes()
        placeProjects()
        val readmePath = readme ?: uniquePath("Read me.txt", taken)
        texts[readmePath] = READ_ME
        planData()
        planPhotos()
        for ((path, body) in texts) put(path, body)
        // Windows takes two names that differ in case for one file, so such an old name is the new file and stays. Where they are two files, the new one isn't there yet.
        val written = texts.keys.associateBy { it.lowercase() }
        for (path in old.texts) {
            val same = written[path.lowercase()]
            if (same != path && (same == null || !File(dir, same).exists()) && File(dir, path).isFile) ops += Op(OpKind.DELETE, path)
        }
        writeCopyFiles(readmePath)
        return Plan(ops)
    }

    private fun placeNotes() {
        val live = book.notes.filter { it.deletedAt == null }.sortedWith(compareBy({ it.createdAt }, { it.id }))
        for (note in live) {
            val path = Readable.notePath(note, zone, taken).also { taken += it }
            notes[note.id] = path
            texts[path] = Readable.noteFile(note, book, zone)
        }
        val inBin = book.notes.filter { it.deletedAt != null }.sortedWith(compareBy({ it.createdAt }, { it.id }))
        for (note in inBin) {
            val stem = Readable.notePath(note, zone, emptySet()).substringAfterLast('/')
            val path = uniquePath("notes/Deleted/$stem", taken)
            binned[note.id] = path
            texts[path] = Readable.noteFile(note, book, zone)
        }
    }

    private fun placeProjects() {
        for (project in book.projects.filter { it.deletedAt == null }.sortedBy { it.createdAt }) {
            for ((path, body) in Readable.projectFiles(project, book, zone, taken, notes)) {
                texts[path] = body
                taken += path
            }
        }
    }

    private fun planData() {
        val written = LinkedHashMap<String, String>()
        for ((table, map) in rows.filterValues { it.isNotEmpty() }) {
            val path = "data/$table.jsonl"
            val body = map.values.joinToString("") { it.line + "\n" }
            written[path] = body
            counts[table] = map.size
            files[path] = sha(body.toByteArray(Charsets.UTF_8))
        }
        val oldData = oldFiles.filter { it.startsWith("data/") }.toSet()
        // A new phone's copy replaces the old one, which is kept aside whole.
        if (newPhone) for (path in oldData) if (File(dir, path).isFile) aside(path)
        for (path in filesOf(dir).filter { it.startsWith("data/") }) {
            if (path in asides) continue
            if (path in written) {
                if (path !in oldData) aside(path)
            } else if (path in oldData) {
                ops += Op(OpKind.DELETE, path)
            }
        }
        // A new phone's manifest goes with its data; one that isn't ours is never written over.
        if (File(dir, "manifest.json").isFile && (newPhone || readState(dir) == null)) aside("manifest.json")
        for ((path, body) in written) put(path, body)
    }

    /** Stages a text and plans its move, unless the file already holds exactly this. */
    private fun put(path: String, body: String) {
        val target = File(dir, path)
        val bytes = body.toByteArray(Charsets.UTF_8)
        if (path !in asides && target.isFile && target.length() == bytes.size.toLong() && target.readBytes().contentEquals(bytes)) return
        stageText(path, body)
        ops += Op(OpKind.MOVE, stageRel(path), path)
    }

    /** A file in the way that isn't ours goes to old/<day>/, under a name that is not taken. */
    private fun aside(path: String) {
        var to = "old/$day/$path"
        var n = 2
        while (File(dir, to).exists() || to in asideTargets) {
            to = "old/$day $n/$path"
            n++
        }
        asideTargets += to
        asides += path
        ops += Op(OpKind.ASIDE, path, to)
    }

    /** A picture is named by its sha. One that is already there is kept; a picture of another phone's batch is copied in. */
    private fun planPhotos() {
        val wanted = book.photos.map { Readable.photoName(it) }
            .filter { CopyPath.safe("photos/$it") && '/' !in it }
            .distinct()
        for (name in wanted) {
            val path = "photos/$name"
            val target = File(dir, path)
            if (target.isFile) {
                // Another file with this name that is not ours and not this picture is left alone; the note keeps its link.
                if (path in oldFiles || shaOf(target) == name.substringBefore('.')) files[path] = shaOf(target)
                continue
            }
            val copied = parts.any { part ->
                part.open(path)?.use { input -> writeSynced(stageFile(path)) { input.copyTo(it) } } != null
            }
            if (copied) {
                ops += Op(OpKind.MOVE, stageRel(path), path)
                files[path] = shaOf(stageFile(path))
            }
        }
        val wantedPaths = wanted.map { "photos/$it" }.toSet()
        for (path in oldFiles) {
            if (path.startsWith("photos/") && path !in wantedPaths && File(dir, path).isFile) {
                // The old phone's pictures stay with its data.
                if (newPhone) aside(path) else ops += Op(OpKind.DELETE, path)
            }
        }
    }

    private fun writeCopyFiles(readmePath: String) {
        val manifest = Manifest(Export.FORMAT, APP, COPY_SCHEMA, first.at, counts, files)
        stageText("manifest.json", RowJson.encodeToString(Manifest.serializer(), manifest))
        val index = Index(notes = notes, binned = binned, texts = texts.keys.toList(), readme = readmePath)
        stageText("index.json", RowJson.encodeToString(Index.serializer(), index))
        val state = State(first.phone, first.seq, first.upTo, book.notes.count { it.deletedAt == null })
        stageText("state.json", RowJson.encodeToString(State.serializer(), state))
        ops += Op(OpKind.MOVE, stageRel("manifest.json"), "manifest.json")
        ops += Op(OpKind.MOVE, stageRel("index.json"), ".one/index.json")
        ops += Op(OpKind.MOVE, stageRel("state.json"), ".one/state.json")
    }

    private fun stageRel(path: String): String = ".one/stage/$path"

    private fun stageFile(path: String): File {
        require(CopyPath.safe(path)) { "$path is not a path inside the copy" }
        return File(dir, stageRel(path)).also { it.parentFile.mkdirs() }
    }

    private fun stageText(path: String, body: String) {
        writeSynced(stageFile(path)) { it.write(body.toByteArray(Charsets.UTF_8)) }
    }
}

private fun readIndex(dir: File): Index = readJson(File(dir, ".one/index.json"), Index.serializer()) ?: Index()

private fun readState(dir: File): State? = readJson(File(dir, ".one/state.json"), State.serializer())

/** manifest.json, but only when the program wrote it: without state.json a file of that name is not ours. */
private fun ownManifest(dir: File): Manifest? = if (readState(dir) == null) null else readJson(File(dir, "manifest.json"), Manifest.serializer())

private fun readmeOf(dir: File): String? = readIndex(dir).readme

private fun <T> readJson(file: File, serializer: KSerializer<T>): T? =
    if (!file.isFile) null else runCatching { RowJson.decodeFromString(serializer, file.readText(Charsets.UTF_8)) }.getOrNull()

/** Written whole: a temporary file of the program's, then a move over the target. */
private fun writeWhole(target: File, text: String) {
    val tmp = File(target.parentFile, target.name + ".tmp")
    writeSynced(tmp) { it.write(text.toByteArray(Charsets.UTF_8)) }
    Files.move(tmp.toPath(), target.toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
}

/** On the disk before it is renamed into place, so a power cut can't leave an empty file under the right name. */
private fun writeSynced(file: File, write: (FileOutputStream) -> Unit) {
    FileOutputStream(file).use { write(it); it.fd.sync() }
}
