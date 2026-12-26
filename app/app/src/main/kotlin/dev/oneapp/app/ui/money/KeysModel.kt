package dev.oneapp.app.ui.money

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.net.KeyName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One service on the page: what it is for, where its key comes from, whether a key is saved, and the words of the last test. Never a key. */
data class ServiceRow(val name: KeyName, val title: String, val forAndCost: String?, val getAt: String?, val saved: Boolean, val result: String?, val testable: Boolean, val unreadable: Boolean = false, val steps: List<String> = emptyList())

data class KeysState(val services: List<ServiceRow> = emptyList())

/** What stands in the field: whose key it is, so that no key is put into another's field. */
val ServiceRow.fieldName: String
    get() = if (name == KeyName.MAIL_ADDRESS || name == KeyName.MAIL_PASSWORD || name == KeyName.DESKTOP_PASSPHRASE) title else "$title key"

sealed interface KeysEvent {
    /** The typed key goes straight to the vault; the page keeps nothing of it. */
    data class Save(val name: KeyName, val value: String) : KeysEvent
    data class Remove(val name: KeyName) : KeysEvent
    data class Test(val name: KeyName) : KeysEvent
}

/** The services and keys page. It asks the vault and the test; it never holds a key in its state. */
class KeysModel(private val graph: AppGraph) : ViewModel() {
    private val saved = MutableStateFlow(KeyName.values().filter { graph.keys.get(it) != null }.toSet())
    private val results = MutableStateFlow<Map<KeyName, String>>(emptyMap())

    val state: StateFlow<KeysState> = combine(saved, results) { s, r ->
        KeysState(PAGE.map { p ->
            // A file that is there but won't open: said, so it isn't taken for a key never typed.
            val unreadable = p.name !in s && graph.keys.changedAt(p.name) != 0L
            ServiceRow(p.name, p.title, p.forAndCost, p.getAt, p.name in s, r[p.name], p.name in TESTABLE, unreadable, p.steps)
        })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), KeysState())

    fun on(event: KeysEvent) {
        when (event) {
            is KeysEvent.Save -> if (event.value.isNotBlank()) {
                graph.keys.set(event.name, event.value)
                saved.update { it + event.name }
                results.update { it - event.name }
            }
            is KeysEvent.Remove -> {
                graph.keys.remove(event.name)
                saved.update { it - event.name }
                results.update { it - event.name }
            }
            is KeysEvent.Test -> viewModelScope.launch {
                val words = graph.keyTest.testKey(event.name)
                results.update { it + (event.name to words) }
            }
        }
    }

    data class Page(val name: KeyName, val title: String, val forAndCost: String?, val getAt: String?, val steps: List<String> = emptyList())

    companion object {
        /** The fields with a Test it button. The three others are only fields. */
        val TESTABLE = setOf(KeyName.OPENROUTER, KeyName.EXA, KeyName.TAVILY, KeyName.BRAVE, KeyName.DEEPSEEK, KeyName.GITHUB, KeyName.GITHUB_READ)

        /** The services in the order the page shows them, with the words the sheet gives for each. */
        val PAGE: List<Page> = listOf(
            Page(KeyName.OPENROUTER, "OpenRouter", "The AI: DeepSeek, unless you pick another model. It takes a key from OpenRouter; a DeepSeek key goes below. About ₹100 a month. Set a monthly limit on the key, leave automatic top-up off, and switch zero data retention on.", "openrouter.ai/settings/keys", listOf(
                "Make an account and buy some credit first.",
                "Open the page above and make a new key.",
                "Set a monthly limit on the key, and leave automatic top-up off.",
                "Switch zero data retention on, then paste the key here.",
            )),
            Page(KeyName.DEEPSEEK, "DeepSeek", "Web search only: the AI uses the OpenRouter key. About ₹90 per 1,000, none free.", "platform.deepseek.com/api_keys", listOf(
                "Make an account and add a little credit.",
                "Open the page above and make a new key.",
                "Copy it and paste it here.",
            )),
            Page(KeyName.EXA, "Exa", "Web search. 2,500 a month free, then about ₹460 per 1,000.", "dashboard.exa.ai/api-keys", listOf(
                "Make an account on their site.",
                "Open the page above and make a new key.",
                "Copy it and paste it here.",
            )),
            Page(KeyName.TAVILY, "Tavily", "Web search. 1,000 a month free, then about ₹920 per 1,000.", "app.tavily.com", listOf(
                "Make an account on their site.",
                "Once signed in, find your key, or make one.",
                "Copy it and paste it here.",
            )),
            Page(KeyName.BRAVE, "Brave", "Web search. About 1,000 a month free, then about ₹575 per 1,000. It may ask for a card.", "api-dashboard.search.brave.com", listOf(
                "Make an account on their site.",
                "Take the free plan. It may ask for a card.",
                "Make a key, copy it and paste it here.",
            )),
            Page(KeyName.GITHUB, "GitHub copy", "Passes encrypted copies to your desktop. Free.", "github.com/settings/personal-access-tokens", listOf(
                "Make one private repository with a README, for the copy alone.",
                "Open the page above and make a fine-grained key for that one repository alone.",
                "Give it \"Contents: read and write\", with no end date or one a year away.",
                "Copy the key and paste it here.",
            )),
            Page(KeyName.GITHUB_READ, "GitHub reading", "Reads your repositories and searches GitHub. Free.", "github.com/settings/personal-access-tokens", listOf(
                "Open the page above and make a new fine-grained key.",
                "Choose the repositories of your projects, with \"Contents: read-only\".",
                "Give it no end date or one a year away.",
                "Copy the key and paste it here.",
            )),
            Page(KeyName.MAIL_ADDRESS, "Mail address", "The mailbox your newsletters come to. Use one for newsletters only.", null),
            Page(KeyName.MAIL_PASSWORD, "Mail password", "The app password of that mailbox, not its usual password.", null),
            Page(KeyName.DESKTOP_PASSPHRASE, "Desktop passphrase", "Locks the copy for your desktop. Make one up, and type the same one into the program on your computer.", null),
        )
    }
}
