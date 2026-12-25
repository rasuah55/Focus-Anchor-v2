package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.Source
import dev.oneapp.core.model.SourceState
import dev.oneapp.core.model.SourceKind
import kotlinx.coroutines.flow.Flow

/** A source I picked, as the Following screen lists it. checkedAt = when it was last checked, null when not yet. */
data class PickedSourceRow(val id: String, val title: String, val kind: SourceKind, val checkedAt: Long?, val state: SourceState, val answeredAt: Long)

/** A newsletter that is still read. confirmUrl = its sign-up waits for my Open. */
data class NewsletterRow(val id: String, val title: String, val confirmUrl: String?)

/** What the screens of this area watch. NoteQueries is the example. */
@Dao interface ChannelQueries {
    /** The sources I picked that are still followed, by name. Stopped and binned ones are left out. */
    @Query("""
        SELECT id, title, kind, lastCheckedAt AS checkedAt, state, COALESCE(lastOkAt, createdAt) AS answeredAt FROM source
        WHERE picked = 1 AND kind != 'NEWSLETTER' AND state IN ('ACTIVE', 'BROKEN') AND deletedAt IS NULL
        ORDER BY title COLLATE NOCASE, id""")
    fun picked(): Flow<List<PickedSourceRow>>

    /** They have a block of their own, so picked() leaves them out. */
    @Query("SELECT id, title, confirmUrl FROM source WHERE kind = 'NEWSLETTER' AND state IN ('ACTIVE', 'BROKEN') AND deletedAt IS NULL ORDER BY title COLLATE NOCASE, id")
    fun newsletters(): Flow<List<NewsletterRow>>

    /** The sources that stay broken, followed by me or by a topic's plan. */
    @Query("SELECT * FROM source WHERE state = 'BROKEN' AND deletedAt IS NULL ORDER BY title COLLATE NOCASE, id")
    fun quiet(): Flow<List<Source>>
}
