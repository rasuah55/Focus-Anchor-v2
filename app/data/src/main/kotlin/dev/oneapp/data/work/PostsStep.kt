package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.saysDone
import dev.oneapp.core.posts.PostLikes
import dev.oneapp.core.posts.Section
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The night's step "posts": takes back what may no longer be shown, lets old ideas fade (A1.3), then makes new ones on Tuesday and Friday,
 * and the morning after a project or something I shipped was finished (A1.1). Once a day at most.
 */
class PostsStep(
    private val store: Store, private val settings: SettingsBook, private val status: StatusBook, private val guard: PostGuard,
    private val maker: PostMaker,
) {
    private val db = store.db
    private val clock = store.clock

    suspend fun run(context: StepContext) {
        guard.check()
        fade()
        make(context.day)
    }

    private suspend fun fade() {
        val before = clock.now() - settings.get(Settings.postFadeDays) * DAY_MS
        store.quiet {
            many(Tables.postIdea, "SELECT * FROM post_idea WHERE deletedAt IS NULL AND state = 'NEW'")
                .filter { it.createdAt < before }
                .forEach { put(Tables.postIdea, it.copy(state = PostIdeaState.FADED, decidedAt = now)) }
        }
    }

    private suspend fun make(day: String) {
        val mark = status.get(MARK)
        if (mark?.detail == day) return
        val since = mark?.lastOkAt ?: (clock.now() - DAY_MS)
        val usual = LocalDate.parse(day).dayOfWeek.let { it == DayOfWeek.TUESDAY || it == DayOfWeek.FRIDAY }
        if (!madeAlready(day, mark?.lastOkAt ?: 0) && (usual || finishedSomething(since))) maker.make(null, By.APP)
        // Only after the ideas are saved: a night that failed here tries again with the same news.
        status.ok(MARK, day)
    }

    /** A run cut off after its ideas were saved left their line but no mark; making again would add the next 8. */
    private suspend fun madeAlready(day: String, markedAt: Long): Boolean = db.daoOf(Tables.log).many(
        RoomRawQuery("SELECT * FROM log WHERE \"by\" = 'APP' AND did LIKE 'Came up with %' AND at > ?") { it.bindLong(1, markedAt) },
    ).any { clock.dayOf(it.at) >= LocalDate.parse(day) || it.at > clock.now() - CUT_OFF_MS }

    private suspend fun finishedSomething(since: Long): Boolean {
        suspend fun <T : KeptRow> newer(table: Table<T>, where: String): List<T> = db.daoOf(table).many(
            RoomRawQuery("SELECT * FROM ${table.name} WHERE deletedAt IS NULL AND $where > ?") { it.bindLong(1, since) },
        )
        if (newer(Tables.project, "state = 'FINISHED' AND stateSince").isNotEmpty()) return true
        if (newer(Tables.milestone, "doneAt").isNotEmpty()) return true
        // My own words only: a kept idea says "You finished …", and a saved finding or shared page is about somebody else.
        return newer(Tables.note, "origin NOT IN ('POST_IDEA', 'FINDING', 'ANSWER', 'SHARED') AND createdAt")
            .any { saysDone(it.text, SHIPPED) }
    }

    private companion object {
        const val MARK = "posts:night"
        const val CUT_OFF_MS = 12 * HOUR_MS
        val SHIPPED = Regex("""(?i)(?<![\p{L}\p{N}])(?:finished|shipped|published|launched|released)(?![\p{L}\p{N}])""")
    }
}

/** The digest's section "Ideas for posts" (A1.4), from the ideas still waiting and what I liked before. */
suspend fun ideasSection(store: Store, lastDigestAt: Long): DigestPart? {
    val ideas = store.db.daoOf(Tables.postIdea).many(RoomRawQuery("SELECT * FROM post_idea WHERE deletedAt IS NULL"))
    return Section.of(ideas, lastDigestAt, PostLikes.of(ideas, store.clock.now()))
}
