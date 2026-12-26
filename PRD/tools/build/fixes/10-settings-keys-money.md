# 10 · Settings, keys and money

Read `00-rules.md` first. **Needs:** 01-T4 and 04-T4 for the row E31 of T9; 02-T1, T2, T5 (sheets, `readTime`, numbers); 03-T4 (switches). **T1 stops people most: do it first.** T1 to T5 need nothing from others.

**What will be different.** Each key has its field right under its own heading, and a key put in the wrong field is noticed before it is saved. A link that can't open says so. "Back to normal" says to what. The first rows of Settings say what they open. Numbers carry their unit, money its ₹, and every setting has a label in plain words.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| W04 | In Fine tuning the two gaps between looks show "1.0" and "30.0"; every other number is whole. (Seen once, *bothers*) | yes | T4 |
| W25 | "Back to normal" doesn't say what it resets. It resets only the setting above it, and shows only when that one was changed, but it stands loose between two settings. Beside "Pick a folder" it takes the folder away. (Seen about 35 times, *stops you*) | yes | T3 |
| W26 | The first rows are statements and not names: "No backup yet.", "₹0 of ₹2,000 this month.", "The phone may stop me at night." They don't say what opens. (Seen about 14 times, *bothers*) | yes | T5 |
| W27 | "Cost at your pace: unknown" on every model: neither what "your pace" is nor what would make it known. (Seen about 7 times, *bothers*) | yes | T6 |
| W28 | "In use", "A spare", "Use", "Take off spares": what a spare is for, and what "Use" changes, isn't said. (Seen about 6 times, *bothers*) | yes | T6 |
| W29 | "Alone", "Ask first" and "Off" don't say what will happen. "Set how often and how deep to search" sounds like a setting for how often, but only says whether the app may do it. (Seen 3 times, *bothers*) | yes | T7 |
| W30 | Amounts of money stand without ₹: 2000, 20. (Seen 2 times, *small*) | yes | T4 |
| W31 | Fine tuning speaks in words of its own: "the catch-up", "the night's work", "a skipped item returns", "one area". The numbers have no unit beside them. (Seen about 9 times, *bothers*) | yes | T8 |
| W32 | After a key is saved or tested, "Saved on this phone", "That key wasn't accepted." and "Save a key first." don't name the service, and the next heading is another one. (Seen 4 times, *bothers*) | yes | T1 |
| W33 | "DeepSeek" stands once as the maker of a model and once as a heading for web search; what Exa is for isn't said. (Seen 3 times, *bothers*) | yes | T1 |
| W59 | "Ideas for posts shown unfolded" and "Days before a used subject may come back" don't read like settings. (*bothers*) | yes | T8 |
| W66 | The report for the maker holds an instruction to an AI ("Find the cause at these places, fix it and add a test."). (*bothers*) | yes | T9 |
| P09 | "File notes" and "Set how often and how deep to search" have only "Alone" and "Off"; the other rows have "Ask first" too. It is meant so in the code, but nothing says why. (Seen 2 times, *bothers*) | yes | T7 |
| P18 | "A DeepSeek key goes below", says the text about OpenRouter. The next field is the one for OpenRouter; the one for DeepSeek comes after its own heading, which says "Web search only". Testers held that the field doesn't exist, and one can put the wrong key into the wrong field. The same with Exa and Tavily: their field stands below the link. (Seen about 35 times, *stops you*) | yes | T1 |
| P41 | The Phone group in Settings is missing, or has no "Set it up" to go back to the first pages. (Seen 4 times, *bothers*) | `?` | T9 |
| T04 | "Get a key at …" and other links: when the phone can't open the page, nothing is said. (Seen 5 times, *stops you*; it failed in the emulator, maybe only there) | yes | T2 |
| S21 | Which model is in use is said only in small grey letters under its name, "In use" or "A spare". (Seen about 7 times, *bothers*) | yes | T6 |
| E31 | The words typed in "Search the log" don't narrow the list. (Seen 3 times, *bothers*) | `?` | T9 |

## Tasks

### T1 The right key in the right field (P18, W32, W33)

**Files:** `UI/money/KeysModel.kt`, `KeysScreen.kt`. **Safety:** a key is never logged, never put into the state, never sent anywhere but by "Test it". In tests use made-up ones like `sk-or-v1-test`. Never call a real service.

1. The page gets three groups, each with a heading in `Look.type.title` and one sentence. `KeysModel.Page` gets `group: String`:

| Group | Sentence | Services in it, in this order |
| --- | --- | --- |
| The AI | One key is enough. It writes the cards and answers questions. | OpenRouter |
| Searching the web | Each of these finds more pages. One is enough; Exa has the most free searches. | Exa, Tavily, Brave, DeepSeek |
| Other things | Only if you use them. | GitHub copy, GitHub reading, Mail address, Mail password, Desktop passphrase |

   Changing the order of `PAGE` changes nothing else: the order in which searches are tried is `Settings.searchServices`. Check with `grep -rn "KeysModel.PAGE" app/app/src`.
2. New texts (`title`, `forAndCost`); the steps stay:

| Service | Title | Text |
| --- | --- | --- |
| OPENROUTER | OpenRouter | This service passes my questions to the AI model you pick. The model is DeepSeek's unless you change it, and it still needs a key from OpenRouter, not one from DeepSeek. About ₹100 a month. |
| EXA | Exa | A search engine for the web. 2,500 searches a month free, then about ₹460 per 1,000. |
| TAVILY | Tavily | A search engine for the web. 1,000 searches a month free, then about ₹920 per 1,000. |
| BRAVE | Brave Search | A search engine for the web. About 1,000 searches a month free, then about ₹575 per 1,000. It may ask for a card. |
| DEEPSEEK | DeepSeek, for searching only | This key is used for searching the web, not for the AI above. About ₹90 per 1,000 searches, none free. |

   The four sentences on the limit, top-up and data retention are in the steps already; they don't need to stand twice. The field's label uses the short name: `fieldName` for DEEPSEEK is "DeepSeek search key", for the others as now.
3. Order inside one service: heading, text, **the field and "Save"** (or "Saved"), then "Get a key at …", then "How to get one". So no other service's field ever stands nearer than its own. Around each service: `Column(Modifier.background(Look.colors.surface, RoundedCornerShape(Look.space.cardCorner)).padding(Look.space.l))`, so that one sees where it ends.
4. A key in the wrong field. In `KeysModel.kt`:

```kotlin
/** Whose key this looks like, by how it begins; null when it can't be told. */
internal fun looksLike(key: String): KeyName? {
    val k = key.trim()
    return when {
        k.startsWith("sk-or-") -> KeyName.OPENROUTER
        k.startsWith("tvly-") -> KeyName.TAVILY
        k.startsWith("ghp_") || k.startsWith("github_pat_") -> KeyName.GITHUB
        k.startsWith("BSA") -> KeyName.BRAVE
        else -> null
    }
}

/** What to say when a key looks like another service's; null when it fits or can't be told. */
internal fun wrongField(name: KeyName, key: String): String? {
    val whose = looksLike(key)
    val k = key.trim()
    return when {
        name == KeyName.OPENROUTER && k.startsWith("sk-") && whose == null -> "OpenRouter's keys begin with sk-or-. Is this one from another service?"
        whose == null || whose == name -> null
        whose == KeyName.GITHUB && name == KeyName.GITHUB_READ -> null
        name in setOf(KeyName.MAIL_ADDRESS, KeyName.MAIL_PASSWORD, KeyName.DESKTOP_PASSPHRASE) -> null
        else -> "This looks like a key from ${KeysModel.PAGE.first { it.name == whose }.title}."
    }
}
```

   In `Service`: "Save" with `wrongField(row.name, typed) != null` doesn't save the first time; it shows the sentence under the field in `Look.colors.ink`, and the button becomes "Save it here anyway". Typing changes it back to "Save". It is a warning, not a lock: the services may change their keys. An empty field: `Missing("Paste the key first.")`.
5. **W32.** Messages name the service. Under the field, in the same box:
   - after Save: "Your OpenRouter key is saved on this phone. Tap Test it to see if it works." (without the second sentence where there is no test);
   - `Saved on this phone` becomes "OpenRouter key: saved on this phone";
   - results: `KeysModel.on(Test)` stores `"${title}: " + words with a small first letter`, for example "OpenRouter: that key wasn't accepted." A small function `named(title, words)`; `KeyTest`'s own texts stay, other places use them;
   - "Test it" is drawn only when a key is saved, or "Save a key first." can come up. While a test runs: "Testing…" in its place (`ServiceRow.testing`), so a slow line isn't taken for a dead button;
   - mail address and passphrase: "Your mail address is saved on this phone."
   The line has `liveRegion = LiveRegionMode.Polite`.
6. "Remove" takes the key away at once, and a key can't be brought back by Undo. Ask first with `Question("Remove your OpenRouter key?", "You would have to paste it again.", "Remove it", "Keep it", …)` in the same box.

**Tests** in `KeysScreenTest`: `eachFieldStandsUnderItsOwnHeading` (for all rows: the top of the field is below its heading and above the next heading), `aKeyOfAnotherServiceIsNoticed` (`tvly-x` in OpenRouter: the sentence, nothing saved; second tap: saved), `savingNamesTheService`, `theTestNamesTheService`, `removingAsks`; a table for `wrongField` with every service. `TruthScreensTest`, `LogScreenTest` and the first start use this page: put the new words in. Pictures light, dark, 200%.

### T2 A link that can't open says so (T04)

1. New file `UI/parts/OpenPage.kt`:

```kotlin
/** Opens a page in the browser. When the phone can't, it says so and shows the address, which can be copied. Give the lambda to every link. */
class PageOpener internal constructor(private val uris: UriHandler, private val failed: MutableState<String?>) {
    fun open(url: String) { failed.value = if (runCatching { uris.openUri(url) }.isSuccess) null else url }
    internal val address: String? get() = failed.value
}

@Composable fun rememberPageOpener(): PageOpener {
    val uris = LocalUriHandler.current
    val failed = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(uris) { PageOpener(uris, failed) }
}

/** Stands right under the link. Nothing while pages open as they should. */
@Composable fun CouldNotOpen(opener: PageOpener) {
    val url = opener.address ?: return
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Text("This phone couldn't open the page. Its address is:", style = Look.type.caption, color = Look.colors.inkMuted)
        SelectionContainer { Text(url, style = Look.type.body, color = Look.colors.ink) }
    }
}
```

2. Use it at every `openUri` (`grep -rn "openUri" app/app/src/main`), with `CouldNotOpen` right below the link or button: `KeysScreen`, `NoteScreen` ("Open the page"), `Editor` (under the text), `FindingDeck` (three places: under the open card), `OpportunitiesScreen` and `OpportunityScreen` (under the card). Afterwards `openUri(` stands only in `OpenPage.kt`.
3. `KeysScreen` has no browser needed to go on: the address is part of the link's own words, which stay.

**Test:** new `OpenPageTest` in `TEST/ui/parts`: with `LocalUriHandler` that throws (`TruthScreensTest` has one to copy): tap: the sentence and the address are displayed; with one that works: nothing. One in `KeysScreenTest`: `aLinkThatCantOpenSaysSo`.

### T3 "Back to normal" says to what (W25)

**File:** `UI/parts/SettingRows.kt`, `SettingRow`; `UI/status/BackupRows.kt`.

1. The button stands with its setting: inside the setting's own column, under its control, and says the value: `PlainButton("Back to ${normalWords(s)}", …, Modifier.semantics { contentDescription = "Back to ${normalWords(s)}: ${s.label}" })`.

```kotlin
/** The value a setting starts with, as its button names it: "5", "₹20", "On", "08:00". A long one is "the usual". */
internal fun normalWords(s: Setting<*>): String = when (val d = s.default) {
    is Boolean -> if (d) "On" else "Off"
    is Int, is Double -> shown(s, d as Any)
    is String -> when { s.key.startsWith("alone.") -> ALONE.first { it.first == d }.second; TIME.matches(d) -> d; else -> "the usual" }
    else -> "the usual"
}
```

2. A `Boolean` needs no such button: one tap on the switch does the same. Leave it out there.
3. In `BackupRows` the same words take the folder away. There it becomes `PlainButton("Stop backing up to this folder", …)`; under it nothing. The message after it: "Backups to Documents are off. The files in it stay." with Undo; `BackupEvent.Folder("")` returns null as its line now: return that sentence.

**Tests** in `SettingRowsTest`: `backToNormalOnDigestTopAtEightGivesFive` finds "Back to 5"; `aSwitchHasNoBackToNormal`; `aSettingAtItsDefaultHasNoBackToNormal` stays. `StatusFullTest`: `stoppingTheFolderSaysSo`.

### T4 Whole numbers, ₹ and units (W04, W30)

**File:** `UI/parts/SettingRows.kt`, `shown`.

```kotlin
/** A number as its row shows it: "40%", "₹2,000", "$0.15", "5.5%", "30 days", "3 hours". */
fun shown(s: Setting<*>, value: Any): String {
    val n = (value as? Number)?.toDouble() ?: return value.toString()
    val r = s.range
    if (r != null && r.start >= 0.0 && r.endInclusive <= 1.0) return "${Math.round(n * 100)}%"
    val plain = if (n == Math.rint(n)) "%,d".format(Locale.ENGLISH, n.toLong()) else n.toBigDecimal().stripTrailingZeros().toPlainString()
    fun of(one: String, many: String) = "$plain ${if (n == 1.0) one else many}"
    return when (s.key) {
        "money.monthLimitInr", "money.askAboveInr", "money.inrPerUsd" -> "₹$plain"
        "ai.maxInUsd", "ai.maxOutUsd" -> "$" + plain
        "money.feePercent", "money.taxPercent" -> "$plain%"
        in MINUTES -> minutesShown(n.toInt())
        in DAYS -> of("day", "days")
        in WEEKS -> of("week", "weeks")
        else -> plain
    }
}
```

`ai.maxInUsd` has a range that starts at 0.01 and goes to 5, so it isn't taken for a share; `money.digestReserve` is one. `MINUTES`: `night.leadMinutes`, `timer.countdownMinutes`, `feed.minutesPicked`, `feed.minutesMax`; `minutesShown`: below 60 "25 minutes"; whole hours "3 hours", "1 hour"; whole days from 2880 "3 days"; else "2 hours 30 minutes". `DAYS` = every key of `Settings.kt` whose label speaks of days: take all that end in `Days`, `DaysMin`, `DaysMax` or `.days` or `afterDays`, `keepDays`; `WEEKS` = `backup.keepWeeks`. Write the lists out as sets of keys; a test (below) compares them with `Settings.all`.

The typed field still takes the bare number: `label = "Now $value"` becomes "Now ${shown(s, value)}", and `supportingText` names the unit: "From 0 to 2000, in rupees". `StatusFullTest.aNumberThatIsNotAShareStaysAsItIs` gets the new words.

**Tests** in `SettingRowsTest`: a table of `shown` for one key of each kind, 1.0 → "1 day", 0.5 → "0.5 days", 30.0 → "30 days", 2000 → "₹2,000", 4320 → "3 days"; `everyNumberHasAUnitOrIsACount`: for all `Settings.all` with a range, `shown` isn't bare digits, except the keys in a written list of counts (`digest.top`, `today.top`, `digest.returnsMax`, `catchUp.items`, `ask.shown`, `notify.bigNewsPerDay`, `project.splitNotes`, `task.shortList`, `task.slipTimes`, `search.*`, `ai.checkAbove`, `posts.open`).

### T5 The first rows say what they open (W26)

**Files:** `CORE/status/Health.kt` stays as it is (Today uses the sentences); `UI/status/StatusScreen.kt`.

`state.open` and `state.folded` are drawn as `Line(line.text, { show(line.group) })`. Draw them with what opens first and the sentence small under it: `Line(waysTo(line), { show(line.group) }, under = line.text)`.

```kotlin
/** What a tap on a health line leads to. */
private fun waysTo(line: HealthLine): String = when (line.id) {
    "search", "ai", "mail" -> if (line.group == KEYS) "Look at the keys" else "Look at AI and money"
    "digest", "phone" -> if (line.good) "Look at the phone's settings" else "Let the phone work at night"
    "backup" -> if (line.good) "Look at the backup" else "Set up a backup"
    "desktop" -> "Look at the copy on your computer"
    "money" -> "See what the AI and searches cost"
    else -> line.group
}
```

"Add a key for the AI" stays: it says what it does. A line that isn't good keeps its place above the good ones; nothing is coloured red.

**Tests:** `StatusScreenTest`: `eachHealthLineSaysWhatItOpens`; `theBackupLineOpensItsGroup`, `todaysMoneyLineOpensItsGroup` still find the sentence (`onNodeWithText(…, useUnmergedTree = true)`, or `substring = true`). Pictures anew.

### T6 The models: which is in use, what a spare is, what it costs (W27, W28, S21)

**Files:** `UI/money/MoneyModel.kt`, `MoneyScreen.kt`.

1. "Model" becomes two parts:
   - heading "The AI model in use", one framed row (`Look.colors.surface`, corner as cards): its name in `Look.type.title`, "In use" as a `SaysChip` (plan 03) or in `Look.type.label` with "✓ " before it, and its cost;
   - `Section("Other models", count, …)`, folded, with one sentence at its top: "Use changes which model writes the cards from now on. A spare is tried by itself when the one in use doesn't answer."
2. Buttons: "Use" → "Use this one"; "Keep as spare" → "Keep as a spare"; "Take off spares" → "Not a spare any more". After "Use this one" the message says "The AI now uses z-ai/glm-5.3-flash", with Undo: `CommonActions` line 117 writes "Changed: ${s.label}"; for `ai.model` alone say this. Don't change other keys' lines.
3. The name: `deepseek/deepseek-v4.1-flash-1214` isn't read by anyone. Show the part after "/" with "-" as spaces and the first letter large ("Deepseek v4.1 flash 1214"), and the whole id small under it: it is what the maker's page calls it. A pure function `modelWords(id)`.
4. **W27.** `pace` has three cases (`ModelList.monthAtPace` is null when the model in use isn't on the list, which is so until the list has been read once; under 7 days of use it reckons with a usual amount):

| Case | Words |
| --- | --- |
| `m.aiDays30 >= 7` | About ₹120 a month, if you use it as in the last 30 days |
| fewer days | About ₹120 a month in usual use |
| null | nothing in the row; once under the heading "Other models": "What each would cost shows when the list of models has been read. That needs a key for the AI and a connection." |

5. "By job", "By service", "By day" have headings that say what they count: "Spent by kind of work this month", "Spent by service this month", "Spent by day this month"; "Earlier months" stays.

**Tests** in `MoneyScreenTest`: `theModelInUseStandsAlone`, `aSpareIsExplained`, `withoutAListNoRowSaysUnknown`; `aModelAtTwiceThePriceShowsTwiceTheFigureOnItsLine`, `unknownCurrentModelGivesUnknownNotAGuess` and `changingTheModelSendsTheSettingOnce` get the new words, with the same meaning: never a guess. Pictures light, dark, 200%.

### T7 What it may do alone (W29, P09)

**Files:** `CORE/settings/Settings.kt` (labels), `UI/parts/SettingRows.kt` (`ALONE`, `TWO_CHOICES`), `UI/status/StatusScreen.kt`.

1. At the top of the group "What it may do alone", one sentence: "Alone: it does it and says so in the diary, where you can undo it. Ask first: it asks under Waiting for a yes. Off: it never does it."
2. Labels, and a caption under each (`SettingItem` gets no new field; put a map `ABOUT: Map<String, String>` by key into `SettingRows.kt` and draw it in `Look.type.caption`, `inkMuted`, under the label):

| Key | Label | Caption |
| --- | --- | --- |
| alone.fileNotes | Put my notes under projects and topics | Alone or not at all: you can move a note any time. |
| alone.rhythm | Decide how often it looks for a topic, and how thoroughly | More often when there is much news. Alone or not at all: it changes a little every day, too often to ask. |
| alone.learn | Show more or less of a topic | Goes by what you open and what you pass over. |
| alone.sleepProjects | Put projects I don't work on to sleep | They leave the list until you open them. |
| alone.pauseTopics | Pause topics with no news, or that I don't read | It stops looking for them until you follow them again. |
| alone.addTasks | Add a task when a deadline or an opportunity needs one | |
| alone.fromNotes | Write down decisions and next steps from my notes | |

   Check each caption against the code that reads the key (`grep -rn "Settings.alone" app/data/src/main`); write what is true.
3. Chips: "Alone", "Ask first", "Off" stay: the sentence explains them.

**Tests** in `SettingRowsTest`: `aloneRhythmOffersAloneAndOffOnly` stays and also finds its caption; `StatusScreenTest`: `aloneIsExplained`.

### T8 Labels in plain words (W31, W59)

**File:** `CORE/settings/Settings.kt`. Only the label text changes, never a key, a number or a range. T4 gives the units, so "in days" and "in minutes" go.

| Key | New label |
| --- | --- |
| night.leadMinutes | How long before the digest it starts looking for news |
| digest.skippedLookbackDays | A story you passed over can come back for this long |
| digest.deadlineSoonDays | A story you passed over comes back this long before its deadline |
| digest.returnsMax | How many times one story may come back |
| catchUp.afterDays | After this long without opening a digest, show a short summary of what you missed |
| catchUp.items | Stories in that summary |
| digest.outsideShare | Part of the digest for things you don't usually read about |
| digest.topicShareMax | The most that one subject may take of the first stories |
| ask.shown | Questions shown at once under Waiting for a yes |
| ask.fadeDays | A question goes away unanswered after |
| project.outsideCheckDays | For a sleeping project, look for outside changes every |
| project.splitNotes | Notes on one side subject before it offers a project of its own |
| task.slipTimes | Times a task is put off before it offers help |
| search.quickQueries | Searches in a normal look for a topic |
| search.digRounds | The most searches in a thorough look |
| search.digsPerDay | Thorough looks it may start by itself in a day |
| search.topicDaysMin | Look for a topic at most every |
| search.topicDaysMax | Look for a topic at least every |
| feed.minutesPicked | Check the sources you picked every |
| feed.minutesMax | Check a source that rarely writes at least every |
| money.digestReserve | Part of each day's money kept for the digest |
| money.feePercent | Fee when you buy credit |
| money.taxPercent | Tax on what you buy |
| money.inrPerUsd | Rupees to the dollar, when today's rate isn't known |
| ai.maxInUsd | The most a model may cost for reading a million word-pieces |
| ai.maxOutUsd | The most a model may cost for writing a million word-pieces |
| ai.checkAbove | Ask before one request changes more things than |
| money.monthLimitInr | The most the app may cost in a month |
| money.askAboveInr | Ask before one thing costs more than |
| bin.days | A deleted thing can be brought back for |
| posts.open | Ideas for posts shown without opening the list |
| posts.fadeDays | An idea for a post goes away unanswered after |
| posts.subjectDays | Don't suggest a subject again for |
| backup.keepDays | Daily backups kept for |
| backup.keepWeeks | Weekly backups kept for |
| desktop.lateDays | Say on Today when the computer has had no copy for |
| desktop.clearDays | Clear waiting copies from GitHub after |

1. Read the code that uses a key when a label could mean two things, and keep the label true (`backup.keepDays` counts daily files, for example: if it counts files and not days, "Daily backups kept" and no unit).
2. Fine tuning gets a sentence under its title: "Small numbers behind the scenes. Nothing here needs to be changed." and headings by the first part of the key, in the order of `Settings.kt`: "Digest", "Questions", "Projects and tasks", "Looking for news", "Money", "The AI", "Ideas for posts", "Backup and computer".
3. The box finds settings by their labels (`settingsFor`), and old log lines hold old labels; both are fine.

**Tests:** `eachFineSettingHasARow` stays; new `theLabelsArePlain` in `SettingRowsTest`: no label contains "catch-up", "the night's", "in days", "in minutes", "in rupees", "unfolded"; none is longer than 90 letters. Labels quoted in tests: `grep -rn "<old label>" app/*/src/test`.

### T9 The report, the log, and the Phone group (W66, E31, P41)

1. **W66.** `CORE/report/Report.kt`: the last line "Find the cause at these places, fix it and add a test." goes; the text ends with the faults. In `StatusScreen`, above "Copy" and "Share": "This is for the person who makes the app. It holds no notes, names or keys." `ReportTest` gets the new end.
2. The ones only seen on the emulator:

| ID | Test, class | What it does | If it is real |
| --- | --- | --- | --- |
| E31 | `typingNarrowsTheDiary`, `LogScreenTest` | with a `LogModel` and three entries: type "photo" letter by letter with `performTextInput`: only the entry with "photo" is left, the field holds "photo"; clear it: all three are back; type "zzz": "Nothing in the diary has “zzz” in it." | By the code the list narrows (`LogQueries.page`). Two things made it look otherwise, and both are fixed in any case: the list was hidden by the keyboard (01-T4), and with nothing found the words are the same as for an empty diary: in `LogSection` say "Nothing in the diary has “…” in it." when `state.search` isn't blank. The field's text goes through the model and back, so fast typing can lose letters: keep the text in the field itself with `rememberSaveable` and only send it on |
| P41 | `thePhoneGroupOpensEachStep`, `StatusFullTest` | with "first:battery" skipped and again with nothing skipped: open "Phone": there is always at least one line | The group is there, but empty once nothing was skipped. Fix in any case: under "Phone" always show `Line("See the first pages again", { go(Route.FirstStart(…)) })` with the first page's number (`Step.entries.first().page`), after the skipped steps. Check in `FirstStartModel` that going through it again changes nothing by itself. |

## Last check of the group

`KeysScreenTest`, `MoneyScreenTest`, `SettingRowsTest`, `SettingsReachTest`, `StatusScreenTest`, `StatusFullTest`, `DesktopRowsTest`, `LogScreenTest`, `TruthScreensTest`, `OpenPageTest`, `LookAuditTest`, `OpportunitiesScreenTest`; core: `ReportTest`.

`grep -rn "openUri(" app/app/src/main` finds only `OpenPage.kt`. `grep -rn "\"Back to normal\"\|Cost at your pace\|Find the cause" app/*/src/main` finds nothing.
