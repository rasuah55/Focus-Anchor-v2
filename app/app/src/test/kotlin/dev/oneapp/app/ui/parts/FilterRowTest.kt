package dev.oneapp.app.ui.parts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.oneapp.app.shot
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.digest.Listing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.test.assertEquals

/** F1.1 in the chip row: the chips in view, a set filter shows as selected, Clear filters, and a choice taps on and off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class FilterRowTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.parse("2027-01-05")
    private val places = FilterPlaces(
        topics = listOf(FilterPlace("photo", "Photo book"), FilterPlace("gold", "What moves gold")),
        sources = listOf(FilterPlace("rbi", "rbi.org.in")),
    )

    @Composable private fun Shelf(filter: Filter, use: Map<FilterKey, Int> = emptyMap(), on: (Filter) -> Unit = {}) =
        Column(Modifier.fillMaxSize().padding(Look.space.side)) { FilterRow(filter, Listing.FINDINGS, places, on, today, use) }

    @Test fun twoFiltersSetShowAsSelectedChips() {
        compose.shot("filter-row-two-set") { Shelf(Filter(topicId = "photo", opened = false)) }
        compose.onNodeWithText("Photo book").assertIsSelected().assertHeightIsAtLeast(48.dp).assertHasClickAction()
        compose.onNodeWithText("Not opened").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Clear filters").assertIsDisplayed()
    }

    @Test fun aSourceUsedOnFourDaysGetsItsChip() {
        compose.setContent { OneTheme { Shelf(Filter(), use = mapOf(FilterKey.SOURCE to 4)) } }
        compose.onNodeWithText("Source").assertIsDisplayed()
    }

    @Test fun filterOffersTheRestAndAChoiceSetsIt() {
        val events = mutableListOf<Filter>()
        compose.setContent { OneTheme { Shelf(Filter(), on = { events += it }) } }
        compose.onNodeWithText("Filter").performClick()
        compose.onNodeWithText("Last 7 days").performClick()
        assertEquals(listOf(Filter(from = today.minusDays(7))), events)
    }

    @Test fun clearFiltersTakesEverythingOff() {
        val events = mutableListOf<Filter>()
        compose.setContent { OneTheme { Shelf(Filter(topicId = "photo"), on = { events += it }) } }
        compose.onNodeWithText("Clear filters").performClick()
        assertEquals(listOf(Filter()), events)
    }

    @Test fun aChoiceTappedAgainIsTakenOff() {
        val events = mutableListOf<Filter>()
        compose.setContent { OneTheme { Shelf(Filter(opened = false), on = { events += it }) } }
        compose.onNodeWithText("Not opened").performClick()
        compose.onAllNodesWithText("Not opened")[1].performClick()
        assertEquals(listOf(Filter()), events)
    }

    @Test fun darkPicture() = compose.shot("filter-row-dark", dark = true) { Shelf(Filter(topicId = "gold", opened = true)) }

    @Test fun largeTextPicture() = compose.shot("filter-row-200", textSize = 2f) { Shelf(Filter(topicId = "photo", opened = false)) }
}
