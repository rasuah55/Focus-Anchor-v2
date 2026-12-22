package dev.oneapp.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.Screen
import dev.oneapp.app.ui.Shell
import dev.oneapp.app.ui.theme.OneTheme
import kotlinx.serialization.json.Json

/** The shell: the screen the route shows, the four places under it. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as OneApp).graph
        setContent { App(graph) }
    }
}

/** The Box is still empty: its part lands in its own package and goes in the box slot here. */
@Composable private fun App(graph: AppGraph) {
    OneTheme {
        // The route is kept as its JSON text, so it survives a rotation.
        var saved by rememberSaveable { mutableStateOf(Json.encodeToString(Route.serializer(), Route.Today)) }
        val route = Json.decodeFromString(Route.serializer(), saved)
        Shell(route, go = { saved = Json.encodeToString(Route.serializer(), it) }, box = {}, content = { Screen(route, graph) })
    }
}
