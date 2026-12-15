# Security and data handling

## Data Siteproof stores

| Data | Sensitivity | Where |
|---|---|---|
| Client names, phone, email, addresses | Personal data of third parties | Room database, app-private storage |
| Job photos and voice notes | May show homes, people, documents | App-private files (`filesDir/media`) |
| Business profile (name, phone, email, address, licence no., logo) | Low (the user's own business details) | DataStore file and `filesDir/media/branding/` (app-private); printed on client reports; not in backups yet |
| Pro purchase state | Low | Google Play (source of truth), cached locally |

Nothing leaves the device unless the user explicitly shares a report or exports
a backup, or taps **Use current location** in the job editor: the phone's
position then goes to the system Geocoder (run by Google on most phones) to
look up a street address. The position is used once and never stored; only the
address the user keeps is saved. There are **no accounts, analytics, ads, crash reporters or tracking
SDKs**. Adding any of these requires owner approval and a Data safety update.

## Protections

- **App sandbox + file-based encryption:** app-private storage is inaccessible
  to other apps and encrypted at rest by Android on supported devices.
  Full-database encryption (SQLCipher) is intentionally not used: it adds a
  native dependency and key-management risk for little gain over FBE. An app
  lock (X-1) and password-protected backups (X-2) are planned.
- **Cloud backup disabled** (`allowBackup=false`, data extraction rules exclude
  all domains from cloud backup). Device-to-device transfer to a new phone is
  allowed. The app's own backup/restore is the supported path.
- **Permissions:** each requested in context only when the user uses the
  feature.
  - `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` (J-1a): asked when the
    user taps *Use current location*. Approximate-only is accepted and flagged
    as such. Foreground only; never background location.
  - `CAMERA` (C-1): asked when the user first taps **Photo** on a job. If
    refused, the app explains and links to system settings; nothing else
    stops working. Camera hardware is declared optional.
  - `RECORD_AUDIO` (C-3): asked when the user first taps **Voice** on a job.
    If refused, the app explains and links to system settings. The microphone
    is only open while the recording screen is showing; leaving the app stops
    and saves the recording (no background recording, no foreground service).
    Microphone hardware is declared optional.
  - No `INTERNET`, storage or contacts permissions: photos are taken in-app,
    exports use the system file picker. Google Places (J-1b) will add
    `INTERNET` and send typed address text to Google; that needs a Data safety
    and privacy policy update.
- **Photos:** taken in-app with CameraX, which writes no GPS location into
  the file (it would only if the app asked). EXIF still holds the capture time
  and camera model. Stored paths are validated so a stored or restored path
  can never point outside `filesDir/media`. Deleting a photo removes its
  database rows first, then the file.
- **Voice notes:** recorded in-app to the app's cache folder, then moved into
  `filesDir/media/voice/` (same path checks as photos); the cache copy is
  always deleted. Playback stops when the user leaves the job or the app.
  Nothing is transcribed or sent anywhere (on-device transcription is V-1).
- **Report privacy:** photos are drawn into the PDF as pixels, so no EXIF
  data (location, camera, time) is carried into a report. The report shows
  what the user recorded: job title, client name and site address, notes and
  measurements; client phone and email are not included. Reports are made
  in the app's cache and leave the phone only when the user shares or saves
  one.
- **Backups (B-1):** imports are validated before anything is written: archive
  structure, manifest version, path traversal (`..`, absolute paths), file
  sizes, SHA-256 of every file, and schema compatibility; also duplicate
  ids, rows pointing at nothing and field types. Size limits (64 MB of JSON,
  2 GB per file, 500,000 entries) stop a hostile file exhausting memory.
  Restore is all-or-nothing and only adds rows; it never overwrites. Backup
  files are **not encrypted** (password protection is X-2); the backup
  screen says so. They leave the phone only where the user saves them.
- **Sharing:** files are shared via `FileProvider` content URIs with
  temporary read grants, never `file://` paths. The provider is not exported
  and exposes only `cacheDir/reports/` (R-1). Saving uses the system
  document picker, so the app needs no storage permission.
- **Release builds:** R8 shrinking/obfuscation; debuggable off; cleartext
  traffic is off by default on target 28+.

## Signing keys and secrets

- Never commit keystores, passwords, `keystore.properties`, service-account
  JSON or `local.properties`. `.gitignore` blocks the common forms.
- CI reads signing material only from GitHub Actions secrets, decodes the key
  into the runner's temp directory and deletes it after the job.
- Use **Play App Signing**: Google keeps the app signing key; the key in CI is
  an *upload key* that can be reset through Play Console if compromised.
- Keep an offline copy of the upload keystore and passwords (password manager
  plus encrypted offline backup).

## Supply chain

- Gradle wrapper pinned by SHA-256; `gradle/actions/setup-gradle` validates the
  wrapper jar in CI.
- Dependencies come only from Google Maven and Maven Central with repository
  content filtering.
- Dependabot proposes monthly updates for Gradle dependencies and Actions.
- **Known gap:** GitHub Actions are pinned to major-version tags (`@v4`,
  `@v5`), not commit SHAs. Pin to SHAs before the first public release.

## Google Play policy checklist (before release)

- [ ] Privacy policy URL (needs approved hosting, e.g. GitHub Pages).
- [ ] Data safety form: personal info (names, email, phone, address) and
      photos/audio stored on device only, not collected or shared.
- [ ] Target API meets Play's current requirement (36 now; 37 by Aug 2027).
- [ ] Permissions declared match features; no restricted permissions.
- [ ] Data safety form: location is used only on device / by the system
      geocoder and not collected by us (re-check when J-1b adds Places).
- [ ] Open-source licence notices in app (L-1).

## Reporting a vulnerability

Contact the repository owner privately through GitHub. Do not open a public
issue for security problems.
