package dev.oneapp.core

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.research.First
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId

/** The rows of [MadeUp.data], with the counts of the table in 09-tests.md. Ids and texts depend on the seed, so another seed gives other rows. */
internal object MadeRows {
    private val ZONE = ZoneId.of("Asia/Kolkata")

    /** Totals; the parts in brackets are the active projects. */
    private class Counts(val projects: Int, val activeProjects: Int, val notes: Int, val photos: Int, val tasks: Int, val decisions: Int,
        val topics: Int, val sources: Int, val digests: Int, val findings: Int, val logs: Int, val opportunities: Int, val postIdeas: Int,
        val goals: Int, val habits: Int, val timeEntries: Int)

    private fun counts(size: MadeUp.Size) = when (size) {
        MadeUp.Size.SMALL -> Counts(3, 2, 25, 4, 8, 4, 3, 8, 7, 105, 60, 2, 6, 0, 0, 5)
        MadeUp.Size.NORMAL -> Counts(30, 6, 1500, 200, 300, 90, 30, 60, 365, 10950, 5000, 40, 150, 3, 4, 500)
        MadeUp.Size.FULL -> Counts(100, 12, 10000, 1500, 2000, 400, 100, 100, 1095, 65700, 30000, 200, 500, 10, 10, 3000)
    }

    fun build(size: MadeUp.Size, now: Long, seed: Int): MadeUp.Made = Maker(counts(size), now, seed).all()

    private class Maker(private val c: Counts, private val now: Long, private val seed: Int) {
        private val json = Json

        fun all(): MadeUp.Made {
            val projects = projects()
            val notes = notes()
            val topics = topics()
            val sources = sources()
            val findings = findings(topics)
            val goals = goals()
            val habits = habits()
            return MadeUp.Made(projects = projects, notes = notes, photos = photos(notes), tasks = tasks(projects), decisions = decisions(projects),
                topics = topics, sources = sources, findings = findings, findingSources = findingSources(), digests = digests(findings),
                logs = logs(projects), opportunities = opportunities(), postIdeas = postIdeas(), goals = goals, milestones = milestones(goals),
                habits = habits, habitDays = habitDays(habits), timeEntries = timeEntries(projects),
                links = links(notes, projects, topics, sources))
        }

        private fun id(table: String, i: Int) = Ids.from("made|$seed|$table|$i")
        /** The moment [days] days and [minutes] minutes before now. */
        private fun ago(days: Int, minutes: Int = 0): Long = now - days * DAY_MS - minutes * 60_000L
        private fun dayOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZONE).toLocalDate().toString()
        private fun dayAgo(days: Int) = dayOf(ago(days))
        /** The moment of digest [d] (0 is the oldest); the last one is today. */
        private fun dayMs(d: Int) = now - (c.digests - 1 - d) * DAY_MS
        private fun perDay() = c.findings / c.digests

        private fun projects(): List<Project> = (0 until c.projects).map { i ->
            val title = PROJECT_TITLES[i % PROJECT_TITLES.size] + if (i >= PROJECT_TITLES.size) " ${i / PROJECT_TITLES.size + 1}" else ""
            val lastWork = ago(i)
            Project(id = id("project", i), title = title, purpose = "A made-up line about ${PROJECT_TITLES[i % PROJECT_TITLES.size].lowercase()}",
                state = if (i < c.activeProjects) ProjectState.ACTIVE else ProjectState.ASLEEP, stateSince = now, lastWorkAt = lastWork,
                nextStep = if (i % 3 != 2) "Next step for $title" else null, nextStepAt = if (i % 3 != 2) now else null,
                sensitive = i % 4 == 3, createdAt = ago(i + 30), updatedAt = lastWork)
        }

        private fun notes(): List<Note> = (0 until c.notes).map { i ->
            Note(id = id("note", i), text = noteText(i), title = if (i % 3 == 0) "Note ${i + 1}" else null, origin = NoteOrigin.TYPED,
                filing = if (i % 10 < 8) Filing.SURE else Filing.WAITING, sensitive = i % 30 == 7,
                createdAt = ago(i % 365), updatedAt = ago(i % 365))
        }

        /** 1 in 10 Hindi, 1 in 50 Japanese, 1 in 20 over 120 words, the rest one to six sentences. */
        private fun noteText(i: Int): String {
            if (i % 10 == 0) return HINDI[(i + seed) % HINDI.size]
            if (i % 50 == 1) return JAPANESE[(i + seed) % JAPANESE.size]
            val count = if (i % 20 == 3) 20 else 1 + i % 6
            return (0 until count).joinToString(" ") { k -> SENTENCES[(i + k + seed) % SENTENCES.size] }
        }

        private fun photos(notes: List<Note>): List<Photo> = (0 until c.photos).map { i ->
            Photo(id = id("photo", i), noteId = notes[i % notes.size].id, sha = id("sha", i).replace("-", ""), ext = "jpg",
                width = 1024, height = 768, bytes = 90_000L + i, createdAt = ago(i % 365))
        }

        private fun tasks(projects: List<Project>): List<Task> = (0 until c.tasks).map { i ->
            val state = TASK_STATES[i % TASK_STATES.size]
            Task(id = id("task", i), text = TASKS[(i + seed) % TASKS.size], projectId = projects[i % projects.size].id, state = state,
                doOn = if (i % 2 == 0) dayAgo(i % 7) else null, minutes = 15 + i % 4 * 5,
                energy = listOf(Energy.LOW, Energy.MEDIUM, Energy.HIGH)[i % 3],
                doneAt = if (state == TaskState.DONE) ago(i % 30) else null, createdAt = ago(i % 60 + 1), updatedAt = ago(i % 60 + 1))
        }

        private fun decisions(projects: List<Project>): List<Decision> = (0 until c.decisions).map { i ->
            Decision(id = id("decision", i), projectId = projects[i % projects.size].id, choice = CHOICES[(i + seed) % CHOICES.size],
                rejected = listOf("Home printer"), reason = "Better paper", leansOn = listOf("Printly"), decidedAt = ago(i % 90))
        }

        /** The ready plans from the starter, in order; the 28th and later get a number. One in 10 is paused. */
        private fun topics(): List<Topic> {
            val plans = First.topics
            return (0 until c.topics).map { i ->
                val plan = plans[i % plans.size]
                Topic(id = id("topic", i), kind = TopicKind.INTEREST, title = plan.title + if (i >= plans.size) " ${i / plans.size + 1}" else "",
                    sentence = plan.sentence, plan = plan.plan, state = if (i % 10 == 9) TopicState.PAUSED else TopicState.ACTIVE,
                    stateSince = now, everyDays = plan.everyDays, createdAt = ago(60 + i), updatedAt = now)
            }
        }

        private fun sources(): List<Source> = (0 until c.sources).map { i ->
            Source(id = id("source", i), kind = SourceKind.FEED, title = "Source ${i + 1}", address = "https://source-${i + 1}.example/feed.xml",
                trust = 1 + i % 5, trustWhy = "Made up", createdAt = now)
        }

        /** Two sentences, one with a number. The deadline is on 1 in 20. Every fifth has a second source. */
        private fun findings(topics: List<Topic>): List<Finding> = (0 until c.findings).map { i ->
            val day = i / perDay()
            Finding(id = id("finding", i), kind = FindingKind.NEWS, title = MadeUp.HEADLINES[i % MadeUp.HEADLINES.size],
                what = "Central banks bought ${10 + (i + seed) % 90} tonnes of gold last month. " +
                    "Buying has risen for ${2 + i % 9} months in a row.",
                whyMe = "Made-up reason it matters.", body = "Made-up full text for finding ${i + 1}.",
                topicId = topics[i % topics.size].id, url = "https://news-$i.example/story", publishedAt = dayMs(day) - 2 * HOUR_MS,
                foundAt = dayMs(day) - (i % 10) * HOUR_MS, deadline = if (i % 20 == 0) "2027-02-01" else null,
                importance = (i % 11) / 10.0, relevance = 0.5, confirms = if (i % 5 == 0) 2 else 1, by = WroteBy.RULES)
        }

        private fun findingSources(): List<FindingSource> = (0 until c.findings).flatMap { i ->
            (0 until (if (i % 5 == 0) 2 else 1)).map { k ->
                val url = if (k == 0) "https://news-$i.example/story" else "https://news-$i.example/story-2"
                FindingSource(id = id("finding-source", i * 2 + k), findingId = id("finding", i), position = k, url = url, canonicalUrl = url,
                    title = "Story $i", site = "news-$i.example", role = if (k == 0) SourceRole.MAIN else SourceRole.CONFIRMS)
            }
        }

        /** One digest a day with that day's findings. Two in three are opened. */
        private fun digests(findings: List<Finding>): List<Digest> = (0 until c.digests).map { d ->
            val entries = findings.subList(d * perDay(), (d + 1) * perDay()).map { f ->
                DigestEntry(kind = Kind.FINDING, id = f.id, form = Form.ONE_LINE, line = f.title)
            }
            Digest(id = dayOf(dayMs(d)), kind = DigestKind.DAILY, day = dayOf(dayMs(d)), builtAt = dayMs(d),
                openedAt = if (d % 3 != 2) dayMs(d) + HOUR_MS else null, standing = "Made-up standing for day ${d + 1}",
                parts = listOf(DigestPart(key = "today", title = "Today", entries = entries)))
        }

        private fun logs(projects: List<Project>): List<LogEntry> = (0 until c.logs).map { i ->
            val project = projects[i % projects.size]
            LogEntry(id = id("log", i), at = now - i * 60_000L, by = By.APP, did = "Set the next step",
                action = json.encodeToString(Action.serializer(), Action.SetNextStep(project.id, "Step ${i + 1}")),
                aboutKind = Kind.PROJECT, aboutId = project.id)
        }

        private fun opportunities(): List<Opportunity> = (0 until c.opportunities).map { i ->
            Opportunity(id = id("opportunity", i), oppKind = OPP_KINDS[i % OPP_KINDS.size], organiser = "Made-up organiser ${i + 1}",
                deadline = "2027-02-01", state = if (i % 2 == 0) OppState.NEW else OppState.INTERESTED, fit = 0.5,
                conditions = listOf(Condition("Open to writers", Verdict.UNKNOWN)))
        }

        private fun postIdeas(): List<PostIdea> = (0 until c.postIdeas).map { i ->
            PostIdea(id = id("post-idea", i), point = "A made-up point ${i + 1} about printing", whyNow = "It fits the photo book.",
                subject = "Printing", createdAt = ago(i % 30))
        }

        private fun goals(): List<Goal> = (0 until c.goals).map { i ->
            Goal(id = id("goal", i), title = GOALS[i % GOALS.size], targetOn = "2027-06-30", createdAt = ago(90), updatedAt = now)
        }

        /** Two steps a goal; the first is done. */
        private fun milestones(goals: List<Goal>): List<Milestone> = goals.flatMapIndexed { g, goal ->
            (0 until 2).map { k ->
                Milestone(id = id("milestone", g * 2 + k), goalId = goal.id, title = "Step ${k + 1}", position = k, doneAt = if (k == 0) now else null)
            }
        }

        private fun habits(): List<Habit> = (0 until c.habits).map { i ->
            Habit(id = id("habit", i), title = HABITS[i % HABITS.size], times = 4, windowDays = 7, createdOn = dayAgo(60))
        }

        /** Two days logged for each habit: yesterday and the day before. */
        private fun habitDays(habits: List<Habit>): List<HabitDay> = habits.flatMap { h ->
            (1..2).map { d -> HabitDay(id = "${h.id}:${dayAgo(d)}", habitId = h.id, day = dayAgo(d)) }
        }

        private fun timeEntries(projects: List<Project>): List<TimeEntry> = (0 until c.timeEntries).map { i ->
            TimeEntry(id = id("time", i), projectId = projects[i % projects.size].id, day = dayAgo(i % 30), minutes = 25,
                createdAt = ago(i % 30))
        }

        /** A filed note is IN its project; every source is looked in by a topic. */
        private fun links(notes: List<Note>, projects: List<Project>, topics: List<Topic>, sources: List<Source>): List<Link> {
            val filed = notes.indices.filter { it % 10 < 8 }.map { i ->
                Link(id = id("link-note", i), fromKind = Kind.NOTE, fromId = notes[i].id, toKind = Kind.PROJECT,
                    toId = projects[i % projects.size].id, role = LinkRole.IN, by = By.APP, createdAt = notes[i].createdAt)
            }
            val looks = sources.indices.map { i ->
                Link(id = id("link-source", i), fromKind = Kind.TOPIC, fromId = topics[i % topics.size].id, toKind = Kind.SOURCE,
                    toId = sources[i].id, role = LinkRole.LOOKS_IN, by = By.APP, createdAt = now)
            }
            return filed + looks
        }
    }

    private val PROJECT_TITLES = listOf("Photo book", "Balcony garden", "Book club notes", "Tax papers")
    private val SENTENCES = listOf(
        "Compared two printers, the cheaper one is fine.", "Matte paper looks best on the wall.", "Sort the photos by month first.",
        "Ask the shop about delivery to the house.", "The balcony gets sun until noon.", "Mint needs a clay pot, not plastic.",
        "Keep the receipts in the blue folder.", "Check the gold price before the meeting.", "The book club meets on the first Sunday.",
        "Write down what the printer charged.")
    private val HINDI = listOf("यह फ़ोटो बुक के लिए है।", "पौधों को शाम को पानी दें।")
    private val JAPANESE = listOf("写真は土曜日に並べ替える。")
    private val TASKS = listOf("Sort the photos", "Measure the ledge", "Ask about paper", "Water the herbs", "Read chapter two",
        "Compare printer prices", "Pay the tax form", "Choose the book list")
    private val TASK_STATES = listOf(TaskState.OPEN, TaskState.OPEN, TaskState.STARTED, TaskState.DONE)
    private val CHOICES = listOf("Print with Printly", "Water with GreenDrop", "Keep the old printer")
    private val GOALS = listOf("Print the photo book", "Grow the herbs", "Read ten books")
    private val HABITS = listOf("Water the herbs", "Walk", "Read")
    private val OPP_KINDS = listOf(OppKind.WORK, OppKind.FUNDING, OppKind.GAP, OppKind.EVENT)
}
