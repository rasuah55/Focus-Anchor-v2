package dev.oneapp.app

import android.app.Application

/** The app's process. Starts nothing that a screen or an alarm doesn't need. */
class OneApp : Application() {
    val graph by lazy { AppGraph(this) }
}
