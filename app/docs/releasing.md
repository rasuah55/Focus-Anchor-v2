# Releasing One

The app is signed only when you say so. Nothing in the repository holds a key, a password or a keystore file.

The app lies in the folder `app/` of the repository. Paths and commands below start there.

## Once: make your key (you run this, not the app)

Run `keytool` yourself, and keep the file outside the repository, for example in your user folder:

```
keytool -genkeypair -v -keystore C:\Users\<you>\oneapp\one-release.jks -alias one -keyalg RSA -keysize 4096 -validity 10000
```

Type the passwords yourself and store them in your password manager. Then make a properties file next to the key, also outside the repository, `C:\Users\<you>\oneapp\release.properties`:

```
storeFile=C:/Users/<you>/oneapp/one-release.jks
storePassword=<your store password>
keyAlias=one
keyPassword=<your key password>
```

Losing this key means existing installs can't be updated, so keep a second copy somewhere safe.

## Each release, on GitHub

Once: under **Settings → Secrets and variables → Actions** of the repository, add `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`one`) and `KEY_PASSWORD`. This puts the key file as text on the clipboard, in PowerShell:

```
[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\Users\<you>\oneapp\one-release.jks")) | Set-Clipboard
```

Then, each time: **Actions → Release → Run workflow**, on `main`. After some minutes `One.apk` lies under **Releases**; open it on the phone. The version number goes up by itself. GitHub never shows a secret again, so keep the key file and its password yourself.

## Each release, on this computer

Its number has to be higher than that of the last release on GitHub.

1. Make the version bigger: in `app/build.gradle.kts` (from the repository's top: `app/app/build.gradle.kts`) raise `versionCode` by 1 and set `versionName`.
2. Point the build at your key (once per terminal session, or set it in your Windows environment variables):
   PowerShell: `$env:ONEAPP_KEY = "C:\Users\<you>\oneapp\release.properties"`; Command Prompt: `set ONEAPP_KEY=C:\Users\<you>\oneapp\release.properties`
3. Build the signed release:
   `.\gradlew :app:assembleRelease` (Git Bash: `./gradlew`)
   The file is `app/build/outputs/apk/release/app-release.apk`. Without `ONEAPP_KEY` the build still runs, but the APK is unsigned.
4. Install it on your phone from the desktop: `adb install -r app-release.apk`, or copy the file to the phone, open it and tap **Update**.
5. Before you publish anything, check that no key ended up in git: `git ls-files` must not list `.jks`, `.keystore`, `.p12`, `keystore.properties` or `release.properties`.

## What an update does to your notes

Before the new version opens the database, it copies `one.db` (with its `-wal`, `-shm` and `-journal` files) to `files/before-update/`. If opening fails, the old files are put back and the app says so: "The update didn't work, so I've gone back. Nothing was lost."

## Never

- Commit a keystore, a `release.properties`, or a password.
- Share the key file or its passwords in a chat or a ticket.
