package dev.oneapp.app.ui.parts

import dev.oneapp.core.feeds.SourceSuggest
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.NoteOrigin
import dev.oneapp.core.text.Urls
import java.time.LocalDate
import kotlin.math.roundToInt

/** What a screen does for one tap on a card. */
sealed interface CardTap {
    /** Run this through the runner. */
    data class Run(val action: Action) : CardTap
    /** **Read it for me**: not an action; `LongReader.read(findingId, asked = true)`. */
    data class Read(val findingId: String) : CardTap
    /** **Remind me**: offer [remindDays], then run [remindAction]. */
    data object ChooseDay : CardTap
    /** A dig that costs more than `money.askAboveInr`: show [line] on the card (`digAsk`) with **Dig** and **Not now**. */
    data class AskDig(val line: String) : CardTap
    /** **Not now**: take the question away. */
    data object DropDigQuestion : CardTap
}

/**
 * What each tap on a card means, the same on every screen with cards (R2.1). digInr = `Dig.roughInr` of a dig now.
 * Null = the screen's or the card's own: opening and closing, opening a page, the original, the whole issue, and choosing the projects to link it to.
 */
fun cardTap(event: FindingEvent, finding: Finding, digInr: Double, askAboveInr: Int): CardTap? {
    val id = finding.id
    fun run(action: Action) = CardTap.Run(action)
    return when (event) {
        is FindingEvent.AddLine -> run(Action.AddNote(event.text, aboutKind = Kind.FINDING, aboutId = id, origin = NoteOrigin.FINDING))
        FindingEvent.MakeTask -> run(Action.AddTask(finding.title, fromKind = Kind.FINDING, fromId = id))
        FindingEvent.RemindMe, FindingEvent.CheckBack -> CardTap.ChooseDay     // the card asks the time or the day
        // The main site: where the finding itself is from. A card without an address has nothing to follow.
        // Where many write, the card's own address says which of them.
        FindingEvent.FollowThis -> finding.url?.let { url ->
            val site = Urls.site(url)
            run(Action.FollowSource(if (SourceSuggest.manyAuthors(site)) url else "https://$site"))
        }
        FindingEvent.DigDeeper ->
            if (digInr > askAboveInr) CardTap.AskDig("Digging deeper will cost about ₹${digInr.roundToInt()}.") else run(Action.DigDeeper(Kind.FINDING, id))
        FindingEvent.DigNow -> run(Action.DigDeeper(Kind.FINDING, id))
        FindingEvent.DigNotNow -> CardTap.DropDigQuestion
        is FindingEvent.WriteAgain -> run(Action.ReportFinding(id, event.note.ifBlank { null }))
        FindingEvent.ReadForMe -> CardTap.Read(id)
        is FindingEvent.LinkTo -> run(Action.LinkFinding(id, event.projectIds))
        FindingEvent.Save -> run(Action.SaveFinding(id))
        FindingEvent.MoreLikeThis -> run(Action.MoreLikeThis(Kind.FINDING, id))
        FindingEvent.LessOfThis -> run(Action.LessLikeThis(Kind.FINDING, id))
        FindingEvent.DontShowAgain, FindingEvent.DontBringBack -> run(Action.DismissFinding(id))
        FindingEvent.Tap, FindingEvent.OpenPage, is FindingEvent.OpenSource, FindingEvent.ShowOriginal, FindingEvent.WholeIssue, is FindingEvent.OpenFound, is FindingEvent.NotFor,
        FindingEvent.LinkIt, FindingEvent.NotThisOne, FindingEvent.LinkToProject, is FindingEvent.SourcePage, is FindingEvent.Opp -> null
    }
}

/** The choices of **Remind me**, in order; "Pick a day" opens the day picker and so has no day. */
fun remindDays(today: LocalDate): List<Pair<String, LocalDate?>> = listOf("Tomorrow" to today.plusDays(1), "In a week" to today.plusWeeks(1), "Pick a day" to null)

fun remindAction(finding: Finding, day: LocalDate): Action = Action.CheckBack(day.toString(), Kind.FINDING, finding.id, label = finding.title)
