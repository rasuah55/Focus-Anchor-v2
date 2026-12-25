package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Kind
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals

/** The ways of asking for ideas for posts. */
class PostAskTest {
    private val ctx = RouteContext(null, listOf(Named(Kind.PROJECT, "book", "Photo book")), LocalDateTime.parse("2027-01-05T10:00"), ZoneId.of("Asia/Kolkata"), null, 25)

    private fun actions(line: String) = route(line, ctx, emptyMap()).actions

    @Test fun eachWayOfAsking() {
        val ways = listOf("What could I post", "what can I post", "post ideas", "ideas for a post", "ideas for posts", "give me ideas for posts")
        for (way in ways) {
            assertEquals(listOf<Action>(Action.SuggestPosts()), actions(way), way)
            assertEquals(listOf<Action>(Action.SuggestPosts()), actions("$way?"), way)
            assertEquals(listOf<Action>(Action.SuggestPosts("Photo book")), actions("$way about the photo book"), way)
            assertEquals(listOf<Action>(Action.SuggestPosts("photo printing")), actions("$way about photo printing?"), way)
        }
    }
}
