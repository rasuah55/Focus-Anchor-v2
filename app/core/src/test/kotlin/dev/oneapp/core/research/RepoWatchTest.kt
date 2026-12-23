package dev.oneapp.core.research

import dev.oneapp.core.feeds.FeedItem
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RepoWatchTest {
    private val today = LocalDate.of(2026, 12, 22)

    private fun ms(day: String): Long = LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun repo(created: String = "2025-06-01", pushed: String = "2026-12-01", archived: Boolean = false) = RepoInfo(
        name = "ggml-org/llama.cpp", description = null, stars = 90_000, licence = "MIT", archived = archived, fork = false,
        createdAt = ms(created), pushedAt = ms(pushed),
    )

    private fun release(tag: String, day: String, notes: String = "Fixes and new models.") = FeedItem(
        key = tag, url = "https://github.com/ggml-org/llama.cpp/releases/tag/$tag", title = tag, summary = notes, author = null,
        publishedAt = ms(day),
    )

    // I1.2, 1: v1.9.0 then v2.0.0 is big.
    @Test fun aFirstNumberThatWentUpIsABigRelease() {
        val news = RepoWatch.judge(repo(), listOf(release("v2.0.0", "2026-12-15"), release("v1.9.0", "2026-06-01")), today)
        assertEquals(RepoNews("llama.cpp 2.0.0 is out: a big release", null, "release|ggml-org/llama.cpp|v2.0.0"), news)
    }

    // I1.2, 1: v2.0.0 then v2.1.0 is not.
    @Test fun aMinorReleaseIsNotBig() {
        assertNull(RepoWatch.judge(repo(), listOf(release("v2.1.0", "2026-12-15"), release("v2.0.0", "2026-06-01")), today))
    }

    @Test fun breakingInTheNotesMakesItBig() {
        val news = RepoWatch.judge(repo(), listOf(release("v2.1.0", "2026-12-15", "Breaking: the API changed.")), today)
        assertEquals("llama.cpp 2.1.0 is out: a big release", news?.title)
    }

    @Test fun aPreReleaseIsNeverNews() {
        assertNull(RepoWatch.judge(repo(), listOf(release("v3.0.0-rc1", "2026-12-15"), release("v2.1.0", "2026-06-01")), today))
    }

    @Test fun aReleaseOverThirtyDaysOldIsNotNews() {
        assertNull(RepoWatch.judge(repo(), listOf(release("v2.0.0", "2026-10-01"), release("v1.9.0", "2026-06-01")), today))
    }

    @Test fun theTagComesFromTheTitleWhenTheAddressHasNone() {
        val item = FeedItem("k", "https://github.com/ggml-org/llama.cpp/releases", "Release v2.0.0", null, null, ms("2026-12-15"))
        val news = RepoWatch.judge(repo(), listOf(item, release("v1.9.0", "2026-06-01")), today)
        assertEquals("release|ggml-org/llama.cpp|v2.0.0", news?.key)
        assertEquals("llama.cpp 2.0.0 is out: a big release", news?.title)
    }

    // I1.2, 2: made 2024-01-01, changed 2025-11-01, today 2026-12-22: abandoned.
    @Test fun aRepositoryUnchangedForAYearAfterActivityIsAbandoned() {
        val news = RepoWatch.judge(repo(created = "2024-01-01", pushed = "2025-11-01"), emptyList(), today)
        assertEquals(RepoNews("llama.cpp looks abandoned", "No change since November 2025.", "abandoned|ggml-org/llama.cpp"), news)
    }

    @Test fun anArchivedRepositoryIsAbandonedWhateverItsDates() {
        val news = RepoWatch.judge(repo(pushed = "2026-12-01", archived = true), emptyList(), today)
        assertEquals(RepoNews("llama.cpp looks abandoned", "Its owner archived it.", "abandoned|ggml-org/llama.cpp"), news)
    }

    @Test fun aRepositoryWithTooLittleActivityIsNotCalledAbandoned() {
        assertNull(RepoWatch.judge(repo(created = "2025-09-01", pushed = "2025-11-01"), emptyList(), today))
    }

    @Test fun aRecentlyChangedRepositoryIsNotAbandoned() {
        assertNull(RepoWatch.judge(repo(created = "2024-01-01", pushed = "2026-03-02"), emptyList(), today))
    }

    @Test fun aFixForTheOldLineDoesNotHideTheBigRelease() {
        val releases = listOf(release("v1.9.1", "2026-12-18"), release("v2.0.0", "2026-12-15"), release("v1.9.0", "2026-06-01"))
        assertEquals("release|ggml-org/llama.cpp|v2.0.0", RepoWatch.judge(repo(), releases, today)?.key)
    }

    @Test fun aBuildNumberIsNoFirstNumber() {
        assertNull(RepoWatch.judge(repo(), listOf(release("b4501", "2026-12-18"), release("b4500", "2026-12-15")), today))
    }
}
