# Quick capture and small comforts

Researched 24 December 2026, a short pass. "Not checked" means no page read in this pass confirmed it. Much of part A rests on vendor help pages and search summaries. No phone was tried.

## 1. What the others do

| App | Share window | Selected text | Tile | Widget | Long-press shortcuts | Files and other |
|---|---|---|---|---|---|---|
| Google Keep | not checked | not checked | not checked | Quick capture: buttons that start a note ([help](https://support.google.com/keep/answer/13302793)) | not checked | lock-screen note button had no confirmed rollout as of May 2026 (search summary only) |
| Todoist | not checked | not checked | "Add task" ([help](https://todoist.com/help/articles/add-an-add-task-quick-setting-tile-on-android)) | add button; task list with tick and add; 1×1 voice capture ([help](https://www.todoist.com/help/todoist/features/use-a-todoist-widget-on-your-android-device-632pZA)) | not checked | swipe is user's choice of select, complete, schedule, delete ([help](https://todoist.com/help/articles/how-to-change-your-swipe-actions-D5DQOQz6)) |
| TickTick | not checked | not checked | not checked | "+" opens quick add ([help](https://help.ticktick.com/articles/7055782422935240704)) | not checked | hold "+" to speak (same page); can read the clipboard in quick add (search summary only) |
| Raindrop | pick collection, add tags, save ([help](https://help.raindrop.io/mobile-app.md)); a "Save automatically" option exists ([changelog](https://help.raindrop.io/changelog/android.md)) | not checked | not checked | not checked | not checked | not checked |
| Readwise Reader | saves, then offers open, delete, tags, note, later, archive ([docs](https://docs.readwise.io/reader/docs/saving-content)) | not checked | not checked | not checked | not checked | from a browser it gets only the address, so paywalled pages parse badly (same page) |
| mymind | save, no folders, no questions ([maker](https://mymind.com/android-app)) | text highlights can be shared in (same) | not checked | not checked | not checked | screenshots shared in and their text read ([maker](https://mymind.com/your-screenshots-deserve-more)) |
| Obsidian | adds to a note; community add-ons pin target notes | not checked | not checked | "Open note" widget, 2026 ([changelog](https://obsidian.md/changelog/2026-09-02-mobile-v1.14.0/)) | not checked | people script their own capture to avoid opening the app ([forum](https://forum.obsidian.md/t/quick-way-to-add-or-append-notes-without-opening-obsidian-android-tutorial/57547)) |

Several links in one share, and a persistent "add" notification: not checked for any of these apps.

## 2. What people praise and what annoys them

Evidence is thin. No good source was found on duplicate saves, on undo after a swipe, or on which entry points are used most.

- Praised: a widget that ticks a habit or task without opening the app (TickTick); a widget that only opens the app is named as a fault (Habitify) (search summary of reviews, not read).
- Annoys: **lost text.** In Joplin the app's own back arrow threw a shared note away while system Back saved it ([forum](https://discourse.joplinapp.org/t/items-shared-to-android-not-saved/12321)).
- Annoys: **share that does nothing**, or opens a file chooser instead ([Obsidian forum](https://forum.obsidian.md/t/share-intent-sometimes-not-working/115670)).
- Annoys: **slow start** before one can type ([Obsidian forum](https://forum.obsidian.md/t/mobile-startup-reduce-the-time-until-the-user-can-write/57450)).
- Annoys: **the wrong place** chosen silently (sharing goes to the last-used vault, [forum](https://forum.obsidian.md/t/share-to-specific-vault-on-android/92591)).
- Annoys: **accidental swipes** that delete or complete ([Dynalist forum](https://talk.dynalist.io/t/too-easy-to-accidentally-delete-items-in-the-mobile-ios-app/5692)).
- Reading a save aloud is offered by Reader ([listing](https://apps.apple.com/app/readwise-reader/id1567599761)). Praise or complaints about it, and about remembering the scroll place: not checked.

## 3. What Android allows, with the traps

**Selected text** (`ACTION_PROCESS_TEXT`)
- An activity with this filter and `text/plain` shows in the text selection menu under the activity's label; `EXTRA_PROCESS_TEXT_READONLY` says whether the text can be edited ([Android blog](https://android-developers.googleblog.com/2015/10/in-app-translations-in-android.html)). To capture, read `EXTRA_PROCESS_TEXT` and return nothing.
- Trap: apps that draw their own menu may not list it. Which apps show it: not checked. Test on the phone's browser, PDF viewer and chat apps.

**Share sheet and direct targets** ([receiving](https://developer.android.com/training/sharing/receive), [direct share](https://developer.android.com/training/sharing/direct-share-targets))
- Add `application/pdf`, `text/*`, `audio/*`; avoid `*/*`. A screenshot share can carry a page address in `EXTRA_TEXT` beside the image: keep both.
- Trap: the grant on a `content://` file ends when the receiving task is finished ([doc](https://developer.android.com/training/secure-file-sharing/request-file)). Copy the bytes before the window closes; do not store the address for later.
- Trap: a second share while the window is open arrives in `onNewIntent` (or a new copy, by launch mode). Handle both, or one is lost.
- `EXTRA_SUBJECT`, `EXTRA_TITLE` and the referring app (`ShareCompat.IntentReader`, `getReferrer()`) are optional and can be missing or faked: use as hints only (not checked).
- Direct targets are dynamic shortcuts with a matching `share-target` category. They share the shortcut count limit and appear in the long-press menu too. Make them long-lived, never reuse an id. A tap must go straight to that place with no further question. Ranking is the system's.

**App shortcuts** ([doc](https://developer.android.com/develop/ui/views/launch/shortcuts/creating-shortcuts))
- Static (in XML) or dynamic. Most launchers show four. Ask `getMaxShortcutCountPerActivity`.
- Trap (not checked): static XML names the package, so a debug build with an id suffix gets dead shortcuts.

**Quick Settings tile** ([guide](https://developer.android.com/develop/ui/views/quicksettings-tiles), [reference](https://developer.android.com/reference/android/service/quicksettings/TileService))
- Trap: from API 34 use `startActivityAndCollapse(PendingIntent)`; the `Intent` form is deprecated. The new form does not exist on 33, so `minSdk 33` needs both branches.
- Locked phone: wrap in `unlockAndRun`. A dialog shown under the lock screen is invisible.
- `requestAddTileService` (API 33) asks the user to add it; after enough refusals the system stops asking. Label at most 18 characters.

**Widgets** (Glance or RemoteViews)
- No typing inside a widget: a tap opens a small activity (RemoteViews has no text field; known rule, not re-checked). Ticking and buttons work.
- Trap: targeting API 37, a widget update with too much bitmap memory throws ([Android 17](https://developer.android.com/about/versions/17/behavior-changes-17)). Use text and vector icons. Widget sizing: [doc](https://developer.android.com/develop/ui/views/appwidgets/layouts).

**Notes role** (`ACTION_CREATE_NOTE`, [doc](https://developer.android.com/develop/ui/views/touch-and-input/stylus-input/create-a-note-taking-app))
- One app holds it; the user chooses it through `RoleManager`, and no special permission is needed to ask. Needs `showWhenLocked` and `turnScreenOn`; full screen from the lock screen, a floating window otherwise.
- The page is written for large screens. Availability on this phone is not checked: call `isRoleAvailable`. From the lock screen do not show old notes without consent.

**Clipboard** ([Android 10](https://developer.android.com/about/versions/10/privacy/changes), [Android 12](https://developer.android.com/about/versions/12/behavior-changes-all), [copy and paste](https://developer.android.com/develop/ui/views/touch-and-input/copy-paste))
- Readable only while the app has focus; reading another app's text shows a system message. No background watching. A "paste" button is the honest way.
- Trap (not checked): in `onCreate` or `onResume` the window may not have focus yet, so the read returns nothing. Read on the tap.

**Notifications** ([overview](https://developer.android.com/develop/ui/compose/notifications), [building](https://developer.android.com/training/notify-user/build-notification))
- Up to three buttons, and a typed reply (`RemoteInput`). A button that opens a screen or replies may first require unlock. Do done and later in a receiver, not through an activity.

**Window, keyboard, back** ([Android 16](https://developer.android.com/about/versions/16/behavior-changes-16))
- Targeting 36+: no opting out of edge-to-edge, and predictive back is on; `onBackPressed` is not called. The small sheet must pad for keyboard and navigation bar, and save on Back, outside tap and swipe down alike.
- A translucent activity with its own empty task affinity and left out of recents keeps the main app from jumping forward (practice, not checked).

**Listening aloud** ([Android 17 audio](https://developer.android.com/about/versions/17/changes/bg-audio))
- Trap: targeting 37, audio with the screen off needs a foreground service started while the app is visible or by a user tap; otherwise it is silenced with no error. Media3 `MediaSessionService` is the advised route. Visible-screen reading is unaffected. How this treats `TextToSpeech`, whose sound comes from the speech engine: not checked.

## 4. Part C: small comforts across the app

Only what makes existing things quicker. Where no source is given, it is design judgement.

- **Widget:** worth showing: an add button, today's next three tasks with a tick, one line of the digest. Not stats.
- **From the notification:** task or timer: Done, Later (an hour, tomorrow). Digest: Listen, Later. A typed line becomes a note on that item.
- **Swipe:** right for done, left for later; never delete. The existing undo shows as a bar for a few seconds.
- **Select many:** long-press, then move, done, delete. Useful when clearing an inbox, rare otherwise.
- **Back to where I was:** keep scroll place, half-written text and last open item across a killed process.
- **Out as clean text:** Copy and Share on any note, list or digest, with no app markup.
- **Listen:** play the digest with pause and skip-item; start with screen-on only.
- **Dictation:** the keyboard's microphone already works in any text field. A "speak a note" shortcut that opens the box with voice started is the only extra; a recogniser of our own is not worth it.
- **Search from the launcher:** a "Find" shortcut into the one box. Putting notes into phone-wide search: not checked.
- **Haptics:** a light tick on done and saved. **Reach:** add, save and place chips at the bottom.
- **Reminder on a note:** "Tonight" and "Tomorrow" chips, using the existing alarms.
- **Templates and a text-size setting:** filing rules and system text size already cover most of it.

## 5. Ranking: use per effort

Effort: S is up to a day, M a few days, L a week or more. These are estimates.

| # | Feature | Use / effort | Why |
|---|---|---|---|
| 1 | Capture window never loses or doubles: saves on every exit, has Undo, keeps a draft, says "already saved" for the same link | high / S | Everything else rests on trusting one tap. |
| 2 | "Add to app" on selected text | high / S | It saves copy, switch and paste, and reuses the window. |
| 3 | Long-press shortcuts: note, task, speak, find | high / S | Four entry points for one XML file. |
| 4 | Done, Later and a typed line on notifications | high / S | The thing is dealt with without opening the app. |
| 5 | Back to where I was | high / S | It removes daily re-finding. |
| 6 | Quick Settings "Add" tile | high / S | Capture from any screen, including a locked one after unlock. |
| 7 | Take PDFs and text files; split several links into several saves | medium / S | It closes gaps where a share fails today. |
| 8 | Widget: add button and next tasks with tick | high / M | Seen all day, but it has sizes and refresh to get right. |
| 9 | Swipe done and later with Undo | medium / S | Fewer taps on the commonest list action. |
| 10 | Reminder chips in the window and on notes | medium / S | One tap turns a save into a nudge. |
| 11 | Copy and share out as clean text | medium / S | Small, and it makes notes usable elsewhere. |
| 12 | Listen to the digest, screen on | medium / M | Useful while busy with hands; screen-off playback costs much more. |
| 13 | Direct share targets for the top three places | low-medium / S | Saves one tap, and filing by rules already does most of it. |
| 14 | Select several at once | low-medium / M | Only for clear-outs. |

**Leave out**

- Notes role and lock-screen note: availability on a phone is unproven and it takes the system's note slot.
- Persistent "add" notification: the tile, widget and shortcuts do the same without permanent clutter.
- Floating bubble or overlay button: needs a broad permission and gets in the way.
- Watching the clipboard: Android forbids it in the background.
- Watching the screenshot folder: needs photo access; sharing a screenshot is one tap.
- Own speech recogniser and audio-file transcription: large work, the keyboard already dictates.
- Tags and long forms in the capture window: they bring back the taps it is meant to remove.
- Screen-off listening, for now: a service, media controls and the Android 17 rules.
- Lock-screen widgets: support on this phone is not checked.
- Templates, own text-size setting, heavy haptics: little use beyond what exists.
