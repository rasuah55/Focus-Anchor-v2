package dev.oneapp.app.work

import android.content.Context
import android.util.Log
import androidx.room.RoomRawQuery
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.oneapp.app.AppGraph
import dev.oneapp.app.OneApp
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.research.LookWords
import dev.oneapp.core.today
import dev.oneapp.data.work.Redo
import dev.oneapp.data.work.StepContext
import dev.oneapp.data.work.lookedAt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock

/** A look, a one-off question, a rewrite or a dig that waited for a connection. */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as OneApp
        if (app.updateFailed) return Result.success()
        val graph = app.graph
        val id = inputData.getString(ID)
        val last = runAttemptCount >= RETRIES
        return try {
            val done = graph.jobs.job {
                when (Work.valueOf(inputData.getString(WORK)!!)) {
                    Work.CHECK -> true.also { checkNow(graph, id) }
                    Work.ONCE -> lookOnce(graph, id!!, last)
                    Work.REDO -> true.also { Redo(graph.store, graph.aiDesk, graph.http).redo(id!!) }
                    Work.DIG -> true.also { digNow(graph, Kind.valueOf(inputData.getString(KIND)!!), id!!) }
                }
            }
            // null = a restore stopped it: what it was for has been replaced.
            if (done != false) Result.success() else Result.retry()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Research", "failed: ${e.javaClass.simpleName}")
            if (last) Result.success() else Result.retry()
        }
    }

    companion object {
        const val WORK = "work"
        const val ID = "id"
        const val KIND = "kind"
        private const val RETRIES = 2
    }
}

/** Looks and cards together stay under the 10 minutes a worker has. */
private const val LOOK_MS = 6 * 60_000L
private const val CARDS_MS = 9 * 60_000L

/** A dig I asked for. A one-off question is done with once its dig ran through, also when nothing new came. */
suspend fun digNow(graph: AppGraph, kind: Kind, id: String) = graph.night.lock.withLock {
    graph.dig.run(kind, id, mine = true)
    if (kind == Kind.TOPIC && graph.status.get("dug:$id") != null) graph.dig.answer(id)
}

/** "Look now" (R1.3): one topic, or all I follow. Ends with a digest when there is none yet, also when the look failed. */
suspend fun checkNow(graph: AppGraph, topicId: String?) {
    graph.status.ok(LookWords.ID, LookWords.row(topicId, LookWords.RUNNING))
    val start = graph.clock.now()
    var answered = false
    graph.night.lock.withLock {
        try {
            answered = look(graph, topicId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Research", "look failed: ${e.javaClass.simpleName}")
        }
    }
    graph.status.ok(LookWords.ID, LookWords.row(topicId, said(graph, topicId, start, answered)))
    val digests = graph.db.daoOf(Tables.digest).many(RoomRawQuery("SELECT * FROM digest WHERE deletedAt IS NULL LIMIT 1"))
    if (digests.isEmpty()) graph.runner.run(Action.BuildDigest(graph.clock.today().toString()), By.APP)
}

/** What the look found, in the words the screens show. */
private suspend fun said(graph: AppGraph, topicId: String?, start: Long, answered: Boolean): String {
    val topics = graph.db.daoOf(Tables.topic).many(RoomRawQuery("SELECT * FROM topic WHERE deletedAt IS NULL"))
    val asked = topics.filter { topicId == null || it.id == topicId || it.parentId == topicId }.map { it.id }.toSet()
    val found = graph.db.daoOf(Tables.finding).many(RoomRawQuery(
        "SELECT * FROM finding WHERE deletedAt IS NULL AND kind NOT IN ('ACCOUNT', 'SHIFT') AND foundAt >= $start",
    )).count { topicId == null || it.topicId in asked }
    val topic = topics.firstOrNull { it.id == topicId }
    return LookWords.after(found, topic?.let { it.plan.must.firstOrNull() ?: it.title }, answered)
}

/** False when nothing could be asked: the searches of the topic, or of every topic, failed. */
private suspend fun look(graph: AppGraph, topicId: String?): Boolean {
    var answered = true
    val start = graph.clock.now()
    val c = context(graph, start + LOOK_MS)
    val opportunities = graph.db.daoOf(Tables.topic)
        .many(RoomRawQuery("SELECT * FROM topic WHERE deletedAt IS NULL AND kind = 'OPPORTUNITY'"))
        .filter { if (topicId == null) it.state == TopicState.ACTIVE else it.id == topicId }
    if (topicId == null) {
        graph.feedStep.run(c)
        graph.lookStep.run(c, Long.MAX_VALUE)
        val searched = graph.db.daoOf(Tables.topic).many(RoomRawQuery(
            "SELECT * FROM topic WHERE deletedAt IS NULL AND state = 'ACTIVE' AND kind = 'INTEREST'",
        )).filter { it.plan.queries.isNotEmpty() }
        answered = searched.isEmpty() || searched.any { (it.lastCheckedAt ?: 0) >= start }
    } else {
        answered = graph.lookStep.now(topicId, c)
    }
    for (topic in opportunities) if (!c.over()) graph.huntNow(topic.id)
    card(graph, context(graph, start + CARDS_MS))
    for (id in lookedAt(graph.db, start, graph.clock)) graph.afterLook.run(id)
    return answered
}

/** A one-off question's quick look and its answer. False: no search answered, try again later; [last] answers with what there is. */
suspend fun lookOnce(graph: AppGraph, topicId: String, last: Boolean): Boolean = graph.night.lock.withLock {
    val start = graph.clock.now()
    val answered = graph.lookStep.now(topicId, context(graph, start + LOOK_MS))
    if (answered || last) {
        card(graph, context(graph, start + CARDS_MS))
        graph.dig.answer(topicId)
    }
    answered || last
}

private fun context(graph: AppGraph, endsAt: Long) = StepContext(graph.clock.today().toString(), endsAt, online = true, clock = graph.clock)

private suspend fun card(graph: AppGraph, c: StepContext) {
    graph.judgeStep.run(c)
    graph.readStep.run(c)
    graph.cardStep.run(c)
}
