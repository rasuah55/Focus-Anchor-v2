package dev.oneapp.app.ui.note

import android.content.Context
import dev.oneapp.app.AppGraph
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Tables
import dev.oneapp.data.action.CantDo
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Text typed but not saved yet, kept on the phone as files/drafts/<noteId>.txt (N1.6). A killed app leaves it behind;
 * the next start saves it. Written through a temporary file, so a kill in the middle never leaves half a text.
 */
class Drafts(private val dir: File) {
    fun write(noteId: String, text: String) {
        dir.mkdirs()
        val part = File(dir, "$noteId.part")
        part.writeText(text)
        Files.move(part.toPath(), file(noteId).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    fun read(noteId: String): String? = file(noteId).takeIf { it.isFile }?.readText()

    fun delete(noteId: String) {
        file(noteId).delete()
    }

    /** Every draft left behind: note id and text. */
    fun left(): List<Pair<String, String>> = dir.listFiles { f -> f.name.endsWith(".txt") }.orEmpty().map { it.name.removeSuffix(".txt") to it.readText() }

    private fun file(noteId: String) = File(dir, "$noteId.txt")
}

fun drafts(context: Context) = Drafts(File(context.filesDir, "drafts"))

/**
 * Saves every draft a killed app left behind; runs at start. A draft whose note is gone, or that the note can't hold, becomes a new note.
 * A draft is removed only after its text is saved. Saving the same draft twice adds nothing.
 */
suspend fun applyLeftDrafts(graph: AppGraph) {
    val drafts = drafts(graph.context)
    drafts.left().forEach { (id, text) ->
        val saved = graph.store.get(Tables.note, id)
        val edited = saved != null && (saved.text == text || runCatchingCantDo { graph.runner.run(Action.EditNote(id, text)) })
        if (!edited && text.isNotBlank()) graph.runner.run(Action.AddNote(text, id = Ids.from("draft|$id|$text")))
        drafts.delete(id)
    }
}

private inline fun runCatchingCantDo(block: () -> Unit): Boolean = try { block(); true } catch (e: CantDo) { false }
