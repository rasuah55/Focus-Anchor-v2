package dev.oneapp.core.net

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OutgoingTest {
    @Test fun thirteenWordsNeverLeaveAndTwelveDo() {
        assertNull(Outgoing.check("one two three four five six seven eight nine ten eleven twelve thirteen"))
        assertEquals("one two three four five six seven eight nine ten eleven twelve", Outgoing.check("one two three four five six seven eight nine ten eleven twelve"))
    }

    @Test fun anAddressLinkOrPhoneNumberNeverLeaves() {
        assertNull(Outgoing.check("a@b.co prices"))
        assertNull(Outgoing.check("call +91 98765 43210"))
        assertNull(Outgoing.check("see https://x.org"))
    }

    @Test fun oddSpacesDashesAndWideDigitsDontSlipANumberThrough() {
        assertNull(Outgoing.check("call 98765\u00a043210"))
        assertNull(Outgoing.check("98765\u201343210"))
        assertNull(Outgoing.check("９８７６５４３２１０"))
    }

    @Test fun aQueryOfPricesAndYearsPasses() {
        assertEquals("gold prices India 2026-2027", Outgoing.check("gold prices India 2026-2027"))
    }

    @Test fun thePlainQueryIsTrimmed() {
        assertEquals("gold prices", Outgoing.check("  gold prices \n"))
    }

    @Test fun nothingAtAllIsNotSent() {
        assertNull(Outgoing.check("   "))
    }

    @Test fun tenDigitsNeverLeaveButNineDo() {
        assertNull(Outgoing.check("9876543210"))
        assertNull(Outgoing.check("+91-98765-43210"))
        assertNull(Outgoing.check("(98765) 43210"))
        assertEquals("987654321", Outgoing.check("987654321"))
    }

    @Test fun aRunOfJapaneseLettersCountsOneWordPerFour() {
        val twelve = "あいうえおかきくけこさし"
        assertEquals(twelve, Outgoing.check(twelve), "12 letters are 3 words")
        assertEquals("one two three four five six seven eight nine $twelve", Outgoing.check("one two three four five six seven eight nine $twelve"))
        assertNull(Outgoing.check("one two three four five six seven eight nine ten $twelve"), "10 words and 3 more is 13")
    }
}
