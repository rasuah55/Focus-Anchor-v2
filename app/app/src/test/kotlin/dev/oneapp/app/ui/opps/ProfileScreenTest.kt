package dev.oneapp.app.ui.opps

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.shot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ProfileScreenTest {
    @get:Rule val compose = createComposeRule()

    private val city = ProfileLineItem("city", "City", "Mumbai", "Used for: the places I look for work and events in.")
    private val country = ProfileLineItem("country", "Country", "India", "Used for: where I search, and the residency check.")
    private val rest = listOf(
        ProfileLineItem("languages", "Languages", null, "Used for: whether an opportunity's language fits."),
        ProfileLineItem("skills", "Skills", null, "Used for: how well an opportunity fits me."),
    )
    private val filled = ProfileState(loading = false, filled = listOf(city, country), notFilled = rest)
    private val empty = ProfileState(loading = false, notFilled = listOf(city.copy(value = null), country.copy(value = null)) + rest)

    @Test fun emptyShowsEverythingAsNotFilledIn() {
        compose.shot("profile-empty") { ProfileScreen(empty) {} }
        compose.onNodeWithText("No name, address or number goes in here.").assertIsDisplayed()
        compose.onNodeWithText("Not filled in").assertIsDisplayed()
    }

    @Test fun filledShowsLabelAndValue() {
        compose.shot("profile-filled") { ProfileScreen(filled) {} }
        compose.onNodeWithText("City · Mumbai").assertIsDisplayed()
        compose.onNodeWithText("Country · India").assertIsDisplayed()
        compose.onNodeWithText("Not filled in").assertIsDisplayed()
    }

    @Test fun dark() = compose.shot("profile-dark", dark = true) { ProfileScreen(filled) {} }
    @Test fun largeText() = compose.shot("profile-200", textSize = 2f) { ProfileScreen(filled) {} }

    @Test fun aLineOpensItsSheetWithWhatItIsUsedForAndSaveOrRemove() {
        val events = mutableListOf<ProfileEvent>()
        compose.shot("profile-sheet") { ProfileScreen(filled) { events += it } }
        compose.onNodeWithText("City · Mumbai").performClick()
        compose.onNodeWithText("Used for: the places I look for work and events in.").assertIsDisplayed()
        compose.onNodeWithText("Remove").performClick()
        assertEquals(listOf<ProfileEvent>(ProfileEvent.Remove("city")), events)
    }

    @Test fun saveSendsTheFieldAsItIs() {
        val events = mutableListOf<ProfileEvent>()
        compose.shot("profile-save") { ProfileScreen(filled) { events += it } }
        compose.onNodeWithText("Country · India").performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf<ProfileEvent>(ProfileEvent.Save("country", "India")), events)
    }
}
