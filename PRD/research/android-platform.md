# Android platform facts (checked 22 Dec 2026)

App assumed: sideloaded, one user, minSdk 29, Samsung S23 plus other makers. "DAC" = developer.android.com. "AOSP" = read from the `main` branch source in this session; a maker's build may differ.

## 1. Release, SDK levels, behaviour changes

| Item | Fact |
|---|---|
| Newest stable | Android 17 = API 37 (June 2026). Minor releases 37.1 (QPR1) and 37.2 (QPR2, "now available") [versions](https://developer.android.com/about/versions/17), [QPR2](https://developer.android.com/about/versions/17/qpr2) |
| Next | Android 18 is in Beta [18](https://developer.android.com/about/versions/18) |
| Build tools | AGP 9.5.x is the newest stable on Google Maven (9.5.3); AGP 9.5 supports up to API 37 [AGP](https://developer.android.com/build/releases/gradle-plugin) |
| Play rule (does not bind sideloading) | New Play apps must target API 36+ [target SDK](https://developer.android.com/google/play/requirements/target-sdk) |

| From | Applies to | Change that matters |
|---|---|---|
| 35 | all apps | Force-stop cancels all the app's PendingIntents (alarms too) and disables its widgets; `BOOT_COMPLETED` arrives when the user next opens it; `ApplicationStartInfo.wasForceStopped()` |
| 35 | all apps | Network calls made outside a valid process lifecycle throw (`UnknownHostException`/IOException) [15 all](https://developer.android.com/about/versions/15/behavior-changes-all) |
| 35 | target 35 | `dataSync` and `mediaProcessing` FGS: 6 h per 24 h. `BOOT_COMPLETED` may not start `dataSync`, `camera`, `mediaPlayback`, `phoneCall`, `mediaProjection`, `microphone` FGS. `SYSTEM_ALERT_WINDOW` no longer allows a background FGS start unless an overlay is visible |
| 35 | target 35 | Edge-to-edge enforced (handle `WindowInsets`; M3 `Scaffold` does most). No changing global Do Not Disturb. Audio focus only if top app or running FGS. PendingIntent creators block background activity launch by default [15](https://developer.android.com/about/versions/15/behavior-changes-15) |
| 36 | all apps | Job runtime quota now applies in the active bucket, to jobs running beside an FGS, and to jobs started while visible (includes WorkManager). Intent-redirection hardening. Broadcast `priority` not honoured across processes [16 all](https://developer.android.com/about/versions/16/behavior-changes-all) |
| 36 | target 36 | Edge-to-edge opt-out (`windowOptOutEdgeToEdgeEnforcement`) disabled. Predictive back: migrate or opt out. Orientation/resize limits ignored at sw≥600dp. `scheduleAtFixedRate` runs at most one missed execution. Strict intent matching is opt-in (`android:intentMatchingFlags`) [16](https://developer.android.com/about/versions/16/behavior-changes-16) |
| 37 | all apps | Audio playback, focus and volume calls need a visible activity or a non-`shortService` FGS, else fail silently. Per-app memory limits by device RAM. Cleartext-traffic attribute being deprecated. From Android 18, `ACTION_SEND` no longer auto-grants URI permission: set `FLAG_GRANT_READ_URI_PERMISSION` when sharing out [17 all](https://developer.android.com/about/versions/17/behavior-changes-all) |
| 37 | target 37 | Background audio also needs a while-in-use FGS, **unless** the app holds exact-alarm permission and plays `USAGE_ALARM`. `ACCESS_LOCAL_NETWORK` runtime permission for LAN. Tighter background activity launch (IntentSender). Native libs loaded dynamically must be read-only; certificate transparency on; `static final` fields unmodifiable [17](https://developer.android.com/about/versions/17/behavior-changes-17), [audio](https://developer.android.com/about/versions/17/changes/bg-audio) |

**Use:** `compileSdk 37`, `targetSdk 37`, `minSdk 29`, AGP 9.5.x; design edge-to-edge from the start.

## 2. Background work (app exempted from battery optimisation)

Exemption: manifest `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, intent `Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` with `package:<id>` (API 23); check `PowerManager.isIgnoringBatteryOptimizations()`. An exempt app can use network and hold partial wake locks in Doze [doze](https://developer.android.com/training/monitoring-device-state/doze-standby), is exempt from standby-bucket restrictions [standby](https://developer.android.com/topic/performance/appstandby) (AOSP puts it in bucket `EXEMPTED`), and may start an FGS from the background [FGS start](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start).

### Alarms
| API | Level | In Doze |
|---|---|---|
| `setExactAndAllowWhileIdle` | 23 | Fires. Docs: max once per 9 min per app; limits table: 7 per hour. AOSP: apps on the user's power allowlist get `FLAG_ALLOW_WHILE_IDLE_UNRESTRICTED` (no rate limit) |
| `setAlarmClock` | 21 | Fires; system leaves Doze just before. Shows as the user's next alarm in system UI |
| `setExact`, `setWindow` | 19 | Deferred to maintenance window |

| Permission | Level | Default | Revocable |
|---|---|---|---|
| `SCHEDULE_EXACT_ALARM` | 31 | Denied on new installs on 14+ for apps targeting 33+ | Yes (user and system). Grant screen `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`; listen for `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` |
| `USE_EXACT_ALARM` | 33 | Granted at install | No. Play restricts it to alarm/calendar apps; no such check for sideloading |

Power-allowlisted apps may call exact alarms without either permission [exact](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms). Declare one anyway: the Android 17 audio waiver names the exact-alarm permission.

**Is an exact-alarm receiver allowed to start an FGS from background? Yes**, listed exemption: "Your app invokes an exact alarm to complete an action that the user requests". Battery-optimisation exemption is a second, independent exemption. While-in-use types (camera, mic, location) still cannot start this way.

### Foreground service types (manifest `android:foregroundServiceType`; `FOREGROUND_SERVICE` from API 28; per-type permission from API 34)
| Type | Limit | Notes |
|---|---|---|
| `dataSync` | 6 h total per 24 h (target 35+); then `Service.onTimeout(int,int)`, must `stopSelf()` within seconds or crash. Timer resets when user opens the app | Cannot start from `BOOT_COMPLETED` |
| `specialUse` (`FOREGROUND_SERVICE_SPECIAL_USE`, `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE">`) | None documented | Free text reason reviewed only by Play |
| `shortService` | About 3 min, then `onTimeout`, ANR if ignored; battery exemption does not lift it | No type permission |
| `systemExempted` | None documented | Allowed for holders of `SCHEDULE_EXACT_ALARM`/`USE_EXACT_ALARM` (continue an alarm in background) |
[types](https://developer.android.com/develop/background-work/services/fgs/service-types), [timeout](https://developer.android.com/develop/background-work/services/fgs/timeout)

### WorkManager / jobs
| Mechanism | Facts |
|---|---|
| Periodic worker | Minimum interval 15 min; one run is limited to about 10 min; inexact |
| Long-running (`setForeground()`) | Runs >10 min behind an FGS, but on 16+ still consumes job quota and can exhaust it; docs suggest starting an FGS directly [long](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running) |
| Expedited (`setExpedited(OutOfQuotaPolicy.…)`) | Quota per 24 h: active 30 min, working set 15, frequent 10, rare 10, restricted 5 [limits](https://developer.android.com/topic/performance/power/power-details) |
| Regular jobs (16+, non-exempt) | active 20 min/60 min; working 10 min/4 h; frequent 10 min/12 h; rare 10 min/24 h. Exempt bucket in AOSP: effectively no rolling quota; per-run cap stays |
| While charging | Quotas not enforced |
| UIDT job (`setUserInitiated(true)`, `RUN_USER_INITIATED_JOBS`, API 34) | Must be scheduled while the app is visible (or allowed condition); needs notification; not for a 05:00 start [UIDT](https://developer.android.com/develop/background-work/background-tasks/uidt) |

### Reboot
| Thing | After reboot |
|---|---|
| AlarmManager alarms | **Lost.** Re-register in a `BOOT_COMPLETED` receiver (`RECEIVE_BOOT_COMPLETED`; app must have been launched once) [alarms](https://developer.android.com/develop/background-work/services/alarms/schedule) |
| WorkManager work | Persists (own database) |
| Notifications, running services | Gone; re-post |
| Before first unlock | Only direct-boot-aware receivers (`LOCKED_BOOT_COMPLETED`) and device-protected storage work |
Also re-register on `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`. From `BOOT_COMPLETED` do not start the FGS types listed in section 1 (35); `specialUse` is not on the list.

**Use:** (a) 05:00: `setExactAndAllowWhileIdle` → receiver → `startForegroundService` directly, type `specialUse`, hold a `PARTIAL_WAKE_LOCK` with timeout, checkpoint each step, set the next day's alarm first thing; plus a WorkManager catch-up if the window was missed. (b) Feeds: `PeriodicWorkRequest` (e.g. 6 h, network constraint), each run under 10 min and resumable. (c) User timers/reminders: `setAlarmClock`; declare `USE_EXACT_ALARM` (and `SCHEDULE_EXACT_ALARM` with `maxSdkVersion="32"`), check `canScheduleExactAlarms()`, re-register from the database at boot.

## 3. Maker power management

### Samsung (official: [Application Management](https://developer.samsung.com/mobile/app-management.html))
| Fact | Detail |
|---|---|
| Sleeping | Apps unused for about **3 days** and hurting system health (e.g. battery). A bucket restriction: jobs, alarms and FGS are limited |
| Deep sleeping | Unused for **16 days** ("subject to change"). Runs only while opened; no notifications or updates |
| Never sleeping | User exception list. Path: Settings > Device care > Battery > Background usage limits |
| Also | Since One UI 6.0, FGS of apps targeting 14+ are guaranteed to work if they follow Android's FGS API rules |

Exact intent (documented):
```kotlin
Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY")
  .setPackage("com.samsung.android.lool")
  .putExtra("activity_type", 2) // 0 sleeping, 1 deep sleeping, 2 never sleeping
```
Fallback on `ActivityNotFoundException`/`SecurityException`: `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` (`package:<id>`), then `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`. Detect trouble with `ActivityManager.isBackgroundRestricted()` (28) and `UsageStatsManager.getAppStandbyBucket()` (28). No API to read the never-sleeping list was found (UNVERIFIED).

### Others ([dontkillmyapp.com](https://dontkillmyapp.com/), community, partly old; not re-tested on current firmware)
| Maker | What matters |
|---|---|
| Xiaomi (MIUI/HyperOS) | Turn on **Autostart** (`com.miui.securitycenter` / `com.miui.permcenter.autostart.AutoStartManagementActivity`, per [AutoStarter](https://github.com/judemanutd/AutoStarter), UNVERIFIED on HyperOS); battery "No restrictions"; lock app in Recents |
| OnePlus | Battery "Don't optimise"; allow auto-launch; lock in Recents; settings have been reported to revert after updates, so re-check at each app start |
| Pixel | Standard exemption is enough; make sure battery use is not "Restricted" |

**Use:** a "Phone setup" checklist screen: battery exemption, notifications, then maker-specific step with the intent above; re-check on every launch and show a "last background run" time so a silent kill is visible.

## 4. Timers and notifications

| Need | How |
|---|---|
| Countdown without updates | `setWhen(endWallClockMs).setUsesChronometer(true).setChronometerCountDown(true).setOngoing(true)` (API 24) |
| Live Update (API 36) | Permission `POST_PROMOTED_NOTIFICATIONS` (not runtime); `setRequestPromotedOngoing(true)`; ongoing; `contentTitle` set; style standard, BigText, Call, Progress (`ProgressStyle`, API 36) or Metric; no `RemoteViews`; not colorized; not group summary; channel not `IMPORTANCE_MIN` |
| Check promotion | `NotificationManager.canPostPromotedNotifications()`; settings `ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS` + `EXTRA_APP_PACKAGE` (handle `ActivityNotFoundException`); OEMs may add criteria. Countdown shows in the status chip [Live Update](https://developer.android.com/develop/ui/views/notifications/live-update) |
| Policy fit | A user-started running timer fits; upcoming reminders do not |
| Ringing channel | `IMPORTANCE_HIGH`, `setSound(uri, AudioAttributes(USAGE_ALARM, CONTENT_TYPE_SONIFICATION))`, vibration; channel importance/sound cannot be changed by code after creation [channels](https://developer.android.com/develop/ui/views/notifications/channels). `setCategory(CATEGORY_ALARM)` |
| Full-screen intent | `USE_FULL_SCREEN_INTENT`; enabled at install on 14+, Play revokes it for non-alarm/non-call apps (sideloading does not go through that). Check `canUseFullScreenIntent()` (34); settings `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` [FSI](https://source.android.com/docs/core/permissions/fsi-limits). While the phone is in use it shows only heads-up [time-sensitive](https://developer.android.com/develop/ui/views/notifications/time-sensitive) |
| Permission | `POST_NOTIFICATIONS` runtime (33) |

Samsung: One UI 8 shows Android 16 Live Updates in the Now Bar (press reports, UNVERIFIED on developer.samsung.com and on the S23).

**Use:** running timer = ongoing chronometer notification, request promotion on 36+. Finish = `setAlarmClock` → receiver → FGS (`systemExempted`) looping sound with `USAGE_ALARM`, notification with full-screen intent and Stop/Snooze actions.

## 5. Share target

| Point | Fact |
|---|---|
| Filters | Exported activity with `ACTION_SEND` + `text/plain`, `ACTION_SEND` + `image/*`, `ACTION_SEND_MULTIPLE` + `image/*`, each with `CATEGORY_DEFAULT` [receive](https://developer.android.com/training/sharing/receive) |
| Read extras | `EXTRA_TEXT`; `IntentCompat.getParcelableExtra` / `getParcelableArrayListExtra(EXTRA_STREAM, Uri::class.java)` |
| Silent save | Separate activity, translucent theme, `excludeFromRecents="true"`, `taskAffinity=""`, `finish()` after saving. Do **not** use `Theme.NoDisplay` if any async work happens (it requires finishing before resume) |
| URI grant | Temporary: ends when the receiving task stack finishes [share](https://developer.android.com/training/secure-file-sharing/share-file). Copy bytes into app storage **before** `finish()`; never pass the incoming URI to a worker |
| Safety | Stream with `ContentResolver.openInputStream` on `Dispatchers.IO`; accept only `content://`; own file names (never the sender's path); cap size; check MIME and decode bounds first; treat text as untrusted |
| After finish | Process becomes cached and can be frozen or killed at any time [lifecycle](https://developer.android.com/guide/components/activities/process-lifecycle). Enqueue WorkManager before finishing; do OCR/summaries there |

**Use:** dedicated `ShareActivity`: write file + database row, enqueue worker, toast "Saved", finish.

## 6. Backup folder that survives uninstall

| Method | Files survive uninstall | Access after reinstall | Cost |
|---|---|---|---|
| SAF tree (`ACTION_OPEN_DOCUMENT_TREE` + `takePersistableUriPermission`, API 21) | Yes | Grant is gone (AOSP clears app grants; inferred). User picks the same folder once → full read/write of old files too | No permission. Cannot pick storage root or `Download/` root (30+) but a subfolder or `Documents/…` works. Grant survives reboot; lost if folder moved/deleted [SAF](https://developer.android.com/training/data-storage/shared/documents-files) |
| MediaStore `Downloads`/`Documents` (29) | Yes | New install does not own the old files; `READ_EXTERNAL_STORAGE` restores only media files; non-media backups need the SAF picker anyway [media](https://developer.android.com/training/data-storage/shared/media) | No permission to write |
| `MANAGE_EXTERNAL_STORAGE` (30) | Yes | Re-grant in settings (`ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION`, check `Environment.isExternalStorageManager()`) → all shared files | Broad access; API 29 needs `requestLegacyExternalStorage` [all files](https://developer.android.com/training/data-storage/manage-all-files) |

**Use:** SAF tree on a user-made folder such as `Documents/<AppName>Backup`; offer "Restore: pick your backup folder" on first run.

## 7. API keys and backup exclusion

| Point | Fact |
|---|---|
| `androidx.security:security-crypto` | All APIs deprecated; 1.1.0 (30 Jul 2025) is the last release [notes](https://developer.android.com/jetpack/androidx/releases/security), [crypto](https://developer.android.com/privacy-and-security/cryptography) |
| Replacement | `KeyGenerator("AES","AndroidKeyStore")` with `KeyGenParameterSpec` (GCM, no padding, 256); `Cipher "AES/GCM/NoPadding"`; store IV + ciphertext in app-private file. Key is non-exportable; StrongBox optional (28) [Keystore](https://developer.android.com/privacy-and-security/keystore). (Tink 1.24.0 is an alternative) |
| Exclusion | `getNoBackupFilesDir()` is always excluded. Android 12+: `android:dataExtractionRules="@xml/…"` with `<cloud-backup>` and `<device-transfer>`; ≤11: `android:fullBackupContent`. `allowBackup="false"` does not stop device-to-device transfer on some makers [autobackup](https://developer.android.com/identity/data/autobackup) |
| Reinstall | Keystore keys are removed with the app: keys must be typed again (not put in the SAF backup unless encrypted under a user passphrase) |

**Use:** Keystore AES-GCM, ciphertext in `noBackupFilesDir`, plus explicit exclusion rules; on decrypt failure ask for the key again.

## 8. ML Kit Text Recognition v2

| Point | Bundled | Play services |
|---|---|---|
| Latin | `com.google.mlkit:text-recognition:16.0.1` | `com.google.android.gms:play-services-mlkit-text-recognition` (docs show 19.0.2) |
| Devanagari | `com.google.mlkit:text-recognition-devanagari:16.0.1` | `…-text-recognition-devanagari` (docs show 16.0.2) |
| Size | about 4 MB per script per ABI | about 260 KB per script |
| Model | in APK, works at once | downloaded; requests before download return nothing |

- Scripts: Latin, Devanagari, Chinese, Japanese, Korean; API 21+ [Android](https://developers.google.com/ml-kit/vision/text-recognition/v2/android).
- On-device: input and results are processed on the phone and not sent to Google [terms](https://developers.google.com/ml-kit/terms).
- **Metrics: yes.** ML Kit sends performance and usage metrics and may contact Google for fixes/models. Collected: device and app info, per-installation identifiers, latency, API configuration, input/output size, event types, error codes [terms](https://developers.google.com/ml-kit/terms), [disclosure](https://developers.google.com/ml-kit/android-data-disclosure). No documented opt-out found.

**Use:** bundled Latin + Devanagari, ship `arm64-v8a` only (about +8 MB); tell the user in settings that ML Kit sends usage metrics (never the image or text).

## 9. Installing outside Play

### Developer verification ([overview](https://developer.android.com/developer-verification), [guide](https://developer.android.com/developer-verification/guides), [FAQ](https://developer.android.com/developer-verification/guides/faq), [limited](https://developer.android.com/developer-verification/guides/limited-distribution))
| Point | Fact |
|---|---|
| 30 Sep 2026 | Enforced in Brazil, Indonesia, Singapore, Thailand (initial phase, participating stores per FAQ; limited-distribution page says any unregistered package is not installable there) |
| India | Not in the first four. "2027 and beyond" global rollout; **no India date published** |
| ADB | `adb install` needs no verification or registration; no 24 h wait |
| Limited distribution account | Free; up to **50** authorised devices; needs Google account with 2-Step Verification, Google payments profile (legal name and address), contact email; no government ID; register package names; devices authorise by QR/link |
| Advanced flow (unregistered apps) | Developer mode, restart and re-authenticate, one-time 24 h wait, biometric/PIN; then allow for 7 days or indefinitely. Updates of unregistered apps need it too (or ADB) |

### Restricted settings (Enhanced Confirmation, AOSP [source](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/service/java/com/android/ecm/EnhancedConfirmationService.java))
- Guarded: apps whose package source is a local or downloaded file (or installed by an untrusted installer where the maker lists trusted ones). AOSP's trusted list is empty.
- Blocked: SMS permissions (send, receive, read, MMS, WAP push, cell broadcast), device admin, accessibility service, notification listener, overlay (`SYSTEM_ALERT_WINDOW`), usage access (and loader usage stats), default dialer and SMS roles; installing apps during an unknown call (newer builds).
- **Not** blocked: notifications, exact alarm, battery exemption, full-screen intent, SAF, all-files access.
- Unlock: App info > ⋮ > "Allow restricted settings" [help](https://support.google.com/android/answer/12623953). `adb install` leaves package source unspecified, so by this code it is not guarded (inferred).

### Samsung Auto Blocker
Blocks installs from unauthorised sources **and commands by USB cable**; on by default on devices released with One UI 6.1.1+; upgraded phones keep their setting. Settings > Security and privacy > Auto Blocker [Samsung](https://www.samsung.com/us/support/answer/ANS10003636/).

**Use:** install and update by `adb install -r` from the Windows PC (turn Auto Blocker off if it blocks USB or APK files); keep the same signing key and package name; before 2027 decide on a limited-distribution account (only the user can sign up); use none of the restricted permissions.

## 10. Testing without owning the phones

| Service | Free allowance |
|---|---|
| Samsung Remote Test Lab | 20 credits per day; 1 credit = 15 min (5 h/day of credits); minimum booking 30 min; page also states max 10 h/day (40 credits). Samsung account needed. ADB via Remote Debug Bridge [about](https://developer.samsung.com/remotetestlab/docs/1/about-remote-test-lab), [RDB](https://developer.samsung.com/remotetestlab/docs/70/tests-on-devices) |
| Firebase Test Lab (Spark) | 10 virtual + 5 physical test runs per day. Blaze: 60 virtual + 30 physical minutes free per day, then $1 / $5 per device-hour [pricing](https://firebase.google.com/docs/test-lab/usage-quotas-pricing) |

| Robolectric on Windows | Fact |
|---|---|
| Native SQLite and native graphics | Windows x86_64 supported since **4.12** (29 Mar 2024) [4.12](https://github.com/robolectric/robolectric/releases/tag/robolectric-4.12) |
| Native SQLite default on Windows | since 4.15; graphics still opt-in with `@GraphicsMode(GraphicsMode.Mode.NATIVE)` |
| Current | 4.18 stable (13 Nov 2026), SDK 37 supported since 4.17; SDK 36+ tests need JDK 21; add the `--add-opens` JVM args [start](https://robolectric.org/getting-started/) |
| Caveat | In 4.15, native graphics tests were disabled on Windows for SDK 35 in the project's CI (PR 9757); current state not checked |

**Use:** Robolectric 4.18 on JDK 21 for logic, Room and screenshot tests on the PC (pin `@Config(sdk=…)`, try SDK 36); Samsung RTL for S23/One UI behaviour; Firebase virtual devices for API 29. Neither cloud service can prove multi-day sleeping behaviour: test that on the user's phone.

## Sources
- DAC: versions/15, 16, 17, 18 behaviour pages; background-work (FGS, alarms, UIDT, WorkManager); Doze, standby buckets, power limits; notifications; sharing; storage; backup; Keystore; developer-verification; AGP notes (links inline)
- AOSP `frameworks/base` (AlarmManagerService, QuotaController, AppStandbyController, UriGrantsManagerService, `data/etc/enhanced-confirmation.xml`) https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/
- https://source.android.com/docs/core/permissions/fsi-limits
- https://developer.samsung.com/mobile/app-management.html
- https://developers.google.com/ml-kit/vision/text-recognition/v2/android
- https://firebase.google.com/docs/test-lab/usage-quotas-pricing
- https://github.com/robolectric/robolectric/releases
- https://dontkillmyapp.com/

## Not settled
- Date developer verification reaches India; exact behaviour of the limited account there.
- AOSP allowlist exemptions (alarm rate limit, job quota) are not promised in public docs and Samsung may differ; needs an on-device overnight test on the S23 (screen off, unplugged, several nights).
- Whether Samsung "Never sleeping" state can be read by the app; whether a battery-exempt app can still be put to sleep.
- Now Bar / Live Update behaviour on the S23's One UI version.
- Whether the Android 17 alarm-audio waiver is met by battery exemption without a declared exact-alarm permission (declare `USE_EXACT_ALARM` to avoid the question).
- Whether the Devanagari recognizer alone also reads mixed Latin text well enough to drop the Latin model.
- Xiaomi/OnePlus settings on current firmware.
