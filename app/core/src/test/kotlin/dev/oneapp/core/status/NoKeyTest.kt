package dev.oneapp.core.status

import dev.oneapp.core.ai.ModelList
import dev.oneapp.core.money.Level
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoKeyTest {
    private val now = 1_800_000_000_000L
    private fun facts(aiKey: Boolean, aiOkAt: Long? = null, failing: Boolean = false, aiOn: Boolean = true) = HealthFacts(
        searchOkAt = null, searchFailing = false, digestAt = null, backupFolder = true, backupOkAt = null,
        desktopOn = false, desktopOkAt = null, desktopLateDays = 3, aiOn = aiOn, aiOkAt = aiOkAt, aiFailing = failing,
        moneyInr = 0, limitInr = 2000, level = Level.NORMAL, mailOn = false, mailOkAt = null, phoneBackground = true, aiKey = aiKey,
    )

    private fun ai(f: HealthFacts) = health(f, now, ZoneId.of("UTC")).firstOrNull { it.id == "ai" }

    @Test fun withoutAKeyItNeverSaysThatAiIsAnswering() {
        assertEquals(HealthLine("ai", true, "No AI key yet. Plain rules are doing its work.", "Keys for AI and search"), ai(facts(aiKey = false)))
        assertEquals("No AI key yet. Plain rules are doing its work.", ai(facts(aiKey = false, aiOkAt = now))?.text)
    }

    @Test fun withAKeyAndNoAnswerYetThereIsNoLine() {
        assertNull(ai(facts(aiKey = true)))
        assertEquals("AI is answering.", ai(facts(aiKey = true, aiOkAt = now))?.text)
        assertEquals("AI isn't answering.", ai(facts(aiKey = true, failing = true))?.text)
        assertNull(ai(facts(aiKey = false, aiOn = false)))
    }

    @Test fun whatIsOffIsNamed() {
        assertNull(offWords(Level.NORMAL))
        assertEquals("Digs are off until the 1st.", offWords(Level.CAREFUL))
        assertEquals("Digs, paid searches and long reading are off until the 1st.", offWords(Level.TIGHT))
    }

    @Test fun theProvidersThatCanBeTickedOffAreThoseTheListAllows() {
        fun entry(provider: String, price: String) =
            """{"model_id":"m","provider_name":"$provider","tag":"${provider.lowercase()}","status":0,"supported_parameters":["structured_outputs"],"pricing":{"prompt":"$price","completion":"$price"}}"""
        val list = """{"data":[${entry("Zeta", "0.0000001")},${entry("Alpha", "0.0000001")},${entry("Dear", "0.1")}]}"""
        assertEquals(listOf("Alpha", "Zeta"), ModelList.providerNames(list, 0.15, 0.6))
    }
}
