package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.Condition
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.OppState
import kotlinx.coroutines.flow.Flow

/** One opportunity as its list shows it: the finding's words, the opportunity's facts. fit = 0 to 1; conditions are judged against my profile. */
data class OppRow(val id: String, val title: String, val what: String, val url: String?, val oppKind: OppKind, val state: OppState,
    val deadline: String?, val where: String?, val remote: Boolean?, val pay: String?, val cost: String?, val fit: Double,
    val conditions: List<Condition>, val topicId: String?)

/** One line of my profile: key, its label, and the value I gave it. */
data class ProfileLine(val key: String, val label: String, val value: String)

/** What the screens of this area watch. NoteQueries is the example. */
@Dao interface OpportunityQueries {
    /** The open ones I might still do whose deadline is near (O2.3): what moves up the digest, read or not. Days are YYYY-MM-DD. */
    @Query("""
        SELECT id FROM opportunity WHERE deletedAt IS NULL AND state IN ('NEW', 'INTERESTED', 'IN_PROGRESS')
            AND deadline >= :today AND deadline <= :until
        ORDER BY deadline, id""")
    fun urgent(today: String, until: String): Flow<List<String>>

    /** Every opportunity I haven't binned, best fit first. The screen sorts and groups them. */
    @Query("""
        SELECT o.id, f.title, f.what, f.url, o.oppKind, o.state, o.deadline, o."where" AS "where", o.remote, o.pay, o.cost, o.fit,
            o.conditions, f.topicId
        FROM opportunity o JOIN finding f ON f.id = o.id AND f.deletedAt IS NULL
        WHERE o.deletedAt IS NULL
        ORDER BY o.fit DESC, o.id""")
    fun list(): Flow<List<OppRow>>

    /** My profile lines that have a value, by key. Binned lines are left out. */
    @Query("SELECT key, label, value FROM profile_fact WHERE deletedAt IS NULL AND state = 'ACTIVE' ORDER BY key")
    fun profile(): Flow<List<ProfileLine>>
}
