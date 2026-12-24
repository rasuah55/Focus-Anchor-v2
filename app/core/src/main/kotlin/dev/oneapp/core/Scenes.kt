package dev.oneapp.core

import dev.oneapp.core.model.*
import dev.oneapp.core.sync.OneInterests
import dev.oneapp.core.sync.OneProject
import dev.oneapp.core.sync.OneProjects
import dev.oneapp.core.sync.readOneFile
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * The made-up scenes of 09-tests.md, "The seven moments": the rows one moment needs, laid out from the day it is set on.
 * [of] moves every date to the day of `now`, so a debug build fills an app for today. The same name and `now` give the same rows.
 */
object Scenes {
    val names: List<String> = listOf("morning", "share", "balcony", "away", "week", "full")

    fun of(name: String, now: Long): MadeUp.Made = when (name) {
        "morning" -> Scene(name, now, "2027-01-04").morning()
        "share" -> Scene(name, now, "2027-01-04").share()
        "balcony" -> Scene(name, now, "2026-12-22").balcony()
        "away" -> Scene(name, now, "2027-01-04").away()
        "week" -> Scene(name, now, "2027-01-04").week()
        "full" -> MadeUp.data(MadeUp.Size.NORMAL, now)
        else -> throw IllegalArgumentException("No scene $name")
    }
}

private val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

/** One scene's rows. Dates are written for the anchor day and moved by the days between it and today. */
private class Scene(private val name: String, private val now: Long, anchor: String) {
    private val shift = ChronoUnit.DAYS.between(LocalDate.parse(anchor), Instant.ofEpochMilli(now).atZone(ZONE).toLocalDate())
    private val projects = mutableListOf<Project>()
    private val notes = mutableListOf<Note>()
    private val tasks = mutableListOf<Task>()
    private val decisions = mutableListOf<Decision>()
    private val topics = mutableListOf<Topic>()
    private val sources = mutableListOf<Source>()
    private val findings = mutableListOf<Finding>()
    private val findingSources = mutableListOf<FindingSource>()
    private val links = mutableListOf<Link>()

    fun morning(): MadeUp.Made {
        val photoBook = fileProject("notion:p1", ProjectState.ACTIVE)
        note("printers", "Compared two printers, the cheaper one is fine.", "2027-01-02", photoBook)
        task("form", "Send the form", photoBook.id, TaskState.OPEN, "2027-01-02", dueOn = day("2027-01-08"))
        interestsAndSources()
        return made()
    }

    fun share(): MadeUp.Made {
        val photoBook = fileProject("notion:p1", ProjectState.ACTIVE)
        val balcony = fileProject("notion:p2", ProjectState.ACTIVE)
        note("matte", "Matte at 170 g looks best.", "2027-01-02", photoBook)
        note("mint", "Mint needs a clay pot, not plastic.", "2027-01-03", balcony)
        return made()
    }

    /** The LONG example of projects.md P2.3, with 2026-12-22 as today. */
    fun balcony(): MadeUp.Made {
        // The file starts its sentences with a capital; the example shows them as I'd have typed them, and my words stay as written.
        val garden = fileProject("notion:p2", ProjectState.ASLEEP).copy(purpose = "herbs I can cook with all year", nextStep = "move the mint to clay")
        projects[projects.lastIndex] = garden
        note("basil", "Basil is fine, the mint died in the plastic pot", "2026-07-24", garden)
        decisions += Decision(id("decision:p2:clay"), garden.id, "Clay pots, not plastic", reason = "it cracked", decidedAt = at("2026-06-02"))
        val greenDrop = decisions.single { it.choice == "GreenDrop for watering" }
        val news = Finding(id("finding:greendrop"), kind = FindingKind.NEWS, title = "GreenDrop kit discontinued",
            what = "The GreenDrop watering kit is no longer sold.", url = "https://greendrop.in/kit",
            publishedAt = at("2026-10-03"), foundAt = at("2026-10-03"))
        findings += news
        findingSources += FindingSource(id("source:greendrop"), news.id, 0, url = "https://greendrop.in/kit", canonicalUrl = "https://greendrop.in/kit",
            title = news.title, site = "greendrop.in")
        links += link(Kind.FINDING, news.id, Kind.DECISION, greenDrop.id, LinkRole.CHANGES, "2026-10-03")
        listOf("Order soil", "Order two more clay pots", "Check the drip kit").forEach { task(it, it, garden.id, TaskState.OPEN, "2026-07-20") }
        listOf("Line the planters", "Buy the first clay pot", "Test the drip kit", "Move the basil", "Water the herbs", "Label the pots",
            "Clear the ledge", "Pick the seeds", "Sow the cress").forEach { task(it, it, garden.id, TaskState.DONE, "2026-06-20", doneOn = "2026-07-01") }
        return made()
    }

    fun away(): MadeUp.Made {
        val photoBook = fileProject("notion:p1", ProjectState.ACTIVE)
        note("reference", "Ask a teacher for a reference letter.", "2026-12-30", photoBook)
        findings += Finding(id("finding:fellowship"), kind = FindingKind.OPPORTUNITY, title = "Fellowship for climate writers opens",
            what = "Applications for the climate writers fellowship close on 29 January.", url = "https://fellowship.example/apply",
            deadline = day("2027-01-29"), publishedAt = at("2027-01-01"), foundAt = at("2027-01-01"))
        return made()
    }

    fun week(): MadeUp.Made {
        val photoBook = fileProject("notion:p1", ProjectState.ACTIVE)
        decisions += Decision(id("decision:week:paper"), photoBook.id, "Matte 170 g paper", reason = "Looks best on the wall", decidedAt = at("2026-12-20"))
        note("jam", "The printer jammed on damp paper. Dry paper fixed it.", "2027-01-02", photoBook, UpdateKind.PROBLEM)
        task("sort", "Sort the photos", photoBook.id, TaskState.DONE, "2027-01-01", doneOn = "2027-01-02")
        task("ledge", "Measure the ledge", photoBook.id, TaskState.DONE, "2027-01-01", doneOn = "2027-01-03")
        findings += Finding(id("finding:paper"), kind = FindingKind.NEWS, title = "Matte paper costs 40% more",
            what = "Matte paper rose 40% this year at two shops.", url = "https://paperdesk.example/prices",
            publishedAt = at("2027-01-02"), foundAt = at("2027-01-02"), state = FindingState.READ)
        val tax = project("tax", "Tax papers", "Papers for the tax form", "2026-12-01", sensitive = true)
        decisions += Decision(id("decision:week:receipts"), tax.id, "Keep receipts in the blue folder", reason = "Easier to find", decidedAt = at("2026-12-28"))
        return made()
    }

    private fun id(key: String) = Ids.from("scene|$name|$key")

    /** The date written for the anchor day, moved to today. */
    private fun day(date: String): String = LocalDate.parse(date).plusDays(shift).toString()

    private fun at(date: String, hour: Int = 12): Long = LocalDate.parse(day(date)).atTime(hour, 0).atZone(ZONE).toInstant().toEpochMilli()

    private fun text(file: String) = String(MadeUp.file(file), Charsets.UTF_8)

    /** A project of one-projects.json, with its decisions. Its dates are the file's. */
    private fun fileProject(key: String, state: ProjectState): Project {
        val p: OneProject = (readOneFile(text("one-projects.json")) as OneProjects).projects.single { it.key == key }
        val lastWork = p.lastWorkedOn?.toString() ?: p.createdOn?.toString() ?: "2026-12-01"
        val row = Project(id = id("project:$key"), title = p.title, purpose = p.purpose, names = p.names, field = p.field, state = state,
            stateSince = at(lastWork), lastWorkAt = at(lastWork), nextStep = p.nextStep, nextStepAt = p.nextStep?.let { at(lastWork) },
            createdAt = at(p.createdOn?.toString() ?: lastWork), updatedAt = at(lastWork))
        p.decisions.forEachIndexed { i, d ->
            decisions += Decision(id("decision:$key:$i"), row.id, d.choice, rejected = d.rejected, reason = d.reason, leansOn = d.leansOn,
                decidedAt = at(d.on?.toString() ?: lastWork))
        }
        projects += row
        return row
    }

    private fun project(key: String, title: String, purpose: String, date: String, sensitive: Boolean = false): Project {
        val row = Project(id = id("project:$key"), title = title, purpose = purpose, stateSince = at(date), lastWorkAt = at(date),
            sensitive = sensitive, createdAt = at(date), updatedAt = at(date))
        projects += row
        return row
    }

    private fun note(key: String, text: String, date: String, about: Project, updateKind: UpdateKind = UpdateKind.NONE) {
        val row = Note(id = id("note:$key"), text = text, filing = Filing.SURE, updateKind = updateKind, createdAt = at(date), updatedAt = at(date))
        notes += row
        links += link(Kind.NOTE, row.id, Kind.PROJECT, about.id, LinkRole.IN, date)
    }

    private fun task(key: String, text: String, projectId: String, state: TaskState, date: String, dueOn: String? = null, doneOn: String? = null) {
        tasks += Task(id = id("task:$key"), text = text, projectId = projectId, state = state, dueOn = dueOn, createdAt = at(date),
            updatedAt = at(doneOn ?: date), doneAt = doneOn?.let { at(it) })
    }

    /** The two made-up interest topics of one-interests.json and their source, followed. */
    private fun interestsAndSources() {
        val file = readOneFile(text("one-interests.json")) as OneInterests
        file.topics.forEach { t ->
            topics += Topic(id = id("topic:${t.key}"), kind = TopicKind.INTEREST, title = t.title ?: t.sentence, sentence = t.sentence,
                plan = TopicPlan(lookFor = t.lookFor, queries = t.queries.map { PlanQuery(it.text, it.place ?: Place.NEWS, it.language ?: "en") },
                    must = t.must, may = t.may, not = t.not, everyDays = t.everyDays ?: 2.0),
                state = TopicState.ACTIVE, stateSince = at("2026-12-20"), everyDays = t.everyDays ?: 2.0,
                createdAt = at("2026-12-20"), updatedAt = now)
        }
        file.sources.forEach { s ->
            sources += Source(id = id("source:${s.address}"), kind = s.kind ?: SourceKind.FEED, title = s.title ?: s.address, address = s.address,
                trust = s.trust ?: 1, trustWhy = "Made up", trustBy = By.ME, picked = true, createdAt = now)
        }
    }

    private fun link(fromKind: Kind, fromId: String, toKind: Kind, toId: String, role: LinkRole, date: String) = Link(
        id = id("link:$fromId:$toId:${role.name}"), fromKind = fromKind, fromId = fromId, toKind = toKind, toId = toId, role = role,
        by = By.APP, createdAt = at(date))

    private fun made() = MadeUp.Made(projects = projects, notes = notes, photos = emptyList(), tasks = tasks, decisions = decisions,
        topics = topics, sources = sources, findings = findings, findingSources = findingSources, digests = emptyList(), logs = emptyList(),
        opportunities = emptyList(), postIdeas = emptyList(), goals = emptyList(), milestones = emptyList(), habits = emptyList(),
        habitDays = emptyList(), timeEntries = emptyList(), links = links)
}
