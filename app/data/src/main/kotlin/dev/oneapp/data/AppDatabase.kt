package dev.oneapp.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.RoomDatabase
import androidx.room.RoomRawQuery
import androidx.room.TypeConverters
import androidx.room.Transaction
import androidx.room.Update
import dev.oneapp.core.model.*
import dev.oneapp.data.query.*

/**
 * The same few calls for every table. What screens and steps ask for goes into the interfaces in query/, one per area.
 * There is no upsert on purpose: when another row already holds a unique value, Room's upsert drops the new row without a word.
 * Kept tables are only written through Store. The local ones (item, run, status, counter) may be written directly.
 */
interface RowDao<T : Any> {
    @Insert suspend fun add(row: T)
    @Update suspend fun change(row: T)
    @Delete suspend fun erase(row: T)
    @RawQuery suspend fun one(query: RoomRawQuery): T?
    @RawQuery suspend fun many(query: RoomRawQuery): List<T>
}

@Fts4(contentEntity = SearchEntry::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = ["remove_diacritics=1"])
@Entity(tableName = "search_fts")
data class SearchFts(val title: String, val body: String)

@Dao interface SearchDao {
    @Insert suspend fun add(entry: SearchEntry)
    @Query("DELETE FROM search_entry WHERE kind = :kind AND refId = :refId") suspend fun remove(kind: Kind, refId: String)
    @Transaction suspend fun put(entry: SearchEntry) { remove(entry.kind, entry.refId); add(entry) }
    @Query("SELECT e.* FROM search_entry e JOIN search_fts f ON e.rowid = f.rowid WHERE search_fts MATCH :match ORDER BY e.at DESC LIMIT :limit")
    suspend fun find(match: String, limit: Int): List<SearchEntry>
}

@Dao interface NoteDao : RowDao<Note>
@Dao interface PhotoDao : RowDao<Photo>
@Dao interface PageDao : RowDao<Page>
@Dao interface LinkDao : RowDao<Link>
@Dao interface ProjectDao : RowDao<Project>
@Dao interface ProjectChangeDao : RowDao<ProjectChange>
@Dao interface DecisionDao : RowDao<Decision>
@Dao interface TaskDao : RowDao<Task>
@Dao interface TimerDao : RowDao<Timer>
@Dao interface TimeEntryDao : RowDao<TimeEntry>
@Dao interface GoalDao : RowDao<Goal>
@Dao interface MilestoneDao : RowDao<Milestone>
@Dao interface HabitDao : RowDao<Habit>
@Dao interface HabitDayDao : RowDao<HabitDay>
@Dao interface HabitBreakDao : RowDao<HabitBreak>
@Dao interface StudySubjectDao : RowDao<StudySubject>
@Dao interface StudyCardDao : RowDao<StudyCard>
@Dao interface StudyReviewDao : RowDao<StudyReview>
@Dao interface TopicDao : RowDao<Topic>
@Dao interface SourceDao : RowDao<Source>
@Dao interface ItemDao : RowDao<Item>
@Dao interface FindingDao : RowDao<Finding>
@Dao interface FindingSourceDao : RowDao<FindingSource>
@Dao interface OpportunityDao : RowDao<Opportunity>
@Dao interface ProfileFactDao : RowDao<ProfileFact>
@Dao interface DigestDao : RowDao<Digest>
@Dao interface PostIdeaDao : RowDao<PostIdea>
@Dao interface PostPlaceDao : RowDao<PostPlace>
@Dao interface SignalDao : RowDao<Signal>
@Dao interface TasteDao : RowDao<Taste>
@Dao interface AskDao : RowDao<Ask>
@Dao interface LogEntryDao : RowDao<LogEntry>
@Dao interface LogChangeDao : RowDao<LogChange>
@Dao interface ChatTurnDao : RowDao<ChatTurn>
@Dao interface SpendDao : RowDao<Spend>
@Dao interface SettingRowDao : RowDao<SettingRow>
@Dao interface RunDao : RowDao<Run>
@Dao interface StatusDao : RowDao<Status>
@Dao interface CounterDao : RowDao<Counter> {
    @Query("SELECT value FROM counter WHERE id = :id") suspend fun value(id: String): Long?
    @Query("INSERT OR REPLACE INTO counter (id, value) VALUES (:id, :value)") suspend fun set(id: String, value: Long)
}

@Database(
    version = 1,
    entities = [
        Note::class,
        Photo::class,
        Page::class,
        Link::class,
        Project::class,
        ProjectChange::class,
        Decision::class,
        Task::class,
        Timer::class,
        TimeEntry::class,
        Goal::class,
        Milestone::class,
        Habit::class,
        HabitDay::class,
        HabitBreak::class,
        StudySubject::class,
        StudyCard::class,
        StudyReview::class,
        Topic::class,
        Source::class,
        Item::class,
        Finding::class,
        FindingSource::class,
        Opportunity::class,
        ProfileFact::class,
        Digest::class,
        PostIdea::class,
        PostPlace::class,
        Signal::class,
        Taste::class,
        Ask::class,
        LogEntry::class,
        LogChange::class,
        ChatTurn::class,
        Spend::class,
        SettingRow::class,
        Run::class,
        Status::class,
        Counter::class,
        SearchEntry::class,
        SearchFts::class,
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteQueries(): NoteQueries
    abstract fun projectQueries(): ProjectQueries
    abstract fun taskQueries(): TaskQueries
    abstract fun topicQueries(): TopicQueries
    abstract fun channelQueries(): ChannelQueries
    abstract fun findingQueries(): FindingQueries
    abstract fun opportunityQueries(): OpportunityQueries
    abstract fun postQueries(): PostQueries
    abstract fun growthQueries(): GrowthQueries
    abstract fun appQueries(): AppQueries
    abstract fun tidyQueries(): TidyQueries
    abstract fun waitingQueries(): WaitingQueries
    abstract fun logQueries(): LogQueries
    abstract fun moneyPageQueries(): MoneyPageQueries

    abstract fun search(): SearchDao
    abstract fun note(): NoteDao
    abstract fun photo(): PhotoDao
    abstract fun page(): PageDao
    abstract fun link(): LinkDao
    abstract fun project(): ProjectDao
    abstract fun projectChange(): ProjectChangeDao
    abstract fun decision(): DecisionDao
    abstract fun task(): TaskDao
    abstract fun timer(): TimerDao
    abstract fun timeEntry(): TimeEntryDao
    abstract fun goal(): GoalDao
    abstract fun milestone(): MilestoneDao
    abstract fun habit(): HabitDao
    abstract fun habitDay(): HabitDayDao
    abstract fun habitBreak(): HabitBreakDao
    abstract fun studySubject(): StudySubjectDao
    abstract fun studyCard(): StudyCardDao
    abstract fun studyReview(): StudyReviewDao
    abstract fun topic(): TopicDao
    abstract fun source(): SourceDao
    abstract fun item(): ItemDao
    abstract fun finding(): FindingDao
    abstract fun findingSource(): FindingSourceDao
    abstract fun opportunity(): OpportunityDao
    abstract fun profileFact(): ProfileFactDao
    abstract fun digest(): DigestDao
    abstract fun postIdea(): PostIdeaDao
    abstract fun postPlace(): PostPlaceDao
    abstract fun signal(): SignalDao
    abstract fun taste(): TasteDao
    abstract fun ask(): AskDao
    abstract fun logEntry(): LogEntryDao
    abstract fun logChange(): LogChangeDao
    abstract fun chatTurn(): ChatTurnDao
    abstract fun spend(): SpendDao
    abstract fun settingRow(): SettingRowDao
    abstract fun run(): RunDao
    abstract fun status(): StatusDao
    abstract fun counter(): CounterDao

    /** The DAO of a kept table. */
    @Suppress("UNCHECKED_CAST")
    fun <T : KeptRow> daoOf(table: Table<T>): RowDao<T> = when (table.name) {
        "note" -> note()
        "photo" -> photo()
        "page" -> page()
        "link" -> link()
        "project" -> project()
        "project_change" -> projectChange()
        "decision" -> decision()
        "task" -> task()
        "timer" -> timer()
        "time_entry" -> timeEntry()
        "goal" -> goal()
        "milestone" -> milestone()
        "habit" -> habit()
        "habit_day" -> habitDay()
        "habit_break" -> habitBreak()
        "study_subject" -> studySubject()
        "study_card" -> studyCard()
        "study_review" -> studyReview()
        "topic" -> topic()
        "source" -> source()
        "finding" -> finding()
        "finding_source" -> findingSource()
        "opportunity" -> opportunity()
        "profile_fact" -> profileFact()
        "digest" -> digest()
        "post_idea" -> postIdea()
        "post_place" -> postPlace()
        "signal" -> signal()
        "taste" -> taste()
        "ask" -> ask()
        "log" -> logEntry()
        "log_change" -> logChange()
        "chat_turn" -> chatTurn()
        "spend" -> spend()
        "setting" -> settingRow()
        else -> error("No table ${table.name}")
    } as RowDao<T>
}
