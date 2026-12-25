package dev.oneapp.app.ui.parts

import dev.oneapp.core.model.Kind
import dev.oneapp.app.ui.opps.OppEvent

/**
 * Everything a finding card shows, ready to draw. The screen's model makes the words (ages, "why", tags);
 * the card only lays them out and sorts its sources. position = the source's own number, which facts point at.
 */
data class FindingCardState(
    val id: String,
    val title: String,
    val what: String,
    val muted: String,                              // "site · age · why"; "· 5 sources" is added by the card
    val sources: List<SourceLine> = emptyList(),
    val tags: List<CardTag> = emptyList(),          // shown closed and open; tap for its why
    val deadline: String? = null,                   // "Closes on Friday"
    val deadlineSoon: Boolean = false,              // within 3 days: in the deadline colour
    val waiting: Waiting? = null,                   // a link that might help a project or topic
    val whyMe: String? = null,
    val unclear: String? = null,                    // "Still unclear: …"
    val body: List<BodyPiece> = emptyList(),
    val worthTime: String? = null,                  // "Worth your time: …"
    val minutes: String? = null,                    // "18 min"
    val byAi: Boolean = false,                      // "Written by AI"
    val checkWhy: String? = null,                   // not null = highlighted: tag "Check this one", tap for this why
    val url: String? = null,                        // no url: no "Open the page"
    val online: Boolean = true,
    val saved: Boolean = false,                     // "Saved" once used
    val original: String? = null,                   // "Original (Japanese)"
    val rewritten: Rewritten? = null,               // "Written again on 5 January", folded
    val digAsk: String? = null,                     // "Digging deeper will cost about ₹17." — asked before a dig that costs
    val digRunning: String? = null,                 // "Digging into gold. This takes a few minutes; you can leave."
    val found: List<String> = emptyList(),          // "Already found": what the app had before this dig
    val foundAt: List<Pair<Kind, String>> = emptyList(),   // what each of those titles opens
    val linked: List<Pair<String, String>> = emptyList(),  // the projects it helps, id and name: More takes it off one
    val channel: Boolean = false,                   // "Whole issue" shows
    val cameBack: Boolean = false,                  // "Don't bring this back" instead of "Don't show this again"
    val lines: List<String> = emptyList(),          // my own lines about it, newest first
    val readForMe: Boolean = false,                 // "Read it for me" shows: a video or episode whose transcript can be had and wasn't tried
    val reading: Boolean = false,                   // "Reading it…" in its place
    val going: String? = null,                      // "Going by its description.", of a video or episode without a transcript
    val sensitive: Boolean,                         // Share asks first
)

/** A small tag; with a why, a tap shows that one sentence. */
data class CardTag(val text: String, val why: String? = null)

/** One source. position = its number from the model; the card shows the place it sorts to. */
data class SourceLine(
    val position: Int, val site: String, val why: String, val age: String, val trust: Int,
    val publishedAt: Long? = null, val tags: List<CardTag> = emptyList(), val lessTrusted: Boolean = false,
)

/** text on the closed card; why is shown open, after a colon. */
data class Waiting(val text: String, val why: String? = null)

/** A piece of the body. fact = a source position, shown as a number; a tap on it shows the quote. guess = "a guess" after it. */
data class BodyPiece(val text: String, val fact: Int? = null, val guess: Boolean = false, val quote: String? = null)

/** The line folded under "Written again on …"; before = the text the card had. */
data class Rewritten(val on: String, val before: String)

/** Everything a tap on a finding card can ask for. The card changes nothing itself. */
sealed interface FindingEvent {
    data object Tap : FindingEvent
    /** A tap inside an opportunity's card. */
    data class Opp(val event: OppEvent) : FindingEvent
    data object LinkIt : FindingEvent
    data object NotThisOne : FindingEvent
    data object OpenPage : FindingEvent
    data class OpenSource(val position: Int) : FindingEvent
    /** A source's name tapped: its own page. */
    data class SourcePage(val position: Int) : FindingEvent
    data object Save : FindingEvent
    data object DigDeeper : FindingEvent
    data object DigNow : FindingEvent
    data object DigNotNow : FindingEvent
    data object ShowOriginal : FindingEvent
    data object ReadForMe : FindingEvent
    data object WholeIssue : FindingEvent
    data class OpenFound(val position: Int) : FindingEvent
    data class NotFor(val projectId: String) : FindingEvent
    data object LinkToProject : FindingEvent
    data class LinkTo(val projectIds: List<String>) : FindingEvent
    data object MakeTask : FindingEvent
    data object RemindMe : FindingEvent
    data object CheckBack : FindingEvent
    data object FollowThis : FindingEvent
    data object MoreLikeThis : FindingEvent
    data object LessOfThis : FindingEvent
    data object DontShowAgain : FindingEvent
    data object DontBringBack : FindingEvent
    data class AddLine(val text: String) : FindingEvent
    data class WriteAgain(val note: String) : FindingEvent
}

/** Best trust first, then the oldest; no date sorts last. Equal ones keep the order they came in. */
fun sortedSources(sources: List<SourceLine>): List<SourceLine> =
    sources.sortedWith(compareByDescending<SourceLine> { it.trust }.thenBy { it.publishedAt ?: Long.MAX_VALUE })
