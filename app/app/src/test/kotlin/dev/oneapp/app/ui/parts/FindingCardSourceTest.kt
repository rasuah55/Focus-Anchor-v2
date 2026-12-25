package dev.oneapp.app.ui.parts

import dev.oneapp.app.testGraph
import dev.oneapp.core.model.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** A fact's number on a card leads to the source it came from: Fact.source is that source's position, from 0. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FindingCardSourceTest {
    private val graph = testGraph()

    @After fun close() = graph.db.close()

    @Test fun aFactOfTheSecondSourceShowsTheSecondSource() = runBlocking {
        val f = Finding(id = "f", kind = FindingKind.NEWS, title = "Gold", what = "Gold.", body = "Gold rose.\n\nBanks bought.", foundAt = 0,
            facts = listOf(Fact("Gold rose.", 0, "Gold rose."), Fact("Banks bought.", 1, "Banks bought.")))
        graph.db.daoOf(Tables.finding).add(f)
        listOf("a.in", "b.in").forEachIndexed { i, site ->
            graph.db.daoOf(Tables.findingSource).add(FindingSource(id = site, findingId = "f", position = i, url = "https://$site/x", canonicalUrl = "https://$site/x",
                title = site, site = site))
        }
        val view = findingCard(graph, f, true)
        assertEquals(listOf("a.in", "b.in"), view.card.body.map { piece -> view.card.sources.single { it.position == piece.fact }.site })
        assertEquals("https://b.in/x", view.urls[view.card.body.last().fact])
    }
}
