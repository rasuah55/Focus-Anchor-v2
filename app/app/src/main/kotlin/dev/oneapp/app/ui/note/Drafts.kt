package dev.oneapp.app.ui.note

import java.io.File

/**
 * Text typed but not saved yet, kept on the phone as files/drafts/<noteId>.txt (N1.6). A killed app leaves it behind;
 * the next start saves it. Written through a temporary file, so a kill in the middle never leaves half a text.
 */
class Drafts(private val dir: File) {
    fun write(noteId: String, text: String) {
        dir.mkdirs()
        val part = File(dir, "$noteId.part")
        part.writeText(text)
        part.renameTo(file(noteId))
    }

    fun read(noteId: String): String? = file(noteId).takeIf { it.isFile }?.readText()

    fun delete(noteId: String) {
        file(noteId).delete()
    }

    /** Every draft left behind: note id and text. */
    fun left(): List<Pair<String, String>> = dir.listFiles { f -> f.name.endsWith(".txt") }.orEmpty().map { it.name.removeSuffix(".txt") to it.readText() }

    private fun file(noteId: String) = File(dir, "$noteId.txt")
}
