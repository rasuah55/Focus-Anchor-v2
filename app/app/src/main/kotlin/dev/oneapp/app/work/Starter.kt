package dev.oneapp.app.work

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.workDataOf
import dev.oneapp.app.AppGraph
import dev.oneapp.core.model.Kind
import dev.oneapp.data.action.ResearchStarter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import java.util.concurrent.TimeUnit

/** What [CheckWorker] can be asked to do. */
enum class Work { CHECK, ONCE, REDO, DIG }

/**
 * Starts what the research actions ask for (R1.2, R1.3, R3.2): a dig in [DigService]; looks, rewrites and digs asked for without a
 * connection as work that waits for one. One of each thing at a time.
 */
class Starter(private val graph: AppGraph) : ResearchStarter {
    override fun dig(kind: Kind, id: String) {
        if (graph.connected()) {
            try {
                graph.context.startForegroundService(DigService.intent(graph.context, kind, id))
                graph.digging.update { it + id }
                return
            } catch (e: IllegalStateException) {
                // Android doesn't start it from the background: the queue below does the dig instead.
            } catch (e: SecurityException) {
            }
        }
        queue(Work.DIG, id, kind)
    }

    override fun check(topicId: String?) = queue(Work.CHECK, topicId)

    override fun once(topicId: String, dig: Boolean) = if (dig) dig(Kind.TOPIC, topicId) else queue(Work.ONCE, topicId)

    override fun redo(findingId: String) = queue(Work.REDO, findingId)

    override fun running(): Flow<Set<String>> {
        if (!WorkManager.isInitialized()) return graph.digging
        return combine(graph.digging, WorkManager.getInstance(graph.context).getWorkInfosByTagFlow(TAG)) { digging, queued ->
            digging + queued.filterNot { it.state.isFinished }.flatMap { it.tags }.filter { it.startsWith(ID_TAG) }.map { it.removePrefix(ID_TAG) }
        }
    }

    private fun queue(work: Work, id: String?, kind: Kind? = null) {
        // The app sets WorkManager up before its own start; a test that doesn't has no queue.
        if (!WorkManager.isInitialized()) return
        val request = OneTimeWorkRequest.Builder(CheckWorker::class.java)
            .setInputData(workDataOf(CheckWorker.WORK to work.name, CheckWorker.ID to id, CheckWorker.KIND to kind?.name))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            // All searches failed: tried again in 3 hours (R1.3).
            .setBackoffCriteria(BackoffPolicy.LINEAR, 3, TimeUnit.HOURS)
            .addTag(TAG)
        if (id != null) request.addTag(ID_TAG + id)
        // A second report of a card must not be lost while the first is being written again.
        val policy = if (work == Work.REDO) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(graph.context).enqueueUniqueWork(name(work, id), policy, request.build())
    }

    companion object {
        const val TAG = "research"
        private const val ID_TAG = "id:"

        fun name(work: Work, id: String?): String = "research:${work.name}:${id ?: "all"}"
    }
}
