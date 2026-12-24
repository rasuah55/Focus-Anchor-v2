package dev.oneapp.app.phone

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.webkit.MimeTypeMap
import dev.oneapp.core.sync.CopyPath
import dev.oneapp.data.work.Folder
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * The folder I picked (N3.2), through Android's document tree. The grant was kept when it was picked. A listing is read once and kept
 * up to date, so make a new one for each run.
 */
class BackupFolder(context: Context, private val tree: Uri) : Folder {
    private class Doc(val id: String, val name: String, val folder: Boolean)

    private val resolver: ContentResolver = context.contentResolver
    private val listed = HashMap<String, MutableMap<String, Doc>>()

    private fun root() = DocumentsContract.getTreeDocumentId(tree)
    private fun uri(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    private fun children(id: String): MutableMap<String, Doc> = listed[id] ?: run {
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        val found = LinkedHashMap<String, Doc>()
        val cursor = resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), columns, null as Bundle?, null)
            ?: throw IOException("The folder can't be read")
        cursor.use {
            while (it.moveToNext()) found[it.getString(1)] = Doc(it.getString(0), it.getString(1), it.getString(2) == Document.MIME_TYPE_DIR)
        }
        found.also { listed[id] = it }
    }

    /** The folder a path's parts lead to, or null when one isn't there and isn't to be made. */
    private fun dir(parts: List<String>, make: Boolean): String? {
        var id = root()
        for (part in parts) {
            val next = children(id)[part] ?: if (make) create(id, part, Document.MIME_TYPE_DIR) else return null
            if (!next.folder) throw IOException("A file is where a folder should be")
            id = next.id
        }
        return id
    }

    private fun create(parent: String, name: String, mime: String): Doc {
        val made = DocumentsContract.createDocument(resolver, uri(parent), mime, name) ?: throw IOException("Couldn't make a file in the folder")
        val folder = mime == Document.MIME_TYPE_DIR
        return Doc(DocumentsContract.getDocumentId(made), name, folder).also { children(parent)[name] = it }
    }

    private fun find(path: String): Doc? {
        if (!CopyPath.safe(path)) return null
        val parts = path.split("/")
        val parent = dir(parts.dropLast(1), make = false) ?: return null
        return children(parent)[parts.last()]
    }

    override fun paths(): List<String> {
        listed.clear()
        val out = mutableListOf<String>()
        fun walk(id: String, prefix: String) {
            for (doc in children(id).values.toList()) {
                if (doc.folder) walk(doc.id, "$prefix${doc.name}/") else out += prefix + doc.name
            }
        }
        walk(root(), "")
        return out.filter(CopyPath::safe)
    }

    override fun open(path: String): InputStream? {
        val doc = find(path)?.takeIf { !it.folder } ?: return null
        return resolver.openInputStream(uri(doc.id))
    }

    override fun file(path: String, write: (OutputStream) -> Unit) {
        require(CopyPath.safe(path)) { "$path is not a path inside the folder" }
        val parts = path.split("/")
        val name = parts.last()
        val parent = dir(parts.dropLast(1), make = true)!!
        val there = children(parent)
        // The phone's storage takes "a.md" and "A.md" for one file, and would name the second "A (1).md".
        if (name !in there) there.keys.firstOrNull { it.equals(name, ignoreCase = true) }?.let { remove(parent, it) }
        val doc = there[name] ?: create(parent, name, mimeOf(name))
        val stream = resolver.openOutputStream(uri(doc.id), "wt") ?: throw IOException("Couldn't write into the folder")
        stream.use(write)
    }

    /** The type the storage expects for the name's ending; with any other it would add an ending of its own. */
    private fun mimeOf(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    override fun rename(from: String, to: String) {
        require(from.substringBeforeLast('/', "") == to.substringBeforeLast('/', "")) { "rename stays in one folder" }
        val doc = find(from) ?: throw IOException("Nothing there to rename")
        val parts = to.split("/")
        val parent = dir(parts.dropLast(1), make = false)!!
        val renamed = DocumentsContract.renameDocument(resolver, uri(doc.id), parts.last()) ?: doc.let { uri(it.id) }
        children(parent).remove(doc.name)
        children(parent)[parts.last()] = Doc(DocumentsContract.getDocumentId(renamed), parts.last(), doc.folder)
    }

    override fun delete(path: String) {
        val parts = path.split("/")
        val parent = dir(parts.dropLast(1), make = false) ?: return
        if (parts.last() in children(parent)) remove(parent, parts.last())
    }

    private fun remove(parent: String, name: String) {
        val doc = children(parent).getValue(name)
        if (!DocumentsContract.deleteDocument(resolver, uri(doc.id))) throw IOException("Couldn't delete from the folder")
        children(parent).remove(name)
    }
}
