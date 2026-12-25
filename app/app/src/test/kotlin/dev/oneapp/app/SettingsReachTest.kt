package dev.oneapp.app

import dev.oneapp.app.ui.digest.DigestModel
import dev.oneapp.app.ui.finetuning.FineTuningModel
import dev.oneapp.app.ui.following.FollowingModel
import dev.oneapp.app.ui.growth.StudyModel
import dev.oneapp.app.ui.money.MoneyModel
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.posts.PostIdeasModel
import dev.oneapp.app.ui.projects.ProjectsModel
import dev.oneapp.app.ui.status.StatusModel
import dev.oneapp.app.ui.tasks.TasksModel
import dev.oneapp.app.ui.today.TodayModel
import dev.oneapp.core.model.Digest
import dev.oneapp.core.model.DigestKind
import dev.oneapp.core.model.StudySubject
import dev.oneapp.core.model.Tables
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** C1: every setting can be changed on a screen. It goes through all of them, so a new one without a control fails here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsReachTest {
    private lateinit var graph: dev.oneapp.app.AppGraph

    @Before fun open() {
        mainInPlace()
        graph = testGraph()
    }

    @After fun close() { endModels(); graph.db.close() }

    private fun <T> StateFlow<T>.await(test: (T) -> Boolean): T = runBlocking { withTimeout(30_000) { first(test) } }

    /** Controls that are not a setting row: "Change this digest", "Blocks on Today", the model list and the backup folder's button. */
    private val own = setOf(
        Settings.digestReadyAt, Settings.digestTop, Settings.sectionOrder, Settings.sectionsOpen, Settings.todayBlocks,
        Settings.aiModel, Settings.backupFolder,
    ).map { it.key }

    @Test fun everySettingHasAControl() {
        val day = graph.clock.today().toString()
        runBlocking {
            graph.db.daoOf(Tables.digest).add(Digest(id = day, kind = DigestKind.DAILY, day = day, builtAt = graph.clock.now(), standing = ""))
            graph.db.daoOf(Tables.studySubject).add(StudySubject(id = "s", title = "Glazes", createdAt = graph.clock.now()))
        }
        val items = mutableListOf<SettingItem>()
        items += TodayModel(graph).state.await { !it.loading }.settings
        items += TasksModel(graph).state.await { !it.loading }.settings
        items += DigestModel(graph, day).state.await { !it.loading }.change.settings
        // "AI and money" is drawn by the money page, not from the group's own list.
        items += StatusModel(graph).state.await { !it.loading }.groups.filter { it.name != "AI and money" }.flatMap { it.items }
        items += MoneyModel(graph).state.await { !it.loading }.settings
        items += FollowingModel(graph).state.await { !it.loading }.settings
        items += ProjectsModel(graph).state.await { !it.loading }.settings
        items += PostIdeasModel(graph).state.await { !it.loading }.settings
        items += StudyModel(graph, "s").state.await { !it.loading }.settings
        items += FineTuningModel(graph).state.await { !it.loading }.items
        // A list with nothing in it and nothing to tick is a label with no control.
        val usable = items.filter { val v = it.value; v !is List<*> || v.isNotEmpty() || it.options != null }.map { it.setting.key }
        assertEquals(emptyList(), Settings.all.map { it.key } - (usable + own).toSet())
    }
}
