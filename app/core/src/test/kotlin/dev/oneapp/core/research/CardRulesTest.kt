package dev.oneapp.core.research

import dev.oneapp.core.ai.CardDraft
import dev.oneapp.core.ai.FactDraft
import dev.oneapp.core.model.Fact
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicPlan
import dev.oneapp.core.model.WroteBy
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardRulesTest {
    private val today = LocalDate.parse("2027-01-04")

    private fun finding(kind: FindingKind = FindingKind.NEWS, title: String = "Gold price rises", confirms: Int = 1, trust: Int = 1, importance: Double = 0.5) =
        Finding(id = "f1", kind = kind, title = title, what = "", foundAt = 0, confirms = confirms, trust = trust, importance = importance)

    private fun topic(title: String, lookFor: List<String> = emptyList()) =
        Topic(id = "t1", kind = TopicKind.INTEREST, title = title, sentence = title, plan = TopicPlan(lookFor = lookFor), stateSince = 0, createdAt = 0, updatedAt = 0)

    private fun draft(what: String = "Gold rose 3.2% on Monday.", title: String = "Gold price rises", facts: List<FactDraft> = emptyList(),
        whyMe: String = "Fits gold.", weight: Double = 0.0, body: String = "") =
        CardDraft(n = 1, title = title, what = what, whyMe = whyMe, unclear = null, body = body, facts = facts, weight = weight)

    // R1.4, 2: without AI the title is the item's own

    @Test fun theRulesKeepTheItemsOwnTitle() {
        val card = CardRules.card(finding(title = "Gold price rises"), listOf("Gold rose 3.2% on Monday. Banks bought."), null, emptyList(), today)
        assertEquals("Gold price rises", card.title)
    }

    // The last sentence of what, by kind (KindLines)

    @Test fun aReleaseEndsWithWhatItCouldChangeInAProject() {
        val text = listOf("Version 2 ships with new tools. It is fast.")
        val none = CardRules.card(finding(kind = FindingKind.RELEASE), text, null, emptyList(), today)
        assertTrue(none.what.endsWith("Nothing in your projects seems to change."), none.what)
        val photo = CardRules.card(finding(kind = FindingKind.RELEASE), text, null, emptyList(), today, helps = "Photo book")
        assertTrue(photo.what.endsWith("Could change something in Photo book."), photo.what)
    }

    @Test fun aPaperEndsWithItsProofAndItsUse() {
        val text = listOf("A method for sorting photos. It was tested.")
        val alone = CardRules.card(finding(kind = FindingKind.PAPER, confirms = 1), text, null, emptyList(), today)
        assertTrue(alone.what.endsWith("Tried only by its authors so far. No use for your projects that I can see."), alone.what)
        val reported = CardRules.card(finding(kind = FindingKind.PAPER, confirms = 3), text, null, emptyList(), today, helps = "Photo book")
        assertTrue(reported.what.endsWith("3 sources report it working. Could help Photo book."), reported.what)
    }

    @Test fun aPhoneEndsWithItsPriceInIndia() {
        val text = listOf("The phone launched in India at ₹79,999 with a 6.7-inch screen.")
        val phone = CardRules.card(finding(kind = FindingKind.PHONE), text, null, emptyList(), today)
        assertTrue(phone.what.endsWith("About ₹79,999 in India."), phone.what)
        val news = CardRules.card(finding(kind = FindingKind.NEWS), text, null, emptyList(), today)
        assertFalse(news.what.contains("in India."), news.what)
    }

    @Test fun aPhoneWithNoTextGetsNoPriceLine() {
        val card = CardRules.card(finding(kind = FindingKind.PHONE, title = "Phone X"), listOf(""), null, emptyList(), today)
        assertEquals("Phone X", card.what)
    }

    // Money topics: the advice in the texts is left out

    @Test fun aMoneyTopicLeavesOutTheAdviceAndANonMoneyOneKeepsIt() {
        val text = listOf("Gold rose 3.2% on Monday. You should buy gold now. Banks bought 12 tonnes.")
        val money = CardRules.card(finding(), text, topic("Gold", listOf("gold price")), emptyList(), today)
        assertFalse(money.body.contains("should buy"), money.body)
        assertTrue(money.body.contains("Gold rose 3.2% on Monday."), money.body)
        val other = CardRules.card(finding(), text, topic("Photo book", listOf("photo sorting")), emptyList(), today)
        assertTrue(other.body.contains("You should buy gold now."), other.body)
    }

    @Test fun aFactNamesItsSourceByItsPositionFromZero() {
        val card = CardRules.card(finding(), listOf("Gold rose 3.2% on Monday."), null, emptyList(), today)
        assertEquals(0, card.facts.single().source)
    }

    // R3.1, 4: AI's numbers must be in a source

    @Test fun anAiNumberInNoSourceKeepsTheRulesWhat() {
        val rules = CardRules.card(finding(), listOf("Gold rose 3.2% on Monday. Banks bought."), null, emptyList(), today)
        val fact = FactDraft("Gold rose", 1, "Gold rose 3.2% on Monday.", false)
        val wrong = CardRules.checked(draft(what = "Gold rose 3.5% on Monday.", facts = listOf(fact)), rules, listOf("Gold rose 3.2% on Monday. Banks bought."), today)
        assertEquals(rules.what, wrong.what)
        val right = CardRules.checked(draft(what = "Gold rose 3.2% on Monday.", facts = listOf(fact)), rules, listOf("Gold rose 3.2% on Monday. Banks bought."), today)
        assertEquals("Gold rose 3.2% on Monday.", right.what)
        assertEquals(WroteBy.AI, right.by)
    }

    // R3.2, 1: a made-up quote's fact isn't shown

    @Test fun aMadeUpQuotesFactIsNotShown() {
        val texts = listOf("Gold rose 3.2% on Monday. Banks bought.")
        val rules = CardRules.card(finding(), texts, null, emptyList(), today)
        val made = FactDraft("Gold fell", 1, "Gold fell 9% in Mumbai today", false)
        val real = FactDraft("Gold rose", 1, "Gold rose 3.2% on Monday.", true)
        val card = CardRules.checked(draft(facts = listOf(made, real)), rules, texts, today)
        assertEquals(listOf(Fact("Gold rose", 0, "Gold rose 3.2% on Monday.", guess = true)), card.facts)
    }

    @Test fun aFactFromASourceThatIsNotThereIsDropped() {
        val texts = listOf("Gold rose 3.2% on Monday. Banks bought.")
        val rules = CardRules.card(finding(), texts, null, emptyList(), today)
        val card = CardRules.checked(draft(facts = listOf(FactDraft("Gold rose", 2, "Gold rose 3.2% on Monday.", false))), rules, texts, today)
        assertEquals(rules, card)
    }

    @Test fun aCardWithNoFactLeftKeepsTheRulesCard() {
        val texts = listOf("Gold rose 3.2% on Monday. Banks bought.")
        val rules = CardRules.card(finding(), texts, null, emptyList(), today)
        assertEquals(rules, CardRules.checked(draft(facts = listOf(FactDraft("Gold fell", 1, "Gold fell 9% in Mumbai today", false))), rules, texts, today))
    }

    // 06-ai.md, 7: weight moves the importance by at most 0.15

    @Test fun weightMovesTheImportanceByAtMostFifteenHundredths() {
        val texts = listOf("Gold rose 3.2% on Monday.")
        val rules = CardRules.card(finding(importance = 0.5), texts, null, emptyList(), today)
        val fact = FactDraft("Gold rose", 1, "Gold rose 3.2% on Monday.", false)
        fun importance(weight: Double) = CardRules.checked(draft(facts = listOf(fact), weight = weight), rules, texts, today).importance
        assertEquals(0.65, importance(0.9), 1e-9)
        assertEquals(0.35, importance(-0.9), 1e-9)
        assertEquals(0.6, importance(0.1), 1e-9)
    }

    // 06-ai.md, 6: a length over the limit is cut at a sentence

    @Test fun aWhyMeOverItsLimitIsCutAtASentence() {
        val texts = listOf("Gold rose 3.2% on Monday.")
        val rules = CardRules.card(finding(), texts, null, emptyList(), today)
        val long = "Matters to you. Word " + "word ".repeat(28).trim() + "."
        val card = CardRules.checked(draft(facts = listOf(FactDraft("Gold rose", 1, "Gold rose 3.2% on Monday.", false)), whyMe = long), rules, texts, today)
        assertEquals("Matters to you.", card.whyMe)
    }

    // R3.2: after a second report, the quotes alone

    @Test fun quotesOnlyKeepsTheQuotesThatAreInTheirSource() {
        val texts = listOf("Gold rose 3.2% on Monday. Banks bought.")
        val f = finding().copy(facts = listOf(Fact("Gold rose", 0, "Gold rose 3.2% on Monday."), Fact("Gold fell", 0, "Gold fell 9% in Mumbai")))
        val card = CardRules.quotesOnly(f, texts)
        assertEquals(listOf(Fact("Gold rose", 0, "Gold rose 3.2% on Monday.")), card.facts)
        assertEquals("Gold rose 3.2% on Monday.", card.what)
        assertEquals("> Gold rose 3.2% on Monday.", card.body)
    }

    @Test fun quotesOnlyWithNoQuoteLeftSaysSo() {
        val f = finding().copy(facts = listOf(Fact("Gold fell", 0, "Gold fell 9% in Mumbai")))
        val card = CardRules.quotesOnly(f, listOf("Gold rose 3.2% on Monday."))
        assertTrue(card.facts.isEmpty())
        assertEquals("I couldn't find this on the page any more.", card.what)
    }

    // AI's card gets the same last sentence, loses advice, and its weight is kept

    @Test fun aisWeightIsKeptAndStaysWithinItsLimits() {
        val texts = listOf("Gold rose 3.2% on Monday.")
        val facts = listOf(FactDraft("Gold rose.", 1, "Gold rose 3.2% on Monday.", false))
        val rules = CardRules.card(finding(importance = 0.95), texts, null, emptyList(), today)
        val up = CardRules.checked(draft(facts = facts, weight = 1.0), rules, texts, today)
        assertEquals(0.15, up.aiWeight)
        assertEquals(1.0, up.importance)
        val down = CardRules.checked(draft(facts = facts, weight = -0.05), rules, texts, today)
        assertEquals(-0.05, down.aiWeight)
        assertEquals(0.9, down.importance, 1e-9)
    }

    @Test fun aisReleaseCardEndsWithTheKindsLine() {
        val texts = listOf("Version 2 ships with new tools.")
        val facts = listOf(FactDraft("It ships.", 1, "Version 2 ships", false))
        val rules = CardRules.card(finding(kind = FindingKind.RELEASE), texts, null, emptyList(), today)
        val ai = CardRules.checked(draft(what = "Version 2 is out.", facts = facts), rules, texts, today, helps = "Photo book")
        assertEquals("Version 2 is out. Could change something in Photo book.", ai.what)
    }

    @Test fun aisAdviceOnMoneyIsLeftOut() {
        val texts = listOf("Gold rose 3.2% on Monday.")
        val facts = listOf(FactDraft("Gold rose.", 1, "Gold rose 3.2% on Monday.", false))
        val gold = topic("Gold", listOf("gold price"))
        val rules = CardRules.card(finding(), texts, gold, emptyList(), today)
        val ai = CardRules.checked(
            draft(what = "Gold rose 3.2%. You should buy gold.", title = "Time to buy gold", whyMe = "Buy now.", body = "Gold rose.\n\nYou should buy.", facts = facts),
            rules, texts, today, gold,
        )
        assertEquals("Gold rose 3.2%.", ai.what)
        assertEquals("Gold rose.", ai.body)
        assertEquals("A view from a source on Gold", ai.title)
        assertEquals(rules.whyMe, ai.whyMe)
    }
}
