package dev.oneapp.data.work

import dev.oneapp.core.FakeNet
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Page
import dev.oneapp.core.model.PageState
import dev.oneapp.core.model.Tables
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.data.RestStore
import dev.oneapp.data.StatusBook
import dev.oneapp.data.memoryStore
import dev.oneapp.data.query.SearchBook
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PageJobTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(RestStore(StatusBook(store.db, clock)), clock) { })
    private var online = true
    private val job = PageJob(store, http) { online }
    private val url = "https://news.example.com/kilns"
    private val article = "<html><head><title>Kilns</title></head><body><article><p>" +
        "Warm air rises through the stack of the kiln, and the lanterns of the workshop are lit each evening while the clay dries slowly on the racks. " +
        "The potters say the cracks come from drying too fast in summer, so they cover the pots with damp cloth overnight and keep the room steady.</p></article></body></html>"

    @After fun close() = store.db.close()

    private suspend fun addPage() = store.quiet { put(Tables.page, Page(id = "p1", url = url, canonicalUrl = url)) }
    private suspend fun page(): Page = store.get(Tables.page, "p1")!!

    @Test fun fourAnswersOf500GiveFailedWithTheFirstSentence() = runTest {
        addPage()
        net.on("news.example.com", "oops", code = 500)
        assertEquals(clock.now() + HOUR_MS, job.run())
        assertEquals("try:1", page().why)
        clock.forward(minutes = 59)
        assertEquals(clock.now() + 1 * 60_000L, job.run())
        assertEquals("try:1", page().why)
        clock.forward(minutes = 1); job.run()
        assertEquals("try:2", page().why)
        clock.forward(hours = 6); job.run()
        assertEquals("try:3", page().why)
        clock.forward(hours = 24)
        assertNull(job.run())
        assertEquals(PageState.FAILED, page().state)
        assertEquals("Couldn't read that page. The link is saved.", page().why)
    }

    @Test fun aMissingPageIsGoneAtOnce() = runTest {
        addPage()
        net.on("news.example.com", "nothing here", code = 404)
        assertNull(job.run())
        assertEquals(PageState.GONE, page().state)
        assertEquals("That page is gone. The link is saved.", page().why)
        assertEquals(url, page().url)
    }

    @Test fun aWordOnlyInThePageTextFindsThePage() = runTest {
        addPage()
        net.on("news.example.com", article)
        job.run()
        assertEquals(PageState.OK, page().state)
        assertEquals(listOf(Kind.PAGE to "p1"), SearchBook(store.db, clock).find("lanterns").map { it.kind to it.refId })
    }

    @Test fun noAnswerIsNotATryAndTheJobAsksToComeBackLater() = runTest {
        addPage()
        net.offline = true
        online = false
        assertEquals(clock.now() + 15 * 60_000L, job.run())
        assertEquals(null, page().why)
        assertEquals(PageState.WAITING, page().state)
        net.offline = false
        online = true
        net.on("news.example.com", article)
        assertNull(job.run())
        assertEquals(PageState.OK, page().state)
    }

    @Test fun aHostThatCannotBeReachedWithInternetIsATry() = runTest {
        addPage()
        net.offline = true
        assertEquals(clock.now() + HOUR_MS, job.run())
        assertEquals("try:1", page().why)
    }

    @Test fun aPageBinnedWhileItWasFetchedStaysBinned() = runTest {
        addPage()
        net.on("news.example.com", article)
        val binsWhileAsked = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            runBlocking { store.quiet { bin(Tables.page, page()) } }
            chain.proceed(chain.request())
        }).addInterceptor(net).build()
        PageJob(store, Http(binsWhileAsked, Pacer(RestStore(StatusBook(store.db, clock)), clock) { })) { true }.run()
        assertNull(store.get(Tables.page, "p1"))
    }

    @Test fun aFileThatIsNotTextKeepsOnlyTheLink() = runTest {
        addPage()
        net.on("news.example.com", "%PDF-1.7 binary", headers = mapOf("Content-Type" to "application/pdf"))
        job.run()
        assertEquals(PageState.FAILED, page().state)
        assertNull(page().text)
    }
}
