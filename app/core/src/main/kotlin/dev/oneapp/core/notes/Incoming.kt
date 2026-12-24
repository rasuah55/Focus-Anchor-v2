package dev.oneapp.core.notes

import dev.oneapp.core.model.NoteOrigin

/**
 * A note as an outside file gives it, before it is saved. The same [key] is the same note,
 * so importing it twice adds nothing.
 */
data class Incoming(
    val key: String,            // "keep:<usec>" or "fa:<uid>"
    val title: String?,
    val text: String,           // Markdown, word for word
    val createdAt: Long,        // milliseconds
    val updatedAt: Long,
    val tags: List<String>,
    val summary: String?,
    val photos: List<String>,   // names as the file writes them; match() finds the file in the zip
    val projectId: String?,
    val origin: NoteOrigin,
    val was: String? = null)    // "Was: growing · Photo book": what only the old app's fields said, to become the note's last line
