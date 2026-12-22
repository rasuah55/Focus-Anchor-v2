package dev.oneapp.core.report

import dev.oneapp.core.model.Status
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ReportTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(local: String) = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    private fun facts(vararg statuses: Status, model: String? = "deepseek/deepseek-v4.1-flash-1214") = ReportFacts(
        madeAt = at("2026-12-22T09:14"), appVersion = "0.1.0", appCode = 1, dataVersion = 1,
        phone = "samsung SM-S911B", android = "16", model = model, statuses = statuses.toList(),
    )

    @Test fun theReportShowsTheWordsOfTheSheet() {
        val text = report(facts(
            Status("search:exa", ok = false, at = at("2026-12-22T07:10"), lastOkAt = at("2026-12-20T07:10"), detail = "HTTP 401", fails = 5),
            Status("fault:Night.kt:88", ok = false, at = at("2026-12-22T08:01"), detail = "IllegalStateException", fails = 3),
        ), zone)
        assertEquals(
            """
            One app report
            Made: 2026-12-22 09:14
            App: 0.1.0 (1), data version 1
            Phone: samsung SM-S911B, Android 16
            Model: deepseek/deepseek-v4.1-flash-1214
            Not working:
            - search:exa, last worked 2026-12-20 07:10, 5 times, HTTP 401
            Last faults:
            - 2026-12-22 08:01, 3 times, IllegalStateException at Night.kt:88
            Find the cause at these places, fix it and add a test.
            """.trimIndent(),
            text,
        )
    }

    @Test fun emptyListsSayNothing() {
        val text = report(facts(model = null), zone)
        assertEquals(listOf("Model: not known", "Not working:", "- nothing", "Last faults:", "- nothing"), text.lines().subList(4, 9))
    }

    @Test fun aPartThatNeverWorkedSaysSo() {
        val text = report(facts(Status("ai", ok = false, at = at("2026-12-22T07:00"), lastOkAt = null, detail = "IllegalStateException", fails = 1)), zone)
        assertEquals(true, text.contains("- ai, never worked, 1 times, IllegalStateException\n"))
    }

    @Test fun secretsAddressesLinksAndTitlesNeverReachTheReport() {
        val text = report(facts(
            Status("search:exa", ok = false, at = at("2026-12-22T07:10"), detail = "sk-test-SECRET", fails = 2),
            Status("mail", ok = false, at = at("2026-12-22T07:10"), detail = "someone@example.com", fails = 1),
            Status("fault:Night.kt:88", ok = false, at = at("2026-12-22T08:01"), detail = "Balcony garden https://example.com/x", fails = 1),
            Status("search:Balcony garden", ok = false, at = at("2026-12-22T07:10"), detail = "HTTP 500", fails = 1),
            model = "https://example.com/x",
        ), zone)
        for (secret in listOf("sk-test-SECRET", "someone@example.com", "https://example.com/x", "Balcony garden")) assertFalse(text.contains(secret), secret)
        assertEquals(true, text.contains("- mail, never worked, 1 times\n"))
        assertEquals(true, text.contains("- 2026-12-22 08:01, 1 times, unknown at Night.kt:88"))
    }

    @Test fun onlyTheNewestTwentyFaultsAreShown() {
        val faults = (0 until 25).map { i ->
            Status("fault:File.kt:${100 + i}", ok = false, at = at("2026-12-22T08:00") + i * 60_000L, detail = "IllegalStateException", fails = 1)
        }
        val lines = report(facts(*faults.toTypedArray()), zone).lines()
        val shown = lines.filter { it.contains(" at File.kt:") }
        assertEquals(20, shown.size)
        assertEquals(true, shown.any { it.endsWith("at File.kt:124") })
        assertEquals(false, shown.any { it.endsWith("at File.kt:104") })
    }
}
