package dev.oneapp.core.settings

import kotlinx.serialization.json.Json

/** Where a setting is changed. FINE = the folded "Fine tuning" list at the end of Log and status. All others sit on the thing they are about. */
enum class Where { TODAY, DIGEST, PROJECTS, TASKS, FOLLOWING, POSTS, STUDY, STATUS, FINE }

/** One setting. Stored as JSON text in the table "setting" under its key; a missing row means the default. */
class Setting<T> internal constructor(
    val key: String, val default: T, val label: String, val where: Where, val range: ClosedFloatingPointRange<Double>? = null,
    val read: (String) -> T, val write: (T) -> String,
) {
    /** Never throws: broken or out-of-range text gives the default. */
    fun parse(text: String?): T {
        val v = text?.let { runCatching { read(it) }.getOrNull() } ?: return default
        val n = (v as? Number)?.toDouble() ?: return v
        return if (range == null || n in range) v else default
    }
}

/** Every setting there is. Code never holds a number of its own that is listed here. */
object Settings {
    private val list = mutableListOf<Setting<*>>()
    val all: List<Setting<*>> get() = list

    private fun int(key: String, d: Int, r: IntRange, label: String, where: Where) =
        Setting(key, d, label, where, r.first.toDouble()..r.last.toDouble(), { it.toInt() }, { it.toString() }).also(list::add)
    private fun num(key: String, d: Double, r: ClosedFloatingPointRange<Double>, label: String, where: Where) =
        Setting(key, d, label, where, r, { it.toDouble() }, { it.toString() }).also(list::add)
    private fun flag(key: String, d: Boolean, label: String, where: Where) =
        Setting(key, d, label, where, null, { it.toBooleanStrict() }, { it.toString() }).also(list::add)
    private fun text(key: String, d: String, label: String, where: Where) =
        Setting(key, d, label, where, null, { Json.decodeFromString<String>(it) }, { Json.encodeToString(it) }).also(list::add)
    private fun words(key: String, d: List<String>, label: String, where: Where) =
        Setting(key, d, label, where, null, { Json.decodeFromString<List<String>>(it) }, { Json.encodeToString(it) }).also(list::add)

    /** Why a typed value can't be kept, or null when it can. [stored] is the value as [Setting.write] gives it. The row and the action both ask here. */
    fun refusal(setting: Setting<*>, stored: String): String? {
        val typed = runCatching { setting.read(stored) as? String }.getOrNull()
        return when (setting.key) {
            aiModel.key -> "A model's name has no spaces, and can't be empty.".takeIf { typed.isNullOrEmpty() || typed.any(Char::isWhitespace) }
            desktopRepo.key -> "Write it as owner/name, or leave it empty.".takeIf { typed == null || (typed.isNotEmpty() && !Regex("""[A-Za-z0-9-]+/[A-Za-z0-9._-]+""").matches(typed)) }
            else -> null
        }
    }

    // Digest and catch-up (D1 to D5, S1)
    val digestReadyAt = text("digest.readyAt", "08:00", "When the digest is ready", Where.DIGEST)
    val nightLeadMinutes = int("night.leadMinutes", 180, 30..480, "How long before that the night's work starts, in minutes", Where.FINE)
    val sectionOrder = words("digest.sectionOrder", emptyList(), "Order of sections (empty: the app decides)", Where.DIGEST)
    val sectionsOpen = words("digest.sectionsOpen", emptyList(), "Sections that start unfolded", Where.DIGEST)
    val digestTop = int("digest.top", 5, 1..10, "Most important items shown first in the digest", Where.DIGEST)
    val todayTop = int("today.top", 3, 1..5, "Digest items shown on Today", Where.TODAY)
    val skippedLookbackDays = int("digest.skippedLookbackDays", 30, 7..90, "How far back skipped items can return from, in days", Where.FINE)
    val deadlineSoonDays = int("digest.deadlineSoonDays", 7, 1..30, "A skipped item returns this many days before its deadline", Where.FINE)
    val returnsMax = int("digest.returnsMax", 2, 0..5, "How often one item may return", Where.FINE)
    val catchUpAfterDays = int("catchUp.afterDays", 3, 2..14, "Days without opening a digest before the catch-up takes over", Where.DIGEST)
    val catchUpItems = int("catchUp.items", 8, 3..15, "Items on the catch-up before the one-line-per-topic list", Where.FINE)
    val outsideShare = num("digest.outsideShare", 0.1, 0.0..0.3, "Share of the digest kept for things outside my usual reading", Where.DIGEST)
    val topicShareMax = num("digest.topicShareMax", 0.4, 0.2..1.0, "Most of the top items one area may take", Where.FINE)

    // Today, asking, notifications (S1, S4, T3)
    val todayBlocks = words("today.blocks", listOf("next", "digest", "resume"), "Blocks on Today, in order", Where.TODAY)
    val asksShown = int("ask.shown", 5, 1..10, "Things waiting for a yes shown at once", Where.FINE)
    val askFadeDays = int("ask.fadeDays", 14, 3..60, "Days until an unanswered question fades", Where.FINE)
    val quietFrom = text("quiet.from", "22:00", "Quiet from", Where.STATUS)
    val quietUntil = text("quiet.until", "08:00", "Quiet until", Where.STATUS)
    val notifyDeadlines = flag("notify.deadlines", true, "Tell me about deadlines coming up", Where.STATUS)
    val notifyDigest = flag("notify.digest", true, "Tell me when the digest is ready", Where.STATUS)
    val notifyBigNews = flag("notify.bigNews", true, "Tell me about big news", Where.STATUS)
    val notifyTimers = flag("notify.timers", true, "Ring timers and reminders", Where.STATUS)
    val bigNewsPerDay = int("notify.bigNewsPerDay", 2, 0..5, "Most big-news notifications in a day", Where.FINE)

    // Projects and tasks (P1, P2, T1, T2)
    val projectSleepDays = int("project.sleepDays", 30, 7..180, "Quiet days before a project falls asleep", Where.PROJECTS)
    val outsideCheckDays = int("project.outsideCheckDays", 30, 7..90, "Days between checks on what a sleeping project relies on", Where.FINE)
    val splitNotes = int("project.splitNotes", 20, 8..100, "Notes on one side branch before the app offers to split it off", Where.FINE)
    val taskListShort = int("task.shortList", 7, 3..15, "Tasks shown before the rest is folded", Where.TASKS)
    val taskSlipTimes = int("task.slipTimes", 3, 2..10, "Times a task is put off before the app offers help", Where.FINE)
    val countdownMinutes = int("timer.countdownMinutes", 25, 5..180, "Usual length of a countdown", Where.TASKS)

    // Searching and following (R1, R2, I6, I7)
    val quickQueries = int("search.quickQueries", 2, 1..4, "Searches in a quick look", Where.FINE)
    val digRounds = int("search.digRounds", 5, 2..10, "Most rounds in a proper dig", Where.FINE)
    val digsPerDay = int("search.digsPerDay", 1, 0..3, "Proper digs the app may start by itself in a day", Where.FOLLOWING)
    val topicDaysMin = num("search.topicDaysMin", 1.0, 0.5..7.0, "Shortest gap between looks at a topic, in days", Where.FINE)
    val topicDaysMax = num("search.topicDaysMax", 30.0, 7.0..60.0, "Longest gap between looks at a topic, in days", Where.FINE)
    val feedMinutesPicked = int("feed.minutesPicked", 360, 60..1440, "Minutes between checks of sources I picked", Where.FINE)
    val feedMinutesMax = int("feed.minutesMax", 4320, 360..10080, "Longest gap between checks of a quiet feed, in minutes", Where.FINE)
    val trustHighlight = flag("trust.highlight", true, "Highlight less trusted sources", Where.FOLLOWING)
    val searchServices = words("search.services", listOf("exa", "tavily", "deepseek", "brave"), "Paid search services, first one first", Where.STATUS)

    // Money (C1, C2)
    val monthLimitInr = int("money.monthLimitInr", 2000, 0..2000, "Most the app may cost in a month, in rupees", Where.STATUS)
    val askAboveInr = int("money.askAboveInr", 20, 0..500, "Ask before one thing costs more than this, in rupees", Where.STATUS)
    val digestReserve = num("money.digestReserve", 0.4, 0.1..0.9, "Share of each day's money kept for the digest", Where.FINE)
    val feePercent = num("money.feePercent", 5.5, 0.0..20.0, "Fee added when credit is bought, in percent", Where.FINE)
    val taxPercent = num("money.taxPercent", 18.0, 0.0..40.0, "Tax added to what is bought, in percent", Where.FINE)
    val inrPerUsd = num("money.inrPerUsd", 95.0, 50.0..200.0, "Rupees to the dollar when no fresh rate is known", Where.FINE)

    // AI and privacy (C3, S3)
    val aiOn = flag("ai.on", true, "Use AI", Where.STATUS)
    val aiModel = text("ai.model", "deepseek/deepseek-v4.1-flash-1214", "Model", Where.STATUS)
    val aiSpareModels = words("ai.spareModels", listOf("z-ai/glm-5.3-flash", "qwen/qwen4-35b-a3b", "deepseek/deepseek-v4.1-flash-1017"), "Models to try when that one fails", Where.STATUS)
    val aiProvidersOff = words("ai.providersOff", emptyList(), "Providers never to use", Where.STATUS)
    val aiMaxInUsd = num("ai.maxInUsd", 0.15, 0.01..5.0, "Most to pay per million word-pieces read, in dollars", Where.FINE)
    val aiMaxOutUsd = num("ai.maxOutUsd", 0.6, 0.05..20.0, "Most to pay per million word-pieces written, in dollars", Where.FINE)
    val aiCheckAbove = int("ai.checkAbove", 5, 1..50, "Ask before the in-app AI changes more things than this at once", Where.FINE)

    // What the app may do alone (U1). "alone", "ask" or "off"; alone.rhythm and alone.fileNotes are only "alone" or "off", since there is nothing to ask each time
    val aloneFile = text("alone.fileNotes", "alone", "File notes", Where.STATUS)
    val aloneRhythm = text("alone.rhythm", "alone", "Set how often and how deep to search", Where.STATUS)
    val aloneLearn = text("alone.learn", "alone", "Show more or less of a topic", Where.STATUS)
    val aloneSleep = text("alone.sleepProjects", "alone", "Let quiet projects fall asleep", Where.STATUS)
    val alonePause = text("alone.pauseTopics", "alone", "Pause topics with no news or no interest", Where.STATUS)
    val aloneTasks = text("alone.addTasks", "alone", "Add a task when a deadline or an opportunity calls for one", Where.STATUS)
    val aloneFromNotes = text("alone.fromNotes", "alone", "Write decisions and next steps from my notes", Where.STATUS)
    val binDays = int("bin.days", 30, 7..90, "Days a deleted thing can be brought back", Where.FINE)

    // Ideas for posts, study (A1, H3)
    val postsOpen = int("posts.open", 3, 1..10, "Ideas for posts shown unfolded", Where.POSTS)
    val postFadeDays = int("posts.fadeDays", 7, 2..30, "Days until an unanswered idea fades", Where.FINE)
    val postSubjectDays = int("posts.subjectDays", 90, 14..365, "Days before a used subject may come back", Where.POSTS)
    val studyRetention = num("study.retention", 0.9, 0.7..0.97, "How well study questions should stick", Where.STUDY)

    // Backup and desktop (N2, N3, B3)
    val backupFolder = text("backup.folder", "", "Backup folder", Where.STATUS)
    val backupKeepDays = int("backup.keepDays", 7, 2..30, "Daily backups to keep", Where.FINE)
    val backupKeepWeeks = int("backup.keepWeeks", 4, 0..26, "Weekly backups to keep", Where.FINE)
    val desktopOn = flag("desktop.on", false, "Keep a copy on my desktop", Where.STATUS)
    val desktopRepo = text("desktop.repo", "", "Repository the copy passes through (owner/name)", Where.STATUS)
    val desktopLateDays = int("desktop.lateDays", 3, 1..30, "Days without a desktop copy before Today says so", Where.FINE)
    val desktopClearDays = int("desktop.clearDays", 30, 7..60, "Days after which waiting copies are cleared from GitHub", Where.FINE)
    val wifiOnly = flag("sync.wifiOnly", true, "Send photos and copies only over Wi-Fi", Where.STATUS)
}
