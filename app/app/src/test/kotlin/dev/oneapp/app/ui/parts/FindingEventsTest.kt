package dev.oneapp.app.ui.parts

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.NoteOrigin
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FindingEventsTest {
    private val card = Finding(id = "f1", kind = FindingKind.NEWS, title = "Gold price rises", what = "Gold rose.", url = "https://www.example.com/a/b", foundAt = 0)

    private fun tap(event: FindingEvent, inr: Double = 0.0) = cardTap(event, card, inr, askAboveInr = 20)
    private fun run(action: Action) = CardTap.Run(action)

    @Test fun eachTapSendsItsAction() {
        assertEquals(run(Action.AddNote("my line", aboutKind = Kind.FINDING, aboutId = "f1", origin = NoteOrigin.FINDING)), tap(FindingEvent.AddLine("my line")))
        assertEquals(run(Action.AddTask("Gold price rises", fromKind = Kind.FINDING, fromId = "f1")), tap(FindingEvent.MakeTask))
        assertEquals(run(Action.FollowSource("https://example.com")), tap(FindingEvent.FollowThis))
        assertEquals(run(Action.DigDeeper(Kind.FINDING, "f1")), tap(FindingEvent.DigDeeper))
        assertEquals(run(Action.DigDeeper(Kind.FINDING, "f1")), tap(FindingEvent.DigNow, inr = 50.0))
        assertEquals(run(Action.ReportFinding("f1", "wrong year")), tap(FindingEvent.WriteAgain("wrong year")))
        assertEquals(run(Action.ReportFinding("f1", null)), tap(FindingEvent.WriteAgain("")))
        assertEquals(run(Action.SaveFinding("f1")), tap(FindingEvent.Save))
        assertEquals(run(Action.MoreLikeThis(Kind.FINDING, "f1")), tap(FindingEvent.MoreLikeThis))
        assertEquals(run(Action.LessLikeThis(Kind.FINDING, "f1")), tap(FindingEvent.LessOfThis))
        assertEquals(run(Action.DismissFinding("f1")), tap(FindingEvent.DontShowAgain))
        assertEquals(run(Action.DismissFinding("f1")), tap(FindingEvent.DontBringBack))
        assertEquals(CardTap.Read("f1"), tap(FindingEvent.ReadForMe))
        assertEquals(CardTap.DropDigQuestion, tap(FindingEvent.DigNotNow))
        assertNull(tap(FindingEvent.Tap))
        assertNull(tap(FindingEvent.LinkToProject))
    }

    @Test fun remindMeOffersThreeChoicesAndSendsCheckBack() {
        assertEquals(CardTap.ChooseDay, tap(FindingEvent.RemindMe))
        val days = remindDays(LocalDate.parse("2027-01-04"))
        assertEquals(listOf("Tomorrow" to LocalDate.parse("2027-01-05"), "In a week" to LocalDate.parse("2027-01-11"), "Pick a day" to null), days)
        assertEquals(Action.CheckBack("2027-01-05", Kind.FINDING, "f1", "Gold price rises"), remindAction(card, LocalDate.parse("2027-01-05")))
    }

    @Test fun aDigIsAskedAboutOnlyAboveTheLimit() {
        assertEquals(run(Action.DigDeeper(Kind.FINDING, "f1")), tap(FindingEvent.DigDeeper, inr = 20.0))
        assertEquals(CardTap.AskDig("Digging deeper will cost about ₹20."), tap(FindingEvent.DigDeeper, inr = 20.01))
        assertEquals(CardTap.AskDig("Digging deeper will cost about ₹17."), cardTap(FindingEvent.DigDeeper, card, 16.56, askAboveInr = 10))
    }

    @Test fun aCardWithoutAnAddressHasNothingToFollow() {
        assertNull(cardTap(FindingEvent.FollowThis, card.copy(url = null), 0.0, 20))
    }

    @Test fun followThisPassesTheCardsOwnAddressWhereManyWrite() {
        val video = "https://www.youtube.com/watch?v=abcdefghijk"
        assertEquals(CardTap.Run(Action.FollowSource(video)), cardTap(FindingEvent.FollowThis, card.copy(url = video), 0.0, 20))
        val post = "https://medium.com/@ev/a-post"
        assertEquals(CardTap.Run(Action.FollowSource(post)), cardTap(FindingEvent.FollowThis, card.copy(url = post), 0.0, 20))
        assertNull(cardTap(FindingEvent.SourcePage(1), card, 0.0, 20))
    }
}
