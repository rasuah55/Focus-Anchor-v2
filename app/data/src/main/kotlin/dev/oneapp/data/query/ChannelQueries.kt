package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.SourceKind
import kotlinx.coroutines.flow.Flow

/** A source I picked, as the Following screen lists it. checkedAt = when it was last checked, null when not yet. */
data class PickedSourceRow(val id: String, val title: String, val kind: SourceKind, val checkedAt: Long?)

/** What the screens of this area watch. NoteQueries is the example. */
@Dao interface ChannelQueries {
    /** The sources I picked that are still followed, by name. Stopped and binned ones are left out. */
    @Query("""
        SELECT id, title, kind, lastCheckedAt AS checkedAt FROM source
        WHERE picked = 1 AND state IN ('ACTIVE', 'BROKEN') AND deletedAt IS NULL
        ORDER BY title COLLATE NOCASE, id""")
    fun picked(): Flow<List<PickedSourceRow>>
}
