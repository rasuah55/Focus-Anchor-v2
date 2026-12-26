package dev.oneapp.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.oneapp.core.Scenes
import dev.oneapp.core.today
import dev.oneapp.data.Fill
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Debug builds only. `adb shell am broadcast -n dev.oneapp.phone/dev.oneapp.app.FillReceiver --es scene morning` fills an empty app
 * with a made-up scene, dated today, and builds today's digest. `--ez started true` also passes over the first start; the scene "empty" does only that. An app that has any rows is left as it is.
 */
class FillReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("scene") ?: return
        if (name !in Scenes.names && name != "empty") return
        if ((context.applicationContext as OneApp).updateFailed) return
        val graph = context.graph
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (!Fill.isEmpty(graph.db)) return@launch
                if (name != "empty") Fill.into(graph.db, Scenes.of(name, graph.clock.now()))
                if (name != "empty") graph.digestBook.build(graph.clock.today().toString())
                if (intent.getBooleanExtra("started", false)) graph.status.ok("first:end")
            } finally {
                pending.finish()
            }
        }
    }
}
