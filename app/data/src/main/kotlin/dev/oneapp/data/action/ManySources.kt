package dev.oneapp.data.action

import androidx.room.RoomRawQuery
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.Choice
import dev.oneapp.core.feeds.FollowList
import dev.oneapp.core.feeds.Listed
import dev.oneapp.core.feeds.SourceFinder
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Urls
import dev.oneapp.data.Store
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** What a list holds for me: what can be followed, the lines that couldn't be read, and how many I follow already. */
class Checked(val found: List<Listed>, val bad: List<String>, val already: Int)

/** What following them did. ids = the sources now followed; missed = the lines where no feed was found. */
class Followed(val line: String, val logId: String?, val ids: List<String>, val missed: List<String>)

/** Following many at once (channels 1): one line in the log, one Undo. */
class ManySources(private val store: Store, private val finder: SourceFinder) {
    /** Only a line that holds a name alone is looked up here; nothing else is asked before my yes. */
    suspend fun check(list: FollowList): Checked {
        val mine = all().filter { it.deletedAt == null && it.picked && it.state != SourceState.STOPPED }
        val feeds = mine.map { Urls.feed(it.address) }.toSet()
        val homes = mine.mapNotNull { it.home?.let(Urls::feed) }.toSet()
        val bad = list.bad.toMutableList()
        val found = ArrayList<Listed>()
        var already = 0
        for (entry in list.entries) {
            var e = entry
            if (e.name) {
                val answer = finder.find(e.address)
                val choice = answer.choices.firstOrNull()
                if (choice == null) {
                    bad += answer.message?.let { "${e.line}: $it" } ?: e.line
                    continue
                }
                e = from(choice, e.line)
            }
            val address = Urls.feed(e.address)
            if (address in feeds || !e.feed && address in homes) already++ else found += e
        }
        return Checked(found.distinctBy { Urls.feed(it.address) }, bad, already)
    }

    /** After my yes: an address that isn't a feed itself is looked into, a few at a time; then all of them are kept as one. */
    suspend fun follow(chosen: List<Listed>): Followed {
        val missed = ArrayList<String>()
        val ready = ArrayList<Listed>()
        for (few in chosen.chunked(AT_ONCE)) {
            coroutineScope {
                few.map { e -> async { e to if (e.feed) e else finder.find(e.address).choices.firstOrNull()?.let { from(it, e.line) } } }.awaitAll()
            }.forEach { (asked, got) -> if (got == null) missed += asked.line else ready += got }
        }
        val wanted = ready.distinctBy { Urls.feed(it.address) }
        if (wanted.isEmpty()) return Followed("I couldn't find a feed there.", null, emptyList(), missed)
        val ids = ArrayList<String>()
        var line = ""
        val log = store.write(By.ME, Action.BringIn("sources", wanted.size)) {
            ids.clear()
            // By feed: a ready plan's source has an id of its own, and an address is kept only once.
            val kept = many(Tables.source, "SELECT * FROM source").associateBy { Urls.feed(it.address) }
            for (e in wanted) {
                val old = kept[Urls.feed(e.address)]
                if (old != null && old.deletedAt == null && old.picked && old.state == SourceState.ACTIVE) continue
                val new = old ?: Source(id = Ids.from("source|" + e.address), kind = e.kind ?: SourceKind.FEED, title = e.title ?: Urls.site(e.address),
                    address = e.address, home = e.home, createdAt = now)
                put(Tables.source, new.copy(picked = true, state = SourceState.ACTIVE, deletedAt = null))
                ids += new.id
            }
            line = if (ids.size == 1) "Followed 1 source" else "Followed ${ids.size} sources"
            did = line
        }
        return Followed(if (ids.isEmpty()) "You follow all of these already." else line, log, ids, missed)
    }

    private fun from(c: Choice, line: String) = Listed(c.address, line, c.title, c.kind, c.home, feed = true)

    private suspend fun all(): List<Source> = store.db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source"))

    private companion object { const val AT_ONCE = 4 }
}
