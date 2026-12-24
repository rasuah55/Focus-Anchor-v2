package dev.oneapp.core

import dev.oneapp.core.mail.Letter
import dev.oneapp.core.mail.SplitIssue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MadeMailTest {
    private fun letter(name: String): Letter = assertNotNull(Letter.read(MadeUp.file("mail/$name")), "Not a readable mail: $name")

    // PK-Q13 passes when: split gives 3 parts for each (I8.2 checks 1 and 2 are these two letters)
    @Test fun paperOneIsOneIssueWithThreeItems() {
        val mail = letter("paper-1.eml")
        assertEquals("The Print Letter 12", mail.subject)
        assertEquals("print.printletter.example", mail.listId)
        assertEquals("hello@printletter.example", mail.fromAddress)
        assertEquals("https://printletter.example/unsubscribe?id=12", mail.unsubscribe?.removePrefix("<")?.removeSuffix(">"))
        assertEquals("List-Unsubscribe=One-Click", mail.unsubscribePost)
        assertTrue(mail.authResults.orEmpty().contains("dkim=pass"))

        val parts = SplitIssue.split(SplitIssue.clean(mail.body))
        assertEquals(3, parts.size)
        assertEquals(listOf("Paper prices move again", "Printly raises its price", "Clay pots for herbs"), parts.map { it.title })
        assertEquals(
            listOf("https://printletter.example/issues/12/paper", "https://printly.example/prices", "https://pottery.example/herbs"),
            parts.map { it.link })
        assertEquals(listOf(false, false, false), parts.map { it.sponsored })
        // the footer is no item, and the view-in-browser line is gone
        assertFalse(parts.any { it.text.contains("unsubscribe", ignoreCase = true) })
        assertFalse(parts.any { it.text.contains("view this issue", ignoreCase = true) })
    }

    @Test fun paperTwoIsOneIssueWithThreeItemsDividedByRules() {
        val mail = letter("paper-2.eml")
        assertEquals("print.printletter.example", mail.listId)
        assertEquals("tomas@paperdesk.example", mail.fromAddress)
        assertEquals("Tomas Berg", mail.fromName)

        val parts = SplitIssue.split(SplitIssue.clean(mail.body))
        assertEquals(3, parts.size)
        assertEquals(listOf("https://paperdesk.example/mill", "https://paperdesk.example/cards", null), parts.map { it.link })
        assertTrue(parts[0].text.startsWith("A new mill in Gujarat"))
        assertTrue(parts[2].text.startsWith("The shop on the corner"))
        assertFalse(parts.any { it.text.contains("<hr") || it.text.contains("unsubscribe", ignoreCase = true) })
    }

    @Test fun bothLettersShareOneSourceAddress() {
        // Takes in newsletters: two senders with one List-Id make one source (I8.1 check 1)
        assertEquals(letter("paper-1.eml").listId, letter("paper-2.eml").listId)
        assertFalse(letter("paper-1.eml").fromAddress == letter("paper-2.eml").fromAddress)
    }
}
