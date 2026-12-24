package dev.oneapp.core.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ModelListTest {
    /** A made-up list: provider entries as the list endpoint gives them. Prices are dollars per word-piece. */
    private fun entry(model: String, tag: String, name: String, inUsd: Double, outUsd: Double, status: Int = 0) =
        """{"model_id":"$model","tag":"$tag","provider_name":"$name","pricing":{"prompt":"$inUsd","completion":"$outUsd"},"safety_retention":false,"status":$status,"uptime_last_1d":99.0,"supported_parameters":["structured_outputs"],"context_length":32000}"""

    private val zdr = """{"data":[
        ${entry("model-a", "p1/x", "Provider One", 0.10e-6, 0.40e-6)},
        ${entry("model-a", "p2/x", "Provider Two", 0.05e-6, 0.30e-6)},
        ${entry("model-b", "p3/x", "Provider Three", 0.10e-6, 0.40e-6, status = 1)},
        ${entry("model-c", "p4/x", "Provider Four", 0.10e-6, 0.60e-6)}
    ]}"""

    @Test fun eachModelIsOnceAtItsCheapestProvider() {
        val rows = ModelList.models(zdr, maxInUsd = 5.0, maxOutUsd = 20.0)
        assertEquals(listOf("model-a", "model-c"), rows.map { it.id })   // model-b has only a provider that is down
        assertEquals(0.05e-6, rows[0].inUsd, 1e-15)
        assertEquals(0.30e-6, rows[0].outUsd, 1e-15)
    }

    @Test fun aProviderAboveTheCapIsLeftOut() {
        val rows = ModelList.models(zdr, maxInUsd = 0.15, maxOutUsd = 0.5)   // model-c writes 0.60 per million: above the cap
        assertEquals(listOf("model-a"), rows.map { it.id })
    }

    @Test fun aModelAtTwiceThePriceShowsTwiceTheMonthlyFigure() {
        val rows = ModelList.models(zdr, maxInUsd = 5.0, maxOutUsd = 20.0)
        val a = rows.first { it.id == "model-a" }
        val c = rows.first { it.id == "model-c" }
        assertEquals(2.0, c.weight / a.weight, 1e-9)
        val base = ModelList.base(aiRupees30 = 148.0, daysWithSpend = 12)
        assertEquals(2 * ModelList.monthAtPace(a, a, base)!!, ModelList.monthAtPace(c, a, base)!!, 1e-9)
    }

    @Test fun theCurrentModelGivesTheBaseItself() {
        val a = ModelRow("model-a", 0.05e-6, 0.30e-6)
        assertEquals(148.0, ModelList.monthAtPace(a, a, 148.0)!!, 1e-9)
    }

    @Test fun aCurrentModelOffTheListGivesUnknown() {
        assertNull(ModelList.monthAtPace(ModelRow("model-a", 1e-7, 4e-7), null, 100.0))
    }

    @Test fun underSevenDaysOfSpendTheBaseIsAHundredRupees() {
        assertEquals(100.0, ModelList.base(aiRupees30 = 40.0, daysWithSpend = 6), 1e-9)
        assertEquals(40.0, ModelList.base(aiRupees30 = 40.0, daysWithSpend = 7), 1e-9)
    }
}
