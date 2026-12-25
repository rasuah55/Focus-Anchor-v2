package dev.oneapp.app.phone

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.oneapp.app.AppGraph
import dev.oneapp.app.OneApp
import dev.oneapp.app.R
import dev.oneapp.app.ShareActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** "New note" in the phone's quick settings (K1.3): the small window, empty, without opening the app. */
class NewNoteTile : TileService() {
    override fun onTileAdded() = mark(true)
    override fun onTileRemoved() = mark(false)

    override fun onStartListening() {
        // Also for a button that was added before this was noted.
        mark(true)
        qsTile?.let {
            it.state = Tile.STATE_INACTIVE
            it.updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated", "NewApi")   // tileTap asks for the version first
    @Suppress("DEPRECATION")
    override fun onClick() {
        if ((application as OneApp).updateFailed) return
        tileTap(this, Build.VERSION.SDK_INT, isLocked, { unlockAndRun(it) }, { startActivityAndCollapse(it) }, { startActivityAndCollapse(it) })
    }

    private fun mark(there: Boolean) {
        val app = application as OneApp
        if (!app.updateFailed) markTile(app.graph, there)
    }
}

/** Android 14 and later take a PendingIntent, 13 only knows the Intent. A locked phone is unlocked first. */
internal fun tileTap(context: Context, sdk: Int, locked: Boolean, unlock: (Runnable) -> Unit, from34: (PendingIntent) -> Unit, on33: (Intent) -> Unit) {
    val intent = Intent(context, ShareActivity::class.java).setAction(ShareActivity.NEW_NOTE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val open = Runnable { if (sdk >= 34) from34(PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)) else on33(intent) }
    if (locked) unlock(open) else open.run()
}

/** "Add it" in Log and status: the phone asks me whether to add the button. */
fun addTile(graph: AppGraph) {
    val context = graph.context
    context.getSystemService(StatusBarManager::class.java).requestAddTileService(
        ComponentName(context, NewNoteTile::class.java), context.getString(R.string.new_note),
        Icon.createWithResource(context, R.drawable.ic_notify), context.mainExecutor,
    ) { result ->
        if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
            markTile(graph, true)
        }
    }
}

/** The status row that says whether the button is in quick settings; [TILE_THERE] = it is. */
const val TILE = "tile"
const val TILE_THERE = "added"

internal suspend fun noteTile(graph: AppGraph, there: Boolean) {
    if ((graph.status.get(TILE)?.detail == TILE_THERE) != there) graph.status.ok(TILE, if (there) TILE_THERE else "removed")
}

private fun markTile(graph: AppGraph, there: Boolean) {
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { noteTile(graph, there) } }
}
