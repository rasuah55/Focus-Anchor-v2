package dev.oneapp.app.ui

import dev.oneapp.core.model.Kind
import kotlinx.serialization.Serializable

/**
 * Every screen the app has (07-screens.md, "The map"). Layer 1: the four places and the first start. Layer 2: what a place opens.
 * Layer 3: what that opens; nothing goes deeper. Days are ISO dates ("2027-01-05"); ids are the row ids.
 */
@Serializable sealed interface Route {
    val layer: Int

    @Serializable data object Today : Route { override val layer: Int get() = 1 }
    @Serializable data object Projects : Route { override val layer: Int get() = 1 }
    @Serializable data object Following : Route { override val layer: Int get() = 1 }
    @Serializable data object Notes : Route { override val layer: Int get() = 1 }
    @Serializable data object Restore : Route { override val layer: Int get() = 1 }
    @Serializable data object Import : Route { override val layer: Int get() = 1 }
    @Serializable data class FirstStart(val step: String? = null) : Route { override val layer: Int get() = 1 }

    /** Notes at the chip "Ideas for posts": "See all" under the ideas the box or a project shows. */
    @Serializable data object PostIdeas : Route { override val layer: Int get() = 2 }
    @Serializable data object Tasks : Route { override val layer: Int get() = 2 }
    @Serializable data class DigestOf(val day: String) : Route { override val layer: Int get() = 2 }
    @Serializable data object Digests : Route { override val layer: Int get() = 3 }
    @Serializable data class ProjectOf(val id: String, val line: Boolean = false) : Route { override val layer: Int get() = 2 }
    @Serializable data class GoalOf(val id: String) : Route { override val layer: Int get() = 3 }
    @Serializable data class TopicOf(val id: String) : Route { override val layer: Int get() = 2 }
    /** site = made from a card, for a site that has no source yet. topicId = reached from that topic's page. */
    @Serializable data class SourceOf(val id: String, val site: String? = null, val topicId: String? = null) : Route { override val layer: Int get() = 3 }
    /** **Add many**: a list of things to follow. */
    @Serializable data object AddMany : Route { override val layer: Int get() = 3 }
    @Serializable data class Findings(val topicId: String, val section: String = "") : Route { override val layer: Int get() = 3 }
    @Serializable data object Opportunities : Route { override val layer: Int get() = 2 }
    @Serializable data class NoteOf(val id: String) : Route { override val layer: Int get() = 2 }
    @Serializable data class OneThing(val kind: Kind, val id: String) : Route { override val layer: Int get() = 2 }
    @Serializable data class LogStatus(val part: String? = null) : Route { override val layer: Int get() = 2 }
    @Serializable data object Profile : Route { override val layer: Int get() = 3 }
    @Serializable data object Likes : Route { override val layer: Int get() = 3 }
    @Serializable data object FineTuning : Route { override val layer: Int get() = 3 }
    @Serializable data class Study(val subjectId: String) : Route { override val layer: Int get() = 2 }
    @Serializable data class BoxScreen(val line: String, val photos: Boolean = false, val note: Boolean = false) : Route { override val layer: Int get() = 2 }
}
