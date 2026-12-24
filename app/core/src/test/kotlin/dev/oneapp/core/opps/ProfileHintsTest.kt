package dev.oneapp.core.opps

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProfileHintsTest {
    @Test fun livingInACityGivesTheCity() {
        assertEquals(listOf(Hint("city", "Pune", listOf("pune"))), ProfileHints.find("I live in Pune. Good food."))
    }

    @Test fun movingToACityGivesTheCityWithoutTheRest() {
        assertEquals("Mumbai", ProfileHints.find("I moved to Mumbai, last year").single().value)
    }

    @Test fun startedLearningGivesASkill() {
        val hint = ProfileHints.find("I started learning Kotlin.").single()
        assertEquals("skills", hint.key)
        assertEquals("Kotlin", hint.value)
    }

    @Test fun completedACourseGivesASkill() {
        assertEquals(Hint("skills", "Photography", listOf("photography")), ProfileHints.find("completed a course in Photography").single())
    }

    @Test fun speakingALanguageGivesALanguage() {
        assertEquals("languages", ProfileHints.find("I speak Hindi.").single().key)
    }

    @Test fun anEmptyValueOrAnUnrelatedSentenceGivesNothing() {
        assertTrue(ProfileHints.find("I live in .").isEmpty())
        assertTrue(ProfileHints.find("Pune is a nice place to walk.").isEmpty())
    }

    @Test fun finishingSomethingThatIsNoCourseSaysNothingAboutMySkills() {
        assertTrue(ProfileHints.find("Finished the report.").isEmpty())
        assertEquals("Design", ProfileHints.find("I finished a course in Design yesterday").single().value)
    }

    @Test fun theValueEndsWhereTheSentenceGoesOn() {
        assertEquals("Pune", ProfileHints.find("I live in Pune and work from home").single().value)
    }
}
