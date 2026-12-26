package dev.oneapp.app.ui.money

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look

/** The services and keys page, as a part: it pads its own sides and holds no logic. A typed key is kept only while it is typed. */
@Composable fun KeysScreen(state: KeysState, on: (KeysEvent) -> Unit) {
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.l)) {
            item { Text("Keys for AI and search", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            keysItems(state, on)
        }
    }
}

/** The page without its title, for a list that holds it: this page, and the group of Log and status. */
fun LazyListScope.keysItems(state: KeysState, on: (KeysEvent) -> Unit) {
    item(key = "without") { Text(WITHOUT, style = Look.type.body, color = Look.colors.ink) }
    items(state.services, key = { it.name }) { row -> Service(row, on) }
    item { Leaves() }
}

@Composable private fun Service(row: ServiceRow, on: (KeysEvent) -> Unit) {
    var editing by rememberSaveable(row.name) { mutableStateOf(false) }
    var typed by remember(row.name) { mutableStateOf("") }
    var how by rememberSaveable(row.name) { mutableStateOf(false) }
    val browser = LocalUriHandler.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        Text(row.title, Modifier.semantics { heading() }, style = Look.type.label, color = Look.colors.ink)
        row.forAndCost?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
        // A phone without a browser keeps the address to read.
        // Not a PlainButton: its round ends cut the letters of an address that takes two lines.
        row.getAt?.let { at ->
            Text(
                "Get a key at $at",
                Modifier.fillMaxWidth().clickable(role = Role.Button) { runCatching { browser.openUri("https://$at") } }.heightIn(min = Look.space.touch).wrapContentHeight(),
                style = Look.type.label, color = Look.colors.accent,
            )
        }
        if (row.steps.isNotEmpty()) {
            Line("How to get one", { how = !how }, open = how)
            if (how) row.steps.forEachIndexed { i, step -> Text("${i + 1}. $step", style = Look.type.body, color = Look.colors.ink) }
        }
        if (row.saved && !editing) {
            Text("Saved on this phone", style = Look.type.caption, color = Look.colors.inkMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
                PlainButton("Replace", { editing = true })
                PlainButton("Remove", { on(KeysEvent.Remove(row.name)) })
            }
        } else {
            if (row.unreadable) Text("Type it again.", style = Look.type.body, color = Look.colors.ink)
            OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true, label = { Text(row.fieldName) },
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            PlainButton("Save", {
                on(KeysEvent.Save(row.name, typed))
                typed = ""
                editing = false
            })
        }
        if (row.testable) {
            PlainButton("Test it", { on(KeysEvent.Test(row.name)) })
            row.result?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
        }
    }
}

/** The table "What leaves this phone", in plain words. */
@Composable private fun Leaves() {
    Column(Modifier.fillMaxWidth().padding(top = Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        Text("What leaves this phone", Modifier.semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)
        LEAVES.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
        Text("Search companies keep their own records of searches. OpenRouter sees each AI request and says it doesn't keep the words.", style = Look.type.caption, color = Look.colors.inkMuted)
    }
}

private const val WITHOUT =
    "Everything works without keys. An AI key makes the cards read better and lets me answer in whole sentences. A search key finds more."

private val LEAVES = listOf(
    "To OpenRouter and one provider: a job's input and my OpenRouter key. Never: keys of others, or more than the job needs.",
    "To Exa, Tavily, DeepSeek and Brave: a short query, country, language, dates. Never: names from my notes, profile figures, sensitive titles.",
    "To free search and feeds: the same kind of query, or a feed's address. Never: the same.",
    "To a web page's site: its address. Never: anything of mine.",
    "To GitHub: encrypted batches, repository searches and names. Never: readable notes.",
    "To my mailbox: sign-in and reading. Never: sending mail.",
    "Rate services: nothing of mine.",
)
