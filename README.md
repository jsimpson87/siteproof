# Siteproof

**Offline job documentation and client reports for tradespeople.**

Siteproof lets a solo tradesperson or small crew record each job on site —
photos, voice notes, written notes and measurements — and turn it into a
professional PDF report for the client in under a minute. It works with no
signal, keeps client data on the phone, and is sold as a one-time Pro unlock
rather than a subscription.

> **Status: early development (v0.1.0, unreleased).** Jobs, clients, job
> photos, notes, measurements, voice notes, PDF client reports, backup and
> restore, Recently deleted, and Settings with a business profile on
> reports work (not yet checked on a real phone); Pro
> is still to come. See
> [ROADMAP.md](ROADMAP.md) for what is planned and what is done.

| Document | Purpose |
|---|---|
| [ROADMAP.md](ROADMAP.md) | Prioritised work items (P0–P3), status, acceptance criteria |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Stack, structure, database schema, design system |
| [TESTING.md](TESTING.md) | Test strategy, how to run tests, verification log |
| [SECURITY.md](SECURITY.md) | Data handling, permissions, signing, threat model |
| [CHANGELOG.md](CHANGELOG.md) | Release history |
| [PROJECT_HANDOFF.md](PROJECT_HANDOFF.md) | Current state for whoever continues the work |

## Requirements

- Android 8.0 (API 26) or newer on the phone.
- To build: JDK 17+ (Android Studio bundles one) and Android SDK Platform 37.2.

## Build and run on Windows

### Option A — Android Studio (recommended)

1. Install the latest stable **Android Studio** from developer.android.com/studio.
2. Clone the repository (GitHub Desktop, or in PowerShell:
   `git clone https://github.com/jsimpson87/siteproof.git`).
3. In Android Studio choose **File › Open** and select the `siteproof` folder.
   Accept any prompt to install the missing SDK platform (Android API 37.2).
4. Wait for "Gradle sync" to finish.
5. Connect your phone with USB debugging enabled
   (Settings › About phone › tap *Build number* 7 times, then
   Settings › System › Developer options › *USB debugging*), or create an
   emulator in **Device Manager**.
6. Select the **app** configuration and press **Run ▶**.

### Option B — Command line (PowerShell)

```powershell
cd siteproof
# Debug APK
.\gradlew.bat assembleDebug
# Unit tests and lint
.\gradlew.bat testDebugUnitTest lintDebug
# Install on a connected phone (needs Android SDK platform-tools on PATH)
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

The debug build installs as **app.siteproof.debug**, so it can sit next to a
release build on the same phone.

If Gradle cannot find the SDK, create `local.properties` in the project root
containing (with your user name):

```
sdk.dir=C\:\\Users\\YOUR_NAME\\AppData\\Local\\Android\\Sdk
```

## Downloading builds from GitHub

Every push to `main` and every pull request runs **Android CI**
(GitHub › Actions). Open a run and download the **siteproof-debug-apk**
artifact. Tagged releases (`v0.1.0` etc.) additionally produce a signed APK and
AAB attached to a **draft** GitHub release.

## Release signing

Release builds are signed only when all four values are provided — never
commit them:

| CI secret (GitHub › Settings › Secrets › Actions) | Local `keystore.properties` key |
|---|---|
| `SITEPROOF_KEYSTORE_BASE64` (the .jks file, base64-encoded) | `storeFile` (path to the .jks) |
| `SITEPROOF_KEYSTORE_PASSWORD` | `storePassword` |
| `SITEPROOF_KEY_ALIAS` | `keyAlias` |
| `SITEPROOF_KEY_PASSWORD` | `keyPassword` |

Create the upload key once (PowerShell, using the JDK bundled with Android
Studio):

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v `
  -keystore siteproof-upload.jks -alias siteproof-upload `
  -keyalg RSA -keysize 4096 -validity 10000
# Base64 for the GitHub secret:
[Convert]::ToBase64String([IO.File]::ReadAllBytes("siteproof-upload.jks")) | Set-Clipboard
```

Store the .jks and its passwords in a password manager **and** an offline
backup. Use Play App Signing so Google holds the app signing key and this file
is only the replaceable upload key. See [SECURITY.md](SECURITY.md).

## Releasing a version

1. Update `siteproof.versionName` in `gradle.properties` (`MAJOR.MINOR.PATCH`).
2. Move the `[Unreleased]` notes in `CHANGELOG.md` under the new version heading.
3. Commit, then tag: `git tag v0.2.0 && git push origin v0.2.0`.
4. CI builds, signs and verifies the APK/AAB and creates a **draft** release.
   Publishing it (and uploading to Play) is a manual, approved step.

## License

Proprietary. Copyright © 2026 the Siteproof owner. All rights reserved.
Third-party components are listed in ARCHITECTURE.md › Dependencies.
