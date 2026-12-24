package dev.oneapp.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.ui.notes.NotesModel
import dev.oneapp.app.ui.notes.NotesScreen
import dev.oneapp.app.ui.theme.OneTheme

/** Shows the example screen until PK-AP1 puts the shell with its four places here. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val model = viewModel { NotesModel(graph) }
            val state by model.state.collectAsStateWithLifecycle()
            OneTheme { NotesScreen(state, model::on) }
        }
    }
}
