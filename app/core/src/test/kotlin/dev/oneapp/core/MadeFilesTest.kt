package dev.oneapp.core

import dev.oneapp.core.model.*
import dev.oneapp.core.sync.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.time.LocalDate
import java.util.zip.ZipInputStream
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MadeFilesTest {
    private fun text(name: String) = String(MadeUp.file(name), Charsets.UTF_8)

    @Test fun oneProjectsFileReadsWithNoBadEntry() {
        val file = assertIs<OneProjects>(readOneFile(text("one-projects.json")))
        assertEquals(emptyList(), file.bad)
        assertEquals(listOf("Photo book", "Balcony garden", "Book club notes"), file.projects.map { it.title })
        val book = file.projects[0]
        assertEquals("notion:p1", book.key)
        assertEquals("A printed book of the trip", book.purpose)
        assertEquals(listOf("album"), book.names)
        assertEquals(LocalDate.parse("2026-03-01"), book.createdOn)
        assertEquals(LocalDate.parse("2026-11-02"), book.lastWorkedOn)
        assertEquals("Chose the layout, photos not sorted", book.leftOff)
        assertEquals("Sort the photos", book.nextStep)
        assertEquals(1, book.decisions.size)
        assertEquals("Print with Printly", book.decisions[0].choice)
        assertEquals(listOf("Home printer"), book.decisions[0].rejected)
        assertEquals("Better paper", book.decisions[0].reason)
        assertEquals(LocalDate.parse("2026-08-01"), book.decisions[0].on)
        assertEquals(listOf("Printly"), book.decisions[0].leansOn)
        assertEquals("Book club notes", file.projects[2].title)
    }

    @Test fun oneInterestsFileReadsWithNoBadEntry() {
        val file = assertIs<OneInterests>(readOneFile(text("one-interests.json")))
        assertEquals(emptyList(), file.bad)
        assertEquals(listOf("What moves gold", "Japanese policy"), file.topics.map { it.title })
        val gold = file.topics[0]
        assertEquals("What moves the price of gold", gold.sentence)
        assertEquals(listOf("Central bank buying"), gold.lookFor)
        assertEquals(listOf(OneQuery("gold price central bank", Place.NEWS, "en")), gold.queries)
        assertEquals(listOf("gold"), gold.must)
        assertEquals(listOf("central bank"), gold.may)
        assertEquals(listOf("jewellery"), gold.not)
        assertEquals(1.0, gold.everyDays)
        assertEquals(2.0, file.topics[1].everyDays)
        assertEquals(listOf(OneSource("https://printnotes.example/feed.atom", SourceKind.FEED, "Paper and print notes", 3)), file.sources)
        assertEquals(listOf(OneProfile("skills", "Skills", "writing", listOf("writing"))), file.profile)
        val fellowship = file.opportunities.single()
        assertEquals("Data writing fellowship", fellowship.title)
        assertEquals(OppKind.FUNDING, fellowship.kind)
        assertEquals(LocalDate.parse("2027-02-01"), fellowship.deadline)
        assertEquals(OppState.INTERESTED, fellowship.state)
        assertEquals("Ask for a reference first", fellowship.note)
    }

    @Test fun keepZipHoldsThreeNotesAndOnePicture() {
        val entries = ZipInputStream(MadeUp.keepZip().inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.map { it.name to zip.readBytes() }.toList()
        }
        assertEquals(4, entries.size)
        assertTrue(entries.all { it.first.startsWith("Takeout/Keep/") })
        val notes = entries.filter { it.first.endsWith(".json") }
        assertEquals(3, notes.size)
        val pictures = entries.filter { it.first.endsWith(".jpg") }
        assertEquals(1, pictures.size)
        assertEquals("Takeout/Keep/photo-1.jpg", pictures.single().first)
        assertTrue(pictures.single().second.isNotEmpty())

        val parsed = notes.map { Json.parseToJsonElement(String(it.second, Charsets.UTF_8)).jsonObject }
        assertEquals(listOf("Paper samples", "Old printer quote", "Balcony shopping"), parsed.map { it.getValue("title").jsonPrimitive.content })
        assertEquals(
            listOf(1794285000000000L, 1794371400000000L, 1794457800000000L),
            parsed.map { it.getValue("createdTimestampUsec").jsonPrimitive.content.toLong() })
        assertEquals("photo-1.jpeg", parsed[0].getValue("attachments").jsonArray.single().jsonObject.getValue("filePath").jsonPrimitive.content)
        assertEquals("₹1,400 for 40 pages", parsed[1].getValue("textContent").jsonPrimitive.content)
    }

    @Test fun focusAnchorBackupHoldsTheInventedRows() {
        val root = Json.parseToJsonElement(text("focusanchor.json")).jsonObject
        assertEquals(2, root.getValue("backup_version").jsonPrimitive.int)
        assertEquals("Home", root.getValue("domains").jsonArray.single().jsonObject.getValue("name").jsonPrimitive.content)

        val goal = root.getValue("goals").jsonArray.single().jsonObject
        assertEquals("Print the photo book", goal.getValue("title").jsonPrimitive.content)
        val milestones = goal.getValue("milestones").jsonArray.map { it.jsonObject }
        assertEquals(2, milestones.size)
        assertEquals(1, milestones.count { it.getValue("done").jsonPrimitive.content == "true" })

        val project = root.getValue("projects").jsonArray.single().jsonObject
        assertEquals("Photo book", project.getValue("title").jsonPrimitive.content)
        assertEquals("doing", project.getValue("status").jsonPrimitive.content)
        assertEquals("g1", project.getValue("goal_id").jsonPrimitive.content)

        val tasks = root.getValue("tasks").jsonArray.map { it.jsonObject }
        val sort = tasks.single { it.getValue("title").jsonPrimitive.content == "Sort the photos" }
        assertEquals("p1", sort.getValue("project_id").jsonPrimitive.content)
        assertEquals("true", sort.getValue("is_started").jsonPrimitive.content)
        assertEquals("done", tasks.single { it.getValue("title").jsonPrimitive.content == "Measure the ledge" }.getValue("state").jsonPrimitive.content)

        val habit = root.getValue("habits").jsonArray.single().jsonObject
        assertEquals("Water the herbs", habit.getValue("title").jsonPrimitive.content)
        assertEquals(4, habit.getValue("target_reps").jsonPrimitive.int)
        assertEquals(7, habit.getValue("window_days").jsonPrimitive.int)
        assertEquals(2, habit.getValue("logs").jsonArray.size)

        val vault = root.getValue("vault_notes").jsonArray.map { it.jsonObject }
        val paper = vault.single { it.getValue("uid").jsonPrimitive.content == "keep-1794285000000000" }
        assertTrue(paper.getValue("text").jsonPrimitive.content.contains("Matte at 170 g looks best."))
        val drip = vault.single { it.getValue("uid").jsonPrimitive.content == "app-1" }
        assertTrue(drip.getValue("text").jsonPrimitive.content.contains("Drip kit: ask at the nursery."))

        val interest = root.getValue("interests").jsonArray.single().jsonObject
        assertEquals("Container gardening", interest.getValue("name").jsonPrimitive.content)
        assertEquals(7, interest.getValue("frequency_days").jsonPrimitive.int)
        val finding = root.getValue("developments").jsonArray.single().jsonObject
        assertEquals("A self-watering pot", finding.getValue("title").jsonPrimitive.content)
    }
}
