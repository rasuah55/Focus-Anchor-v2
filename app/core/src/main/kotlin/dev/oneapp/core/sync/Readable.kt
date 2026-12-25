package dev.oneapp.core.sync

import dev.oneapp.core.feeds.FollowLists
import dev.oneapp.core.model.Decision
import dev.oneapp.core.notes.NoteTags
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingSource
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Link
import dev.oneapp.core.model.LinkRole
import dev.oneapp.core.model.LinkState
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Page
import dev.oneapp.core.model.Photo
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Source
import dev.oneapp.core.model.SourceRole
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.Topic
import dev.oneapp.core.text.Urls
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The rows the readable files are made from. Binned rows are in it; Readable.files leaves them out. */
class Book(
    val notes: List<Note>,
    val photos: List<Photo>,
    val links: List<Link>,
    val projects: List<Project>,
    val topics: List<Topic>,
    val decisions: List<Decision>,
    val findings: List<Finding>,
    val findingSources: List<FindingSource>,
    val tasks: List<Task>,
    val pages: List<Page> = emptyList(),
    val sources: List<Source> = emptyList(),
)

/**
 * The files for reading in any other program: a note as Markdown, a project as three files. Never read back.
 * Names are unique, also when they differ only in upper or lower case, and no name leaves its folder.
 */
object Readable {
    private val UNSAFE = Regex("[\\\\/:*?\"<>|]")
    private val CONTROL = Regex("\\p{Cntrl}")
    /** Names Windows keeps for itself; a folder can't be called that where the desktop's copy is read. */
    private val RESERVED = Regex("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?")

    /** The file name of a photo in photos/: its sha and extension. */
    fun photoName(photo: Photo): String = if (photo.ext.isEmpty()) photo.sha else "${photo.sha}.${photo.ext}"

    /** notes/<year>/<day> <first 60 characters of the title or first line>.md, with " 2", " 3"… added while the name is taken. */
    fun notePath(note: Note, zone: ZoneId, taken: Set<String>): String {
        val day = dayOfMillis(note.createdAt, zone)
        val stem = listOf(day.toString(), clean(headOf(note))).filter { it.isNotEmpty() }.joinToString(" ")
        return free("notes/${day.year}", stem, ".md", taken)
    }

    /** The note's file: a few lines of facts between "---", then the text word for word, then its photos, then its saved pages. */
    fun noteFile(note: Note, book: Book, zone: ZoneId): String {
        val links = book.links.filter {
            it.deletedAt == null && it.state == LinkState.ACTIVE && it.role == LinkRole.IN && it.fromKind == Kind.NOTE && it.fromId == note.id
        }
        val projects = links.filter { it.toKind == Kind.PROJECT }
            .mapNotNull { link -> book.projects.firstOrNull { it.id == link.toId && it.deletedAt == null }?.title }
        val topics = links.filter { it.toKind == Kind.TOPIC }
            .mapNotNull { link -> book.topics.firstOrNull { it.id == link.toId && it.deletedAt == null }?.title }
        val photos = book.photos.filter { it.noteId == note.id && it.deletedAt == null }.sortedBy { it.position }
        return buildString {
            append("---\n")
            append("date: ").append(dayOfMillis(note.createdAt, zone)).append('\n')
            if (projects.isNotEmpty()) append("projects: ").append(projects.joinToString(", ")).append('\n')
            if (topics.isNotEmpty()) append("topics: ").append(topics.joinToString(", ")).append('\n')
            NoteTags.labels(note.tags).takeIf { it.isNotEmpty() }?.let { append("tags: ").append(it.joinToString(", ")).append('\n') }
            if (note.sensitive) append("sensitive: yes\n")
            append("---\n\n")
            append(note.text)
            for (photo in photos) append("\n\n![](../../photos/").append(photoName(photo)).append(')')
            for (page in pagesOf(note, book)) {
                append("\n\n## Saved page: ").append(page.title?.replace(CONTROL, " ")?.takeIf { it.isNotBlank() } ?: Urls.site(page.url))
                append('\n').append(page.url)
                page.text?.takeIf { it.isNotBlank() }?.let { append("\n\n").append(it) }
            }
            append('\n')
        }
    }

    /** The note's saved pages, each once, in the order their addresses stand in the text. */
    private fun pagesOf(note: Note, book: Book): List<Page> {
        val ids = book.links.filter { it.deletedAt == null && it.state == LinkState.ACTIVE && it.role == LinkRole.HAS_PAGE && it.fromId == note.id }
            .map { it.toId }.toSet()
        return Urls.inOrder(book.pages.filter { it.deletedAt == null && it.id in ids }.sortedBy { it.id }, note.text) { it.url }
    }

    /** The path of every live note's file, by note id. The same book gives the same paths, so a project can link to them. */
    fun notePaths(book: Book, zone: ZoneId): Map<String, String> {
        val taken = HashSet<String>()
        return book.notes.filter { it.deletedAt == null }.sortedWith(compareBy({ it.createdAt }, { it.id }))
            .associate { note -> note.id to notePath(note, zone, taken).also { taken.add(it) } }
    }

    /** A project's folder projects/<title>, with its file named after it, decisions.md and findings.md. */
    fun projectFiles(
        project: Project, book: Book, zone: ZoneId, taken: Set<String> = emptySet(), notes: Map<String, String> = notePaths(book, zone),
    ): Map<String, String> {
        val title = clean(project.title).ifEmpty { "Untitled" }
        val folder = free("projects", if (RESERVED.matches(title)) "_$title" else title, "", taken)
        val name = folder.substringAfterLast('/')
        return linkedMapOf(
            "$folder/$name.md" to projectText(project, book, zone, notes),
            "$folder/decisions.md" to decisionsText(project, book, zone),
            "$folder/findings.md" to findingsText(project, book, zone),
        )
    }

    /** Every readable file of the copy: each live note and each live project. Binned rows are left out. */
    fun files(book: Book, zone: ZoneId): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val notes = notePaths(book, zone)
        val byId = book.notes.associateBy { it.id }
        for ((id, path) in notes) out[path] = noteFile(byId.getValue(id), book, zone)
        for (project in book.projects.filter { it.deletedAt == null }.sortedBy { it.createdAt }) {
            out.putAll(projectFiles(project, book, zone, out.keys, notes))
        }
        FollowLists.opml(book.sources)?.let { out["following.opml"] = it }
        return out
    }

    private fun projectText(p: Project, book: Book, zone: ZoneId, paths: Map<String, String>): String = buildString {
        append("# ").append(p.title).append("\n\n")
        p.purpose?.let { append("Purpose: ").append(it).append('\n') }
        append("State: ").append(p.state.name.lowercase()).append(" since ").append(dayOfMillis(p.stateSince, zone)).append('\n')
        p.nextStep?.let { append("Next step: ").append(it).append('\n') }
        p.endReason?.let { append("Ended because: ").append(it).append('\n') }
        if (p.names.isNotEmpty()) append("Other names: ").append(p.names.joinToString(", ")).append('\n')
        append("\n## Tasks\n")
        for (task in book.tasks.filter { it.projectId == p.id && it.deletedAt == null }.sortedBy { it.position }) {
            append("- [").append(if (task.state == TaskState.DONE) 'x' else ' ').append("] ").append(task.text)
            if (task.state == TaskState.DROPPED) append(" (dropped)")
            append('\n')
        }
        append("\n## Notes\n")
        for (note in linkedNotes(p, book)) {
            val name = headOf(note).ifEmpty { "Untitled note" }.replace("[", "(").replace("]", ")")
            append("- [").append(name).append("](<../../").append(paths[note.id]).append(">) · ").append(dayOfMillis(note.createdAt, zone)).append('\n')
        }
    }

    private fun decisionsText(p: Project, book: Book, zone: ZoneId): String = buildString {
        for (d in book.decisions.filter { it.projectId == p.id && it.deletedAt == null }.sortedBy { it.decidedAt }) {
            append("## ").append(d.choice).append('\n')
            append("Decided: ").append(dayOfMillis(d.decidedAt, zone)).append(" · ").append(d.state.name.lowercase()).append('\n')
            d.reason?.let { append("Reason: ").append(it).append('\n') }
            if (d.rejected.isNotEmpty()) append("Rejected: ").append(d.rejected.joinToString("; ")).append('\n')
            if (d.leansOn.isNotEmpty()) append("Leans on: ").append(d.leansOn.joinToString("; ")).append('\n')
            append('\n')
        }
    }

    private fun findingsText(p: Project, book: Book, zone: ZoneId): String = buildString {
        val ids = book.links.filter {
            it.deletedAt == null && it.state == LinkState.ACTIVE && it.role == LinkRole.HELPS &&
                it.fromKind == Kind.FINDING && it.toKind == Kind.PROJECT && it.toId == p.id
        }.map { it.fromId }.toSet()
        for (f in book.findings.filter { it.deletedAt == null && it.id in ids }.sortedBy { it.foundAt }) {
            append("## ").append(f.title).append('\n')
            append("Found: ").append(dayOfMillis(f.foundAt, zone)).append('\n')
            append(f.what).append('\n')
            f.whyMe?.let { append("Why it matters: ").append(it).append('\n') }
            val url = book.findingSources.firstOrNull { it.findingId == f.id && it.role == SourceRole.MAIN && it.deletedAt == null }?.url ?: f.url
            url?.let { append("Link: ").append(it).append('\n') }
            append('\n')
        }
    }

    private fun linkedNotes(p: Project, book: Book): List<Note> {
        val ids = book.links.filter {
            it.deletedAt == null && it.state == LinkState.ACTIVE && it.role == LinkRole.IN &&
                it.fromKind == Kind.NOTE && it.toKind == Kind.PROJECT && it.toId == p.id
        }.map { it.fromId }.toSet()
        return book.notes.filter { it.deletedAt == null && it.id in ids }.sortedBy { it.createdAt }
    }

    /** dir/stem.ext, or with " 2", " 3"… before the ext, when no name of taken is that path or sits inside it (ignoring case). */
    private fun free(dir: String, stem: String, ext: String, taken: Set<String>): String {
        fun clashes(candidate: String): Boolean = taken.any { it.equals(candidate, ignoreCase = true) || it.startsWith("$candidate/", ignoreCase = true) }
        var path = "$dir/$stem$ext"
        var n = 2
        while (clashes(path)) {
            path = "$dir/$stem $n$ext"
            n++
        }
        return path
    }

    /** A name for a file or folder: at most 60 characters, no \ / : * ? " < > |, no ending dots or spaces. */
    private fun clean(text: String): String = text.take(60)
        .let { if (it.isNotEmpty() && it.last().isHighSurrogate()) it.dropLast(1) else it }
        .replace(CONTROL, " ")
        .replace(UNSAFE, "")
        .trim()
        .trimEnd('.', ' ')
        .trimEnd { it == '.' || it == ' ' }

    private fun headOf(note: Note): String =
        (note.title?.takeIf { it.isNotBlank() } ?: note.text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()).trim()

    private fun dayOfMillis(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
}
