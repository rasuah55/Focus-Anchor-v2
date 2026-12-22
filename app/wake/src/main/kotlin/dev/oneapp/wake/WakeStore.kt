package dev.oneapp.wake

import android.content.Context
import java.io.File

/** The one text file in the app's files folder. Reads and writes go through here, one at a time. */
class WakeStore(context: Context) {
    private val file = File(context.filesDir, "nights.txt")

    fun read(): WakeLog = synchronized(LOCK) {
        if (file.exists()) WakeRules.parse(file.readText()) else WakeLog(null, emptyList())
    }

    fun update(change: (WakeLog) -> WakeLog) = synchronized(LOCK) {
        val current = if (file.exists()) WakeRules.parse(file.readText()) else WakeLog(null, emptyList())
        file.writeText(WakeRules.write(change(current)))
    }

    private companion object {
        val LOCK = Any()
    }
}
