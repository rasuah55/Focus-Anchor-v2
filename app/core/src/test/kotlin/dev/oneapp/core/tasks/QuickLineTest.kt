package dev.oneapp.core.tasks

import dev.oneapp.core.model.Repeat
import org.junit.Test
import java.time.LocalDateTime
import kotlin.test.assertEquals

class QuickLineTest {
    // Monday 4 January 2027, 10:00
    private val now = LocalDateTime.parse("2027-01-04T10:00")
    private val photo = ProjectName("photo", "Photo book", listOf("album"))
    private val balcony = ProjectName("balcony", "Balcony garden")

    private fun parse(line: String) = QuickLine.parse(line, now, listOf(photo, balcony))

    private fun quick(
        text: String, projectId: String? = null, doOn: String? = null, dueOn: String? = null, dueAt: String? = null,
        minutes: Int? = null, repeat: Repeat = Repeat.NONE, steps: List<String> = emptyList(), remindAt: String? = null,
    ) = Quick(text, projectId, doOn, dueOn, dueAt, minutes, repeat, steps, remindAt)

    @Test fun theTwentyFiveLines() {
        val table = listOf(
            "buy milk" to quick("buy milk"),
            "call the printer tomorrow" to quick("call the printer", doOn = "2027-01-05"),
            "call dentist tomorrow 3pm 15m" to quick("call dentist", doOn = "2027-01-05", dueAt = "15:00", minutes = 15),
            "submit taxes by Friday" to quick("submit taxes", dueOn = "2027-01-08"),
            "team sync every monday" to quick("team sync", doOn = "2027-01-11", repeat = Repeat.WEEKLY),
            "review deck next week" to quick("review deck", doOn = "2027-01-11"),
            "renew passport in two weeks" to quick("renew passport", doOn = "2027-01-18"),
            "send invoice by end of the month" to quick("send invoice", dueOn = "2027-01-31"),
            "sketch cover tonight" to quick("sketch cover", doOn = "2027-01-04", dueAt = "20:00"),
            "pay rent by 4/1" to quick("pay rent", dueOn = "2027-01-04"),
            "pay fee 4/2" to quick("pay fee", doOn = "2027-02-04"),
            "order paper for Photo book 20 min" to quick("order paper", projectId = "photo", minutes = 20),
            "measure ledge #balcony" to quick("measure ledge", projectId = "balcony"),
            "Photo book pick cover 1h30" to quick("Photo book pick cover", projectId = "photo", minutes = 90),
            "record intro Saturday at 5" to quick("record intro", doOn = "2027-01-09", dueAt = "17:00"),
            "apply before 15 January" to quick("apply", dueOn = "2027-01-15"),
            "plan trip Jan 3" to quick("plan trip", doOn = "2028-01-03"),
            "check oven in 20 minutes" to quick("check oven", doOn = "2027-01-04", dueAt = "10:20"),
            "remind me to stretch at 9" to quick("stretch", doOn = "2027-01-05", dueAt = "09:00", remindAt = "09:00"),
            "draft script tomorrow, due Friday" to quick("draft script", doOn = "2027-01-05", dueOn = "2027-01-08"),
            "add 1/2 cup of milk" to quick("add 1/2 cup of milk"),
            "Send the book: export pages; write note" to quick("Send the book", steps = listOf("export pages", "write note")),
            "दूध लाना tomorrow" to quick("दूध लाना", doOn = "2027-01-05"),
            "book hall 30/2" to quick("book hall 30/2"),
            "water plants daily" to quick("water plants", repeat = Repeat.DAILY),
        )
        for ((line, expected) in table) assertEquals(expected, parse(line), "\"$line\"")
    }

    @Test fun nothingLeftMeansTheLineIsTheText() {
        assertEquals(quick("tomorrow", doOn = "2027-01-05"), parse("tomorrow"))
    }

    @Test fun readsOnlyTheFirst500Characters() {
        assertEquals(500, parse("a".repeat(600)).text.length)
    }

    @Test fun everyWeekAndMonthRepeat() {
        assertEquals(quick("pay", repeat = Repeat.WEEKLY), parse("pay every week"))
        assertEquals(quick("pay", repeat = Repeat.MONTHLY), parse("pay every month"))
        assertEquals(quick("pay", repeat = Repeat.DAILY), parse("pay every day"))
    }

    @Test fun repeatWordInTheMiddleIsText() {
        assertEquals(quick("daily walk"), parse("daily walk"))
    }

    @Test fun otherNameOfAProjectCountsLikeATitle() {
        assertEquals(quick("sort the album", projectId = "photo", doOn = "2027-01-05"), parse("sort the album tomorrow"))
    }

    @Test fun ambiguousProjectTieSetsNone() {
        val twin = listOf(ProjectName("a", "Garden plan"), ProjectName("b", "Garden plan"))
        assertEquals(null, QuickLine.parse("water Garden plan", now, twin).projectId)
    }
}
