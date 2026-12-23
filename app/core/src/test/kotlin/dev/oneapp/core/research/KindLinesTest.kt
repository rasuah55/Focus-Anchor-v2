package dev.oneapp.core.research

import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.TopicPlan
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KindLinesTest {
    // I2.1, 1: an iOS-only app priced at ₹499.
    @Test fun anAppLineSaysPriceAndPlatform() {
        assertEquals("₹499 · iPhone only, listed for the idea", KindLines.app("₹499", android = false, ios = true))
        assertEquals("Free · Android", KindLines.app("Free", android = true, ios = false))
        assertEquals("Free · Android and iPhone", KindLines.app("Free", android = true, ios = true))
        assertEquals("Price not given · Android", KindLines.app(null, android = true, ios = false))
    }

    // I4.1, 1 and 2: the first rupee amount near a price word, else no price in India.
    @Test fun aPhonePriceInRupeesIsShownAsIs() {
        assertEquals("About ₹79,999 in India.", KindLines.phonePrice("The phone launched in India at ₹79,999 with a 6.7-inch screen."))
        assertEquals("About Rs 79,999 in India.", KindLines.phonePrice("Starting price Rs 79,999 in India."))
    }

    @Test fun aPriceOnlyInDollarsOrTooSmallIsNoPriceInIndia() {
        assertEquals("No price in India yet.", KindLines.phonePrice("The phone was priced at $799 in the US."))
        assertEquals("No price in India yet.", KindLines.phonePrice("Launched in India at ₹4,999 for a case."))
    }

    @Test fun aReleaseSaysWhatItCouldChangeInMyProjects() {
        assertEquals("Could change something in Photo book.", KindLines.release("Photo book"))
        assertEquals("Nothing in your projects seems to change.", KindLines.release(null))
    }

    @Test fun aPaperSaysHowItIsProvedAndWhetherItHelps() {
        assertEquals("Tried only by its authors so far. Could help Photo book.", KindLines.technique(0, "Photo book"))
        assertEquals("1 source reports it working. No use for your projects that I can see.", KindLines.technique(1, null))
        assertEquals("3 sources report it working. Could help Photo book.", KindLines.technique(3, "Photo book"))
    }

    @Test fun aPhoneLaunchIsAPhoneButADealOrLeakIsNot() {
        assertTrue(KindLines.isPhone("Acme X launches in India"))
        assertTrue(KindLines.isPhone("Acme X unveiled with a new price"))
        assertFalse(KindLines.isPhone("Acme X deal: price cut this week"))
        assertFalse(KindLines.isPhone("Acme X leak shows launch date"))
        assertFalse(KindLines.isPhone("Acme X rumour: launch in May"))
    }

    // I3.1, 3: "It is time to buy gold." is in no card.
    @Test fun anAdviceSentenceIsDroppedInAnyCapitals() {
        assertEquals("", KindLines.noAdvice("It is time to buy gold."))
        assertEquals("Gold rose in December.", KindLines.noAdvice("It is time to buy gold. Gold rose in December."))
        assertEquals("Gold rose.", KindLines.noAdvice("You should BUY NOW, says analyst. Gold rose."))
        assertEquals("Gold moved.", KindLines.noAdvice("Strong buy rating for the fund. Gold moved."))
    }

    @Test fun aMoneyTitleWithAdviceBecomesAViewOfTheSite() {
        assertEquals("A view from reuters.com on What moves gold", KindLines.title("It is time to buy gold. What moves gold", "reuters.com"))
        assertEquals("What moves gold", KindLines.title("What moves gold", "reuters.com"))
    }

    @Test fun aPlanIsMoneyWhenItsTitleOrQueriesSpeakOfMoney() {
        val gold = TopicPlan(queries = listOf(PlanQuery("gold price outlook")))
        assertTrue(KindLines.isMoney(gold, "What moves gold"))
        assertTrue(KindLines.isMoney(TopicPlan(), "Bank rates this month"))
        assertFalse(KindLines.isMoney(TopicPlan(queries = listOf(PlanQuery("photo sorting"))), "Photo book"))
    }
}
