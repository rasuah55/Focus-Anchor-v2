package dev.oneapp.core.text

import org.junit.Test
import kotlin.test.assertEquals

/** Numbers that must survive a shortening, in the ways money is written here. */
class FactsNumbersTest {
    @Test fun rupeesAreKnownInEveryForm() {
        for (form in listOf("450 rupees", "Rs 450", "Rs. 1,20,000", "INR 450", "1.2 lakh", "3 crore", "1.2 lakh rupees", "1 rupee", "₹450")) {
            assertEquals(listOf(form), Facts.numbers("The kit costs $form today."), form)
            assertEquals(listOf(form), Words.sentences("The kit costs $form today.").flatMap(Facts::numbers), form)
        }
    }
}
