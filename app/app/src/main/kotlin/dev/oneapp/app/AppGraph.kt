package dev.oneapp.app

import android.app.Notification
import dev.oneapp.core.today
import dev.oneapp.core.money.allows
import dev.oneapp.core.money.Doing
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import dev.oneapp.app.phone.BackupFolder
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.work.BackupStep
import androidx.room.Room
import dev.oneapp.app.notify.Notifier
import dev.oneapp.app.notify.RunningNotes
import dev.oneapp.app.phone.DayWidgetFollow
import dev.oneapp.app.phone.KeyVault
import dev.oneapp.app.phone.PhotoFiles
import dev.oneapp.app.phone.PhotoWords
import dev.oneapp.app.work.AlarmCalls
import dev.oneapp.app.work.AlarmPlanner
import dev.oneapp.app.work.BigNewsStep
import dev.oneapp.app.work.DueWork
import dev.oneapp.app.work.Imports
import dev.oneapp.app.work.Jobs
import dev.oneapp.app.work.NightStarter
import dev.oneapp.app.work.RingService
import dev.oneapp.app.work.SmallJobs
import dev.oneapp.app.work.Starter
import java.io.File
import dev.oneapp.core.AppClock
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.SystemClock
import dev.oneapp.core.model.By
import dev.oneapp.core.model.DigestPart
import dev.oneapp.core.feeds.SourceFinder
import dev.oneapp.core.mail.ImapBox
import dev.oneapp.core.mail.MailBox
import dev.oneapp.core.money.Rates
import dev.oneapp.data.query.MoneyPage
import dev.oneapp.data.KeyTest
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.search.BRAVE
import dev.oneapp.data.AiDesk
import dev.oneapp.data.Answers
import dev.oneapp.data.Assistant
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.DigestBook
import dev.oneapp.data.FACTS_FROM_ZERO
import dev.oneapp.data.DigestOpens
import dev.oneapp.data.LongReader
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.RunBook
import dev.oneapp.data.SearchMemoryStore
import dev.oneapp.data.SearchMeterStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.*
import dev.oneapp.data.query.SearchBook
import dev.oneapp.data.query.Sensitivity
import dev.oneapp.data.work.AfterLook
import dev.oneapp.data.work.BackupJob
import dev.oneapp.data.work.CardStep
import dev.oneapp.data.work.Dig
import dev.oneapp.data.work.DigestStep
import dev.oneapp.data.action.ManySources
import kotlinx.coroutines.CancellationException
import dev.oneapp.data.work.FeedStep
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.data.work.DeskInbox
import dev.oneapp.data.work.DesktopSync
import dev.oneapp.data.work.Feeds
import dev.oneapp.data.work.FeedsStep
import dev.oneapp.data.work.FileJob
import dev.oneapp.data.work.Folder
import dev.oneapp.data.work.JudgeStep
import dev.oneapp.data.work.LikesStep
import dev.oneapp.data.work.LookStep
import dev.oneapp.data.work.MailStep
import dev.oneapp.data.work.MoneyBackStep
import dev.oneapp.data.work.Night
import dev.oneapp.data.work.NightStep
import dev.oneapp.data.work.OppChecks
import dev.oneapp.data.work.PostGuard
import dev.oneapp.data.work.PostMaker
import dev.oneapp.data.work.PostsStep
import dev.oneapp.data.work.ideasSection
import dev.oneapp.data.work.OppHunt
import dev.oneapp.data.work.PageJob
import dev.oneapp.data.work.Places
import dev.oneapp.data.work.ReadStep
import dev.oneapp.data.work.RepoStep
import dev.oneapp.data.work.Restore
import dev.oneapp.data.work.SourcesStep
import dev.oneapp.data.work.StepContext
import dev.oneapp.data.work.StudyStep
import dev.oneapp.data.work.TidyStep
import dev.oneapp.data.work.TopicCare
import dev.oneapp.data.work.BackSummary
import dev.oneapp.data.work.LinkStep
import dev.oneapp.data.work.OutsideRun
import dev.oneapp.data.work.ProjectsStep
import dev.oneapp.data.work.ReposStep
import dev.oneapp.data.work.WaitingStep
import dev.oneapp.data.work.lookedAt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient

/**
 * Every shared object, made once and by hand. Tests make their own: testGraph() has a TestClock, a database in memory and a FakeNet.
 * Each area has a section. Put your lines into your own section and touch nothing else, so packages built side by side don't collide.
 * Everything is lazy, so the order doesn't matter and nothing is made before it is needed.
 * Anything a test has to pretend (keys, the mailbox, the ringing) is `open val`, so a test can say `object : AppGraph(…) { override val keys = … }`.
 */
open class AppGraph(val context: Context, val clock: AppClock = SystemClock, val db: AppDatabase = open(context), val net: OkHttpClient = OkHttpClient()) {
    val store = Store(db, clock)
    val settings = SettingsBook(store)
    val status = StatusBook(db, clock)
    val runs = RunBook(db, clock, status)
    val runner by lazy { ActionRunner(store, listOf(CommonActions(), noteActions, backupActions, desktopActions, projectActions, taskActions, researchActions, topicActions, sourceActions, opportunityActions, postActions, findingActions, growthActions, studyWork, appActions)) }
    val nightSteps by lazy { noteNight + desktopNight + projectNight + taskNight + researchNight + topicNight + channelNight + opportunityNight + postNight + digestNight + growthNight + assistantNight + moneyNight + appNight }
    val feedsSteps by lazy { desktopFeeds + researchFeeds + channelFeeds + taskFeeds + projectFeeds }

    // ---- notes
    val noteActions by lazy { NoteActions() }
    val backupActions by lazy { BackupActions { backupJob } }
    /** The folder I picked for backups; null until there is one. */
    open val backupFolder: suspend () -> Folder? = {
        settings.get(Settings.backupFolder).takeIf { it.isNotBlank() }?.let { BackupFolder(context, Uri.parse(it)) }
    }
    val backupJob by lazy {
        BackupJob(db, store, backupFolder, { name -> File(context.filesDir, "photos/$name").takeIf { it.isFile }?.inputStream() },
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(), File(context.filesDir, "backup-index.json"))
    }
    val restore by lazy {
        Restore(db, store, context.filesDir, context.cacheDir, backupFolder, context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty())
    }
    val photoFiles by lazy { PhotoFiles(File(context.filesDir, "photos")) }
    val photoWords by lazy { PhotoWords(store, File(context.filesDir, "photos")) }
    val noteNight: List<NightStep> by lazy { listOf(NightStep("backup") { BackupStep(settings, runner).run() }) }
    val taskFromNote by lazy { TaskFromNote(runner, store, settings) }
    val updateEffects by lazy { UpdateEffects(store, runner, clock) }
    val places by lazy { Places(store, sensitivity) }
    val fileJob by lazy { FileJob(store, runner, aiDesk, places, sensitivity, taskFromNote, updateEffects, settings) }
    val pageJob by lazy { PageJob(store, http, { fileJob.pageArrived(it) }, connected) }
    val smallJobs by lazy { SmallJobs(context) }
    val imports by lazy { Imports(this) }
    val jobs = Jobs()


    // ---- desktop
    val desktopActions by lazy { DesktopActions { desktopSync } }
    open val onWifi: () -> Boolean = {
        val net = context.getSystemService(ConnectivityManager::class.java)
        net.getNetworkCapabilities(net.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }
    val desktopSync: DesktopSync by lazy {
        val inbox = DeskInbox(runner) { input -> photoFiles.keep(input).let { "${it.sha}.${it.ext}" } }
        DesktopSync(db, store, settings, keys, { repo, token -> GitHubBox(http, repo, token, clock = clock) }, clock, context.filesDir, inbox, onWifi)
    }
    val desktopNight: List<NightStep> by lazy { listOf(NightStep("desktop") { desktopSync.run() }) }
    val desktopFeeds: List<FeedsStep> by lazy { listOf(FeedsStep("desktop") { desktopSync.run() }) }


    // ---- projects
    val projectActions by lazy { ProjectActions() }
    val projectNight: List<NightStep> by lazy {
        listOf(NightStep("projects") { ProjectsStep(store, settings).run() }, NightStep("links") { LinkStep(store, places, runner).run() },
            NightStep("outside") { outsideRun.run(it) })
    }
    val backSummary by lazy { BackSummary(store, aiDesk, status, sensitivity) }
    val outsideRun by lazy { OutsideRun(store, searchDesk, judgeStep, settings, status, sensitivity, connected) }      // the project's page calls opened
    val projectFeeds by lazy { listOf(FeedsStep("repos") { ReposStep(store, status, http, keys, sensitivity).run(it) }) }


    // ---- tasks
    val taskActions by lazy { TaskActions() }
    val taskNight: List<NightStep> by lazy { listOf(NightStep("alarm") { alarmPlanner.plan() }, NightStep("notify") { dueWork.digestReady() }) }
    val notifier by lazy { Notifier(context, settings, status, clock) }
    val alarmPlanner by lazy { AlarmPlanner(context, store, settings) }
    val alarmCalls = AlarmCalls()       // research registers the night's run under Moment.NIGHT
    val dueWork by lazy { DueWork(this) }
    val runningNotes by lazy { RunningNotes(context, store, settings, sensitivity, notifier, clock) }
    open val ring: (timerId: String, note: Notification) -> Unit = { id, note -> RingService.start(context, id, note) }
    val dayWidget by lazy { DayWidgetFollow(this) }
    val taskFeeds by lazy { listOf(FeedsStep("bignews") { BigNewsStep(store, status, settings, sensitivity, notifier, clock).run() }) }


    // ---- research
    /** What DigService is at. */
    val digging = MutableStateFlow(emptySet<String>())
    open val researchStarter: ResearchStarter by lazy { Starter(this) }
    val researchActions by lazy { ResearchActions(researchStarter) }
    val researchNight: List<NightStep> by lazy {
        listOf(NightStep("feeds") { feedStep.run(it) }, NightStep("looks") { lookStep.run(it, clock.now() + 12 * HOUR_MS) },
            NightStep("judge") { judgeStep.run(it) }, NightStep("read") { readStep.run(it) }, NightStep("cards") { cardStep.run(it) },
            NightStep("sources") { sourcesStep.run(it) }, NightStep("dig") { dig.byItself(it) })
    }
    val dig by lazy { Dig(store, searchDesk, runs, settings, judgeStep, http, aiDesk, { allows(moneyBook.now().level, Doing.AUTO_DIG) }) }
    val researchFeeds: List<FeedsStep> by lazy {
        listOf(FeedsStep("picked") {
            feedStep.run(it)
            cardNewItems(it)
        }, FeedsStep("due") {
            val since = clock.now()
            lookStep.run(it, since)
            cardNewItems(it)
            for (topicId in lookedAt(db, since, clock)) if (!it.over()) afterLook.run(topicId)
        })
    }
    private suspend fun cardNewItems(context: StepContext) {
        judgeStep.run(context)
        readStep.run(context)
        cardStep.run(context)
    }
    val judgeStep by lazy { JudgeStep(store) }
    val longReader by lazy { LongReader(store, http, aiDesk, moneyBook, RestStore(status)) }
    val readStep by lazy { ReadStep(store, http, longReader, keys) }
    val cardStep by lazy { CardStep(store, aiDesk, moneyBook) }
    val night by lazy { Night(store, runs, status, settings, clock, nightSteps) }
    val feeds by lazy { Feeds(runs, clock, night, feedsSteps) }
    val nightStarter by lazy { NightStarter(this) }
    val sourcesStep by lazy { SourcesStep(store, sourceFinder) }
    val feedStep by lazy { FeedStep(store, http, clock) }
    val lookStep by lazy { LookStep(store, status, runs, searchDesk, settings) }
    /** The waits between requests. A test's clock stands still, so there it waits for nothing. */
    open val pause: suspend (Long) -> Unit by lazy { { ms -> delay(ms) } }
    val pacer by lazy { Pacer(RestStore(status), clock, pause) }
    val http by lazy { Http(net, pacer) }
    val searchMeter by lazy { SearchMeterStore(store, settings, moneyBook, status, keys) }
    val searchMemory by lazy { SearchMemoryStore(status) }
    val searchDesk by lazy { SearchDesk(http, keys, searchMeter, searchMemory, clock) }


    // ---- topics
    val topicActions by lazy { TopicActions(aiDesk) }
    val afterLook by lazy { AfterLook(store, status, http, aiDesk) { action, by, why -> runner.run(action, by, why) } }      // research calls it once a look has its cards
    val topicNight: List<NightStep> by lazy {
        listOf(NightStep("watched") {
            for (topicId in lookedAt(db, clock.now() - 12 * 3_600_000L, clock)) if (!it.over()) afterLook.run(topicId)
            RepoStep(store, status, http, keys).run(it)
        }, NightStep("topics") { topicCare.run(it.day) })
    }
    val topicCare by lazy { TopicCare(store, settings, sensitivity) { action, by, why -> runner.run(action, by, why) } }      // projects call offerWatch


    // ---- channels
    val sourceFinder by lazy { SourceFinder(http, searchDesk) }
    val sourceActions by lazy { SourceActions(sourceFinder) }
    open val mailBox: (address: String, password: String) -> MailBox = { address, password -> ImapBox(address, password) }
    val mailStep by lazy { MailStep(store, status, keys, aiDesk, { "${keys.changedAt(KeyName.MAIL_ADDRESS)}:${keys.changedAt(KeyName.MAIL_PASSWORD)}" }, mailBox) }
    val manySources by lazy { ManySources(store, sourceFinder) }
    /** What I have just followed is read right away. Offline, or with a run at work, the next run reads it. */
    suspend fun readNew() {
        if (!connected() || !night.lock.tryLock()) return
        try {
            val step = StepContext(clock.today().toString(), clock.now() + 8 * 60_000L, true, clock)
            if (feedStep.readNew(step) > 0) cardNewItems(step)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Nothing is lost: what wasn't read is still due.
        } finally {
            night.lock.unlock()
        }
    }
    val channelNight: List<NightStep> by lazy { listOf(NightStep("mail") { mailStep.run(it) }) }
    val channelFeeds: List<FeedsStep> by lazy { listOf(FeedsStep("mail") { mailStep.run(it) }) }


    // ---- opportunities
    val opportunityActions by lazy { OpportunityActions() }
    val oppHunt by lazy { OppHunt(store, http, searchDesk, status) }
    val oppChecks by lazy { OppChecks(store, http, aiDesk) }
    val opportunityNight: List<NightStep> by lazy {
        listOf(NightStep("opps") {
            if (it.online) oppHunt.look(over = it::over)
            oppChecks.run(it.online, it::over)
        })
    }
    val huntNow: suspend (topicId: String) -> Unit by lazy { { id -> oppHunt.look(id); oppChecks.run(online = true) } }   // "Look now" on a search for opportunities


    // ---- posts
    val postMaker by lazy { PostMaker(store, clock, aiDesk, moneyBook, settings) }
    val postActions by lazy { PostActions { about, by -> postMaker.make(about, by) } }
    val postGuard by lazy { PostGuard(store) }      // OneApp lets it follow what is saved
    val postNight: List<NightStep> by lazy { listOf(NightStep("posts") { PostsStep(store, settings, status, postGuard, postMaker).run(it) }) }
    val ideasPart: suspend (lastDigestAt: Long) -> DigestPart? by lazy { { since -> ideasSection(store, since) } }      // the digest's "Ideas for posts"


    // ---- digest
    val digestBook by lazy { DigestBook(store, ideasPart, aiDesk) }
    val findingActions by lazy { FindingActions(digestBook) }
    val digestOpens by lazy { DigestOpens(store) }
    val digestNight: List<NightStep> by lazy {
        val bootedAt = { clock.now() - android.os.SystemClock.elapsedRealtime() }
        listOf(NightStep("likes") { LikesStep(store, settings, status).run(it.day) },
            NightStep("digest") { DigestStep(store, settings, digestBook, bootedAt).run(it.day) })
    }


    // ---- growth
    val growthActions by lazy { GrowthActions() }
    val studyWork by lazy { StudyWork() }
    val studyStep by lazy { StudyStep(store, aiDesk, moneyBook, sensitivity) }
    val growthNight: List<NightStep> by lazy { listOf(NightStep("study") { studyStep.run(it) }) }


    // ---- assistant
    val appActions: AppActions by lazy { AppActions(run = { action, by, why -> runner.run(action, by, why) }) }
    val searchBook by lazy { SearchBook(db, clock) }
    val assistant by lazy { Assistant(store, settings, runner, aiDesk, searchBook, sensitivity) { settings.get(Settings.searchServices).sumOf { searchMeter.freeLeftToday(it) } } }
    val answers by lazy { Answers(store, searchBook, aiDesk, sensitivity) }
    val waitingStep by lazy { WaitingStep(store, settings, aiDesk) }
    val assistantNight: List<NightStep> by lazy { listOf(NightStep("waiting") { waitingStep.run(it.day) }) }


    // ---- money and privacy
    open val keys: KeyVault by lazy { KeyVault(File(context.noBackupFilesDir, "keys")) }   // PK-M2: one encrypted file per key
    val sensitivity by lazy { Sensitivity(db) }
    val moneyBook by lazy { MoneyBook(store, settings, Rates(http)) }
    val moneyPage by lazy { MoneyPage(db, clock) }
    val keyTest by lazy { KeyTest(http, keys, { searchMeter.used(BRAVE.name, BRAVE.usd) != null }) { searchMeter.freeUsedUp(it.name.lowercase()) } }
    open val connected: () -> Boolean = {
        val net = context.getSystemService(ConnectivityManager::class.java)
        net.getNetworkCapabilities(net.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
    val aiDesk by lazy { AiDesk(http, keys, moneyBook, settings, store, File(context.noBackupFilesDir, "ai"), connected) }
    val moneyBackStep by lazy { MoneyBackStep(store, settings, status, moneyBook) { ids -> cardStep.rewrite(ids) } }
    val moneyNight: List<NightStep> by lazy { listOf(NightStep("moneyback") { moneyBackStep.run(it.day) }) }


    // ---- app
    val appNight: List<NightStep> by lazy { listOf(NightStep("tidy") { TidyStep(store, settings, File(context.filesDir, "photos")).run(); fileJob.lookAgain() }) }


    companion object { fun open(context: Context): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "one.db").addCallback(FACTS_FROM_ZERO).build() }
}

val Context.graph: AppGraph get() = (applicationContext as OneApp).graph
