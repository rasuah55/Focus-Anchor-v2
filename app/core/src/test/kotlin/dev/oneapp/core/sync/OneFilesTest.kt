package dev.oneapp.core.sync

import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.OppState
import dev.oneapp.core.model.Place
import dev.oneapp.core.model.SourceKind
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OneFilesTest {
    private val projectsExample = """
        {"format": "one-projects", "version": 1, "projects": [
         {"key": "notion:p1", "title": "Photo book", "purpose": "A printed book of the trip", "names": ["album"], "field": "design",
          "repo": "https://github.com/example/photo-book", "createdOn": "2026-03-01", "lastWorkedOn": "2026-11-02",
          "leftOff": "Chose the layout, photos not sorted", "nextStep": "Sort the photos",
          "decisions": [{"choice": "Print with Printly", "rejected": ["Home printer"], "reason": "Better paper", "on": "2026-08-01", "leansOn": ["Printly"]}]}]}
    """.trimIndent()

    private val interestsExample = """
        {"format": "one-interests", "version": 1,
         "topics": [{"key": "t1", "sentence": "What moves the price of gold", "title": "What moves gold", "area": "Finance",
           "lookFor": ["Central bank buying"], "queries": [{"text": "gold price central bank", "place": "NEWS", "language": "en"}],
           "must": ["gold"], "may": ["central bank"], "not": ["jewellery"], "everyDays": 2}],
         "sources": [{"address": "https://example.org/feed.xml", "kind": "FEED", "title": "Gold notes", "trust": 4, "topic": "t1"}],
         "profile": [{"key": "education", "label": "Education", "value": "BA Economics", "words": ["economics"]}],
         "opportunities": [{"key": "o1", "title": "Data writing fellowship", "url": "https://example.org/apply", "kind": "FUNDING",
           "deadline": "2027-02-01", "state": "INTERESTED", "note": "Ask for a reference first"}]}
    """.trimIndent()

    private fun projectFile(vararg projects: String) =
        """{"format": "one-projects", "version": 1, "projects": [${projects.joinToString(",")}]}"""

    private fun topicFile(vararg topics: String) =
        """{"format": "one-interests", "version": 1, "topics": [${topics.joinToString(",")}]}"""

    private fun project(key: String, title: String = "Title $key") = """{"key": "$key", "title": "$title"}"""

    private fun projectsOf(text: String): OneProjects = assertIs<OneProjects>(readOneFile(text))

    private fun interestsOf(text: String): OneInterests = assertIs<OneInterests>(readOneFile(text))

    @Test fun projectsExampleParsesEveryField() {
        val file = projectsOf(projectsExample)
        assertEquals(emptyList(), file.bad)
        val project = file.projects.single()
        assertEquals("notion:p1", project.key)
        assertEquals("Photo book", project.title)
        assertEquals("A printed book of the trip", project.purpose)
        assertEquals(listOf("album"), project.names)
        assertEquals("design", project.field)
        assertEquals("https://github.com/example/photo-book", project.repo)
        assertEquals(LocalDate.of(2026, 3, 1), project.createdOn)
        assertEquals(LocalDate.of(2026, 11, 2), project.lastWorkedOn)
        assertEquals("Chose the layout, photos not sorted", project.leftOff)
        assertEquals("Sort the photos", project.nextStep)
        val decision = project.decisions.single()
        assertEquals("Print with Printly", decision.choice)
        assertEquals(listOf("Home printer"), decision.rejected)
        assertEquals("Better paper", decision.reason)
        assertEquals(LocalDate.of(2026, 8, 1), decision.on)
        assertEquals(listOf("Printly"), decision.leansOn)
    }

    @Test fun interestsExampleParsesEveryField() {
        val file = interestsOf(interestsExample)
        assertEquals(emptyList(), file.bad)
        val topic = file.topics.single()
        assertEquals("t1", topic.key)
        assertEquals("What moves the price of gold", topic.sentence)
        assertEquals("What moves gold", topic.title)
        assertEquals("Finance", topic.area)
        assertEquals(listOf("Central bank buying"), topic.lookFor)
        val query = topic.queries.single()
        assertEquals("gold price central bank", query.text)
        assertEquals(Place.NEWS, query.place)
        assertEquals("en", query.language)
        assertEquals(listOf("gold"), topic.must)
        assertEquals(listOf("central bank"), topic.may)
        assertEquals(listOf("jewellery"), topic.not)
        assertEquals(2.0, topic.everyDays)
        val source = file.sources.single()
        assertEquals("https://example.org/feed.xml", source.address)
        assertEquals(SourceKind.FEED, source.kind)
        assertEquals("Gold notes", source.title)
        assertEquals(4, source.trust)
        assertEquals("t1", source.topic)
        val profile = file.profile.single()
        assertEquals("education", profile.key)
        assertEquals("Education", profile.label)
        assertEquals("BA Economics", profile.value)
        assertEquals(listOf("economics"), profile.words)
        val opportunity = file.opportunities.single()
        assertEquals("o1", opportunity.key)
        assertEquals("Data writing fellowship", opportunity.title)
        assertEquals(OppKind.FUNDING, opportunity.kind)
        assertEquals("https://example.org/apply", opportunity.url)
        assertEquals(LocalDate.of(2027, 2, 1), opportunity.deadline)
        assertEquals(OppState.INTERESTED, opportunity.state)
        assertEquals("Ask for a reference first", opportunity.note)
    }

    @Test fun projectWithoutTitleIsListedAndTheRestKept() {
        val file = projectsOf(projectFile(project("a"), """{"key": "b"}""", project("c")))
        assertEquals(listOf("a", "c"), file.projects.map { it.key })
        assertEquals(listOf("project 2 has no title"), file.bad)
    }

    @Test fun projectWithoutKeyIsListed() {
        val file = projectsOf(projectFile("""{"title": "Lost"}""", project("b")))
        assertEquals(listOf("b"), file.projects.map { it.key })
        assertEquals(listOf("project 1 has no key"), file.bad)
    }

    @Test fun titleThatIsNotTextIsListed() {
        val file = projectsOf(projectFile("""{"key": "a", "title": 5}"""))
        assertEquals(emptyList(), file.projects)
        assertEquals(listOf("project 1 has no title"), file.bad)
    }

    @Test fun blankTitleIsListed() {
        val file = projectsOf(projectFile("""{"key": "a", "title": "   "}"""))
        assertEquals(listOf("project 1 has no title"), file.bad)
    }

    @Test fun decisionWithoutChoiceDropsOnlyThatDecision() {
        val file = projectsOf(projectFile(
            """{"key": "a", "title": "A", "decisions": [{"choice": "Yes"}, {"reason": "No choice here"}, {"choice": "Later"}]}""",
        ))
        assertEquals(listOf("Yes", "Later"), file.projects.single().decisions.map { it.choice })
        assertEquals(listOf("project 1, decision 2 has no choice"), file.bad)
    }

    @Test fun decisionThatIsNotAnObjectIsListed() {
        val file = projectsOf(projectFile("""{"key": "a", "title": "A", "decisions": ["Yes"]}"""))
        assertEquals(emptyList(), file.projects.single().decisions)
        assertEquals(listOf("project 1, decision 1 isn't an object"), file.bad)
    }

    @Test fun badDateIsKeptWithoutItAndNamed() {
        val file = projectsOf(projectFile("""{"key": "a", "title": "A", "createdOn": "2026-02-30", "lastWorkedOn": "2026-1-01"}"""))
        val project = file.projects.single()
        assertNull(project.createdOn)
        assertNull(project.lastWorkedOn)
        assertEquals(
            listOf(
                "project 1: createdOn isn't a date (YYYY-MM-DD); kept without it",
                "project 1: lastWorkedOn isn't a date (YYYY-MM-DD); kept without it",
            ),
            file.bad,
        )
    }

    @Test fun dateThatIsNotTextIsNamed() {
        val file = projectsOf(projectFile("""{"key": "a", "title": "A", "createdOn": 20260301}"""))
        assertNull(file.projects.single().createdOn)
        assertEquals(listOf("project 1: createdOn isn't text; kept without it"), file.bad)
    }

    @Test fun blankOptionalTextIsNullWithoutAMessage() {
        val file = projectsOf(projectFile("""{"key": "a", "title": "A", "purpose": "", "repo": " "}"""))
        assertNull(file.projects.single().purpose)
        assertNull(file.projects.single().repo)
        assertEquals(emptyList(), file.bad)
    }

    @Test fun missingOptionalFieldsAreNullOrEmpty() {
        val only = projectsOf(projectFile(project("a"))).projects.single()
        assertNull(only.purpose)
        assertEquals(emptyList(), only.names)
        assertNull(only.createdOn)
        assertNull(only.lastWorkedOn)
        assertNull(only.leftOff)
        assertNull(only.nextStep)
        assertEquals(emptyList(), only.decisions)
    }

    @Test fun blankAndNonTextNamesAreLeftOutAndNamed() {
        val file = projectsOf(projectFile("""{"key": "a", "title": "A", "names": ["album", "", 3, "trip"]}"""))
        assertEquals(listOf("album", "trip"), file.projects.single().names)
        assertEquals(
            listOf(
                "project 1: names item 2 is empty or isn't text; left out",
                "project 1: names item 3 is empty or isn't text; left out",
            ),
            file.bad,
        )
    }

    @Test fun namesThatIsNotAListIsNamed() {
        val file = projectsOf(projectFile("""{"key": "a", "title": "A", "names": "album"}"""))
        assertEquals(emptyList(), file.projects.single().names)
        assertEquals(listOf("project 1: names isn't a list; kept without it"), file.bad)
    }

    @Test fun repeatedKeyIsListedAndTheFirstKept() {
        val file = projectsOf(projectFile(project("notion:p1", "First"), project("notion:p1", "Second")))
        assertEquals(listOf("First"), file.projects.map { it.title })
        assertEquals(listOf("project 2 repeats key notion:p1"), file.bad)
    }

    @Test fun entryThatIsNotAnObjectIsListed() {
        val file = projectsOf(projectFile(project("a"), "\"just text\"", project("c")))
        assertEquals(listOf("a", "c"), file.projects.map { it.key })
        assertEquals(listOf("project 2 isn't an object"), file.bad)
    }

    @Test fun projectsThatIsNotAListIsNamedAndTheFileStillReads() {
        val file = projectsOf("""{"format": "one-projects", "version": 1, "projects": {"key": "a"}}""")
        assertEquals(emptyList(), file.projects)
        assertEquals(listOf("file: projects isn't a list; kept without it"), file.bad)
    }

    @Test fun emptyFilesGiveNothingAndNoProblems() {
        assertEquals(OneProjects(emptyList(), emptyList()), readOneFile("""{"format": "one-projects", "version": 1, "projects": []}"""))
        val interests = interestsOf("""{"format": "one-interests", "version": 1}""")
        assertEquals(emptyList(), interests.topics)
        assertEquals(emptyList(), interests.sources)
        assertEquals(emptyList(), interests.profile)
        assertEquals(emptyList(), interests.opportunities)
        assertEquals(emptyList(), interests.bad)
    }

    @Test fun unknownFieldsAreSkipped() {
        val file = projectsOf(projectFile("""{"key": "a", "title": "A", "color": "red", "tasks": [{"text": "x"}]}"""))
        assertEquals("A", file.projects.single().title)
        assertEquals(emptyList(), file.bad)
    }

    @Test fun topicWithoutSentenceIsListedAndTheRestKept() {
        val file = interestsOf(topicFile("""{"key": "t1", "sentence": "One"}""", """{"key": "t2", "title": "No sentence"}"""))
        assertEquals(listOf("t1"), file.topics.map { it.key })
        assertEquals(listOf("topic 2 has no sentence"), file.bad)
    }

    @Test fun repeatedTopicKeyIsListed() {
        val file = interestsOf(topicFile("""{"key": "t1", "sentence": "One"}""", """{"key": "t1", "sentence": "Two"}"""))
        assertEquals(listOf("One"), file.topics.map { it.sentence })
        assertEquals(listOf("topic 2 repeats key t1"), file.bad)
    }

    @Test fun queryOfTwelveWordsIsKeptAndThirteenIsLeftOut() {
        val twelve = (1..12).joinToString(" ") { "w$it" }
        val thirteen = (1..13).joinToString(" ") { "w$it" }
        val file = interestsOf(topicFile(
            """{"key": "t1", "sentence": "One", "queries": [{"text": "$twelve"}, {"text": "$thirteen"}]}""",
        ))
        assertEquals(listOf(twelve), file.topics.single().queries.map { it.text })
        assertEquals(listOf("topic 1, query 2 has more than 12 words"), file.bad)
    }

    @Test fun queryWithoutTextIsLeftOut() {
        val file = interestsOf(topicFile("""{"key": "t1", "sentence": "One", "queries": [{"place": "NEWS"}]}"""))
        assertEquals(emptyList(), file.topics.single().queries)
        assertEquals(listOf("topic 1, query 1 has no text"), file.bad)
    }

    @Test fun unknownPlaceIsKeptWithoutPlaceAndNamed() {
        val file = interestsOf(topicFile("""{"key": "t1", "sentence": "One", "queries": [{"text": "gold", "place": "BLOG"}]}"""))
        val query = file.topics.single().queries.single()
        assertEquals("gold", query.text)
        assertNull(query.place)
        assertEquals(listOf("topic 1, query 1: place isn't a value this format allows; kept without it"), file.bad)
    }

    @Test fun missingPlaceAndLanguageStayNull() {
        val query = interestsOf(topicFile("""{"key": "t1", "sentence": "One", "queries": [{"text": "gold"}]}"""))
            .topics.single().queries.single()
        assertNull(query.place)
        assertNull(query.language)
    }

    @Test fun languageMustBeTwoLetters() {
        val file = interestsOf(topicFile("""{"key": "t1", "sentence": "One", "queries": [{"text": "gold", "language": "eng"}]}"""))
        assertNull(file.topics.single().queries.single().language)
        assertEquals(listOf("topic 1, query 1: language isn't two letters; kept without it"), file.bad)
    }

    @Test fun everyDaysMustBeAboveZero() {
        val zero = interestsOf(topicFile("""{"key": "t1", "sentence": "One", "everyDays": 0}"""))
        assertNull(zero.topics.single().everyDays)
        assertEquals(listOf("topic 1: everyDays isn't a number of days above 0; kept without it"), zero.bad)
        assertEquals(0.5, interestsOf(topicFile("""{"key": "t1", "sentence": "One", "everyDays": 0.5}""")).topics.single().everyDays)
    }

    @Test fun trustOutsideOneToFiveIsKeptWithoutAndNamed() {
        val six = interestsOf("""{"format": "one-interests", "version": 1, "sources": [{"address": "https://a.org", "trust": 6}]}""")
        assertNull(six.sources.single().trust)
        assertEquals(listOf("source 1: trust isn't a whole number from 1 to 5; kept without it"), six.bad)
        val one = interestsOf("""{"format": "one-interests", "version": 1, "sources": [{"address": "https://a.org", "trust": 1}]}""")
        assertEquals(1, one.sources.single().trust)
        val five = interestsOf("""{"format": "one-interests", "version": 1, "sources": [{"address": "https://a.org", "trust": 5}]}""")
        assertEquals(5, five.sources.single().trust)
    }

    @Test fun trustAsTextIsNotAccepted() {
        val file = interestsOf("""{"format": "one-interests", "version": 1, "sources": [{"address": "https://a.org", "trust": "4"}]}""")
        assertNull(file.sources.single().trust)
        assertEquals(listOf("source 1: trust isn't a whole number from 1 to 5; kept without it"), file.bad)
    }

    @Test fun sourceWithoutHttpsAddressIsListed() {
        val file = interestsOf(
            """{"format": "one-interests", "version": 1, "sources": [{"address": "http://a.org/feed"}, {"title": "none"}, {"address": "https://b.org"}]}""",
        )
        assertEquals(listOf("https://b.org"), file.sources.map { it.address })
        assertEquals(listOf("source 1 has no https address", "source 2 has no address"), file.bad)
    }

    @Test fun sourceKindIsOneOfTheSourceKinds() {
        val file = interestsOf(
            """{"format": "one-interests", "version": 1,
               "sources": [{"address": "https://a.org", "kind": "SITE"}, {"address": "https://b.org", "kind": "TWEET"}]}""",
        )
        assertEquals(listOf(SourceKind.SITE, null), file.sources.map { it.kind })
        assertEquals(listOf("source 2: kind isn't a value this format allows; kept without it"), file.bad)
    }

    @Test fun sourceWithoutTopicKeepsItsTopicAsNull() {
        val source = interestsOf("""{"format": "one-interests", "version": 1, "sources": [{"address": "https://a.org"}]}""").sources.single()
        assertNull(source.topic)
        assertNull(source.kind)
        assertNull(source.title)
        assertNull(source.trust)
    }

    @Test fun profileNeedsKeyLabelAndValue() {
        val file = interestsOf(
            """{"format": "one-interests", "version": 1, "profile": [{"key": "a", "label": "A"}, {"key": "b", "label": "B", "value": "x"}]}""",
        )
        assertEquals(listOf("b"), file.profile.map { it.key })
        assertEquals(listOf("profile 1 has no value"), file.bad)
    }

    @Test fun opportunityWithoutKnownKindIsListed() {
        val file = interestsOf(
            """{"format": "one-interests", "version": 1,
               "opportunities": [{"key": "o1", "title": "Job", "kind": "JOB"}, {"key": "o2", "title": "Grant", "kind": "GAP"}]}""",
        )
        assertEquals(listOf("o2"), file.opportunities.map { it.key })
        assertEquals(listOf("opportunity 1 has no kind"), file.bad)
    }

    @Test fun opportunityStateIsInterestedOrInProgressOnly() {
        val file = interestsOf(
            """{"format": "one-interests", "version": 1, "opportunities": [
                {"key": "o1", "title": "A", "kind": "WORK", "state": "DONE"},
                {"key": "o2", "title": "B", "kind": "WORK", "state": "IN_PROGRESS"}]}""",
        )
        assertNull(file.opportunities[0].state)
        assertEquals(OppState.IN_PROGRESS, file.opportunities[1].state)
        assertEquals(listOf("opportunity 1: state isn't a value this format allows; kept without it"), file.bad)
    }

    @Test fun opportunityOptionalFieldsStayNull() {
        val opportunity = interestsOf(
            """{"format": "one-interests", "version": 1, "opportunities": [{"key": "o1", "title": "A", "kind": "EVENT"}]}""",
        ).opportunities.single()
        assertEquals(OppKind.EVENT, opportunity.kind)
        assertNull(opportunity.url)
        assertNull(opportunity.deadline)
        assertNull(opportunity.state)
        assertNull(opportunity.note)
    }

    @Test fun fileMadeForANewerVersionIsNewer() {
        assertEquals(Newer(2), readOneFile("""{"format": "one-projects", "version": 2, "projects": []}"""))
        assertEquals(Newer(7), readOneFile("""{"format": "one-interests", "version": 7}"""))
    }

    @Test fun unknownFormatsAreUnknown() {
        assertEquals(Unknown, readOneFile("""{"format": "one-tasks", "version": 1, "tasks": []}"""))
        assertEquals(Unknown, readOneFile("""{"version": 1, "projects": []}"""))
        assertEquals(Unknown, readOneFile("""{"format": 1, "version": 1}"""))
    }

    @Test fun notJsonOrNotAnObjectIsUnknown() {
        assertEquals(Unknown, readOneFile("this is not json"))
        assertEquals(Unknown, readOneFile(""))
        assertEquals(Unknown, readOneFile("[]"))
        assertEquals(Unknown, readOneFile("\"one-projects\""))
    }

    @Test fun missingOrBadVersionIsUnknown() {
        assertEquals(Unknown, readOneFile("""{"format": "one-projects", "projects": []}"""))
        assertEquals(Unknown, readOneFile("""{"format": "one-projects", "version": "1", "projects": []}"""))
        assertEquals(Unknown, readOneFile("""{"format": "one-projects", "version": 0, "projects": []}"""))
        assertEquals(Unknown, readOneFile("""{"format": "one-projects", "version": 1.5, "projects": []}"""))
    }

    @Test fun neverThrowsOnOddInput() {
        val odd = listOf(
            """{"format": "one-projects", "version": 1, "projects": [null, 3, [], {"key": null}]}""",
            """{"format": "one-interests", "version": 1, "topics": {}, "sources": null, "profile": "x"}""",
            """{"format": "one-interests", "version": 1, "topics": [{"key": "t", "sentence": "s", "queries": [null, {"text": {}}]}]}""",
        )
        for (text in odd) assertIs<OneFile>(readOneFile(text))
    }
}
