# Testing

## Strategy

| Layer | Tool | Runs where | What it covers |
|---|---|---|---|
| Unit (JVM) | JUnit 4 | CI + local | Domain logic, mappers, validation (as features arrive) |
| Database | Room in-memory + Robolectric | CI + local | DAO queries, constraints, cascades, transactions |
| Migrations | Room `MigrationTestHelper` | CI + local | Every schema upgrade path (from schema v2 onward) |
| UI (JVM) | Compose UI test + Robolectric | CI + local | Screens render, themes, small screens, interactions |
| UI (device) | Compose UI test, instrumented | Emulator in CI (roadmap Q-1) | Camera, permissions, navigation on real Android |
| Lint | Android Lint | CI + local | Correctness, accessibility, security, API levels |
| Manual | Real phone checklist below | Product owner / developer | Camera, mic, billing, look and feel |

Rule: a feature is not reported as done because code exists. Each roadmap item
records whether it is *Implemented*, *Auto-tested*, or *Verified* on a device.

## Running tests

```powershell
# Windows (PowerShell); use ./gradlew on macOS/Linux
.\gradlew.bat testDebugUnitTest      # unit, database and JVM UI tests
.\gradlew.bat lintDebug              # lint; report in app\build\reports\
.\gradlew.bat assembleRelease        # proves R8 shrinking still works
```

Test reports: `app/build/reports/tests/testDebugUnitTest/index.html`.
CI uploads them as the **reports** artifact on every run.

## Current test inventory

| Test | Covers |
|---|---|
| `SiteproofDatabaseTest.activeJobs_areOrderedByMostRecentlyUpdated` | Job list ordering |
| `…softDelete_movesJobToRecentlyDeleted_andRestoreBringsItBack` | Soft delete, restore, purge query |
| `…permanentJobDelete_cascadesToEntriesAndMedia` | Cascade delete |
| `…permanentClientDelete_keepsJobsAndClearsClientLink` | SET NULL on client delete |
| `…entryForMissingJob_isRejectedByForeignKey` | Foreign keys enforced |
| `…insertWithMedia_isAtomic_whenAMediaRowFails` | Transaction rollback (no partial saves) |
| `…timeline_isOrderedByCaptureTime` | Timeline ordering |
| `…enums_areStoredByName` | Stable enum storage |
| `SchemaExportTest` (2 tests) | Schema history committed, migrations count matches |
| `JobInputTest` (5) | Title/address/notes normalising and validation limits |
| `TimeLabelsTest` (9) | "08:15" / Yesterday / weekday / date labels, local midnight, clock skew |
| `NavigationTest` (4) | Route encoding round-trip, malformed input, back stack never pops Jobs |
| `RoomJobRepositoryTest` (8) | Create/update/status/soft delete/restore against in-memory Room, fixed clock |
| `AddressSuggestionsTest` (6) | Matching, ranking, de-duplication, caps for address suggestions |
| `RoomJobRepositoryTest.recentAddresses_…` | Distinct, most-recent-first, skips deleted and blank |
| `ClientInputTest` (9) | Client name/phone/email/address/notes normalising and validation |
| `ClientSearchTest` (5) | Picker search: name, email, phone ignoring separators, every word must match |
| `RoomClientRepositoryTest` (6) | Create/update/not-found/deleted, A–Z ordering without deleted clients |
| `RoomJobRepositoryTest` client tests (3) | Job with client shows its name; change and remove client; deleted or unknown client refused |
| `SiteproofAppTest` client tests (3) | New client from the job editor is chosen and shown on the job; search and choose an existing client, then remove it; client name required |
| `MediaStorageTest` (7) | Path safety (no `..`, absolute or hidden paths), store with SHA-256 and no temp file left, never overwrite, EXIF-rotated size, non-images refused, decode sample size |
| `RoomPhotoRepositoryTest` (8) | Add photo (file + rows, camera file removed), job count and ordering, oldest-first, deleted job refused, non-image refused, database failure removes the stored file, delete removes rows and file, unknown photo |
| `JobTimelineTest` (6) | Days in local time, bursts within 5 minutes, input order, no burst across midnight; notes/measurements placed by time and splitting a burst; photo first at equal times (was `PhotoTimelineTest`) |
| `EntryInputTest` (5) | Note and measurement normalising (line breaks kept, spaces collapsed) and validation limits |
| `RoomEntryRepositoryTest` (7) | Add note/measurement (normalised, timed, job count and order), invalid input saves nothing, missing/deleted job refused, edit keeps timeline time, wrong kind or unknown id refused, delete, entries hidden while the job is deleted |
| `NotesAndMeasurementsTest` (8) | Dock shows Note/Photo/Measure; add note → timeline; add measurement → card; missing label refused; tap note → edit → saved; delete measurement after confirming; unsaved text asks before discarding; archived job shows notes without a dock |
| `TimeLabelsTest.dayAndTime_…` | "Added" time with the date when not today |
| `RoomVoiceRepositoryTest` (5) | Add voice note (file + rows with length, size, SHA-256; recorder file removed; job count and order), empty or zero-length refused and cleaned up, missing/deleted job refused, oldest first, delete removes rows and file |
| `DurationLabelsTest` (2) | "0:42", "1:05", "1:02:03"; spoken minutes/seconds rounding |
| `JobTimelineTest.voiceNotes_…` | Voice notes placed by time and splitting a photo burst |
| `NavigationTest` record route | Encoding, malformed route, recorder never restored after process death |
| `ReportBuilderTest` (6) | Report content: days in time order, job notes first, photos/times switches, client/address/"Completed", empty job, photo shapes |
| `ReportLayoutTest` (11) | Pages: header, footers "Page x of y", nothing in the footer, photos keep shape, headings never stranded, long notes split with no words lost, paragraphs, time column, measurement values right-aligned, empty report, A4 vs Letter |
| `ReportFileNameTest` (4) | Safe file names: punctuation dropped, other languages kept, fallback, length limit |
| `ReportGeneratorTest` (7) | Real fonts and text measuring (Robolectric), file written atomically, missing photo placeholder, failed write leaves nothing, day-old reports cleared, preview size and pixels, discard |
| `ClientReportTest` (9) | Report button → report screen with preview; photos/times switches remake it; no photos → switch disabled; share hands a FileProvider link to the chooser (and it reads back); save copies the PDF and says so; save failure; cancelled picker; failed report → Try again |
| `NavigationTest` report route | Encoding, malformed route |
| `BackupManagerTest` (24) | Backup → restore on an empty phone reproduces every row and file; archive order; export result and last-backup time; check changes nothing and counts what is new; restore only adds; restoring twice adds nothing; missing and damaged files reported; same orphan file reused; progress; refusals (not a zip, other zip, cut off, changed photo, changed data, extra file, unsafe paths, newer format/schema, broken references, wrong types, file in the way, file changed between check and restore rolls back, not enough space, unreadable); totals |
| `MediaStorageTest` stream store (2) | Storing from a stream matches storing a file; too long leaves nothing |
| `BusinessProfileTest` (6) | Business details trimming, length limits, email typo check, empty profile |
| `BusinessProfileRepositoryTest` (15) | DataStore save/clear/reload after restart, invalid details refused, logo PNG ≤600 px with shape and transparency, no enlarging, EXIF upright, replace deletes old file, non-picture / huge / unreadable refused keeping the old logo, remove, stray files cleaned, damaged settings file |
| `ReportBuilderTest` letterhead (3) | No profile → no letterhead; full letterhead lines and "Prepared by"; only filled-in lines |
| `ReportLayoutTest` letterhead (4) | Page 1 only, logo size, right-aligned text beside logo, title below; wide logo capped; no logo → full width; no letterhead → title at top |
| `ReportGeneratorTest` logo (1) | Logo pixels drawn; a missing logo leaves white, not a grey box |
| `ClientReportTest` logo (1) | Logo drawn on the report; removed through Settings → the reopened report leaves it off |
| `SettingsTest` (9) | Settings summaries and version; leads to Backup and Recently deleted; details saved and shown; email error; discard prompt; logo chosen/shown/removed; non-picture refused; cancelled picker; logo-only summary |
| `NavigationTest` settings routes | Encoding of `settings` and `business`, malformed variants |
| `BackupRestoreTest` (10) | Jobs → Backup and restore with totals; empty phone; Back up now saves with the dated name and records the time; failed write deletes the file; cancelled pickers; restore asks first then adds the job (shown in the list); cancel restores nothing; same backup again; not a backup (message in view, dismiss); cut-off backup refused |
| `NavigationTest` backup route | Encoding, malformed route |
| `RoomRecentlyDeletedRepositoryTest` (8) | Deleted jobs newest first with client and counts; restore keeps status; live/unknown refused; delete forever removes rows, files and the job's folders but not other jobs or clients; live jobs refused; delete all; purge keeps exactly 30 days, removes older; days-left rounding |
| `RecentlyDeletedTest` (7) | No link when nothing is deleted; delete from the job screen → link "1 job" → "removed in 30 days"; restore → message, back in the list, link gone; delete forever asks (cancel keeps it) then removes the job and its photo folder; delete all leaves live jobs; "removed tomorrow"/"in 27 days"; jobs over 30 days old removed when the screen opens |
| `NavigationTest` deleted route | Encoding, malformed route |
| `VoiceNotesTest` (11) | Dock has Voice; record → stop → card "Play voice note, 42 seconds"; cancel asks then discards; leaving the app saves; 10-minute limit saves and says so; microphone busy; no access → Open settings; play/pause; unplayable recording message; delete from options after confirming (file removed); archived job plays but cannot record |
| `PhotoCaptureTest` (9) | Photo button and empty timeline; take 2 photos (fake camera) → timeline; camera failure message; camera unavailable; no permission → Open settings; flash cycles; viewer opens and deletes (last delete closes it); "+N" burst card; archived job has no Photo button |
| `NavigationTest` camera/photo/entry routes | Encoding round-trip and malformed routes |
| `SiteproofAppTest` (8) | Empty state in light, dark and 320×480 dp; create job → detail → back to list; title required; pick an earlier address; *Use current location* fills the address (fake location service) and explains when location is off |

## Verification log

Newest first. Record what was actually executed — not what was intended.

| Date | Build | Check | Result |
|---|---|---|---|
| 2026-12-15 | S-1 CI run 49663942325 on `ad91cf3` | Android CI: build, unit + Robolectric tests, lint, release build | ✅ Pass — 60 actionable tasks, 60 executed (none from cache); debug APK uploaded as `siteproof-debug-apk` |
| 2026-12-15 | S-1 local (branch `claude/dazzling-mccarthy-zaiflm`) | `assembleDebug`, `testDebugUnitTest` (275 tests), `lintDebug`, `assembleRelease` | ✅ Pass — 39 new tests. Five deliberate breakages (old logo files kept; letterhead dropped; email check removed; footer not signed; missing logo drawn as a grey box) were each caught. Lint found three new warnings (unused string, `PluralsCandidate`, `UseKtx`), fixed; none added. Two existing backup tests changed only to reach Backup through Settings |
| 2026-12-15 | S-1 local | Screens rendered with Robolectric (411×891 dp) and a report page preview | ✅ Settings, Business profile with logo, letterhead on a Letter page |
| 2026-12-15 | D-1 CI run 49599109192 on `422de62` | Android CI: build, unit + Robolectric tests, lint, release build | ✅ Pass — 60 actionable tasks, 60 executed (none from cache); debug APK uploaded as `siteproof-debug-apk` |
| 2026-12-15 | D-1 local (branch `claude/dazzling-mccarthy-zaiflm`) | `assembleDebug`, `testDebugUnitTest` (236 tests), `lintDebug`, `assembleRelease` | ✅ Pass — 15 new tests. Three deliberate breakages (live jobs deletable forever; purge ignoring the 30 days; files left behind) were each caught. One new UI test was flaky (2 of 3 runs failed: it tapped the job menu before the job screen loaded); fixed, then 4 clean runs. Lint found one new warning (`ModifierParameter`), fixed; none added |
| 2026-12-15 | D-1 local | Screens rendered with Robolectric (light and dark, 411×891 dp) | ✅ Jobs list link, Recently deleted list (red when 2 days left), confirm dialog |
| 2026-12-15 | B-1 CI run 49588938249 on `98dd997` | Android CI: build, unit + Robolectric tests, lint, release build | ✅ Pass — 60 actionable tasks, 60 executed (none from cache); debug APK uploaded as `siteproof-debug-apk` |
| 2026-12-15 | B-1 local (branch `claude/dazzling-mccarthy-zaiflm`) | `assembleDebug`, `testDebugUnitTest` (221 tests), `lintDebug`, `assembleRelease` | ✅ Pass — 36 new tests. Four deliberate breakages (no file checksum compare; no clean-up of written files; overwriting rows already on the phone; no reference check) were each caught. Lint found one new warning (`UsableSpace`): free space now comes from StorageManager, which counts clearable cache; none added |
| 2026-12-15 | B-1 local | Backup screens rendered with Robolectric (light and dark, 411×891 dp) | ✅ Jobs header button, backup screen, confirm dialog, restored and refused messages. Fixed: the result appeared above the visible area after choosing a file (now scrolled into view) |
| 2026-12-12 | R-1 CI run 48973077134 on `245ef10` | Android CI: build, unit + Robolectric tests, lint, release build | ✅ Pass — 60 actionable tasks, 60 executed (none from cache); debug APK uploaded as `siteproof-debug-apk` |
| 2026-12-12 | R-1 local (branch `claude/dazzling-mccarthy-zaiflm`) | `assembleDebug`, `testDebugUnitTest` (185 tests), `lintDebug`, `assembleRelease` | ✅ Pass — 37 new tests. Two deliberate breakages (photos switch ignored; no room kept for a day heading) each made tests fail; the second first slipped through, so a new test was added that catches it. Lint found four new warnings — fixed; none added |
| 2026-12-12 | R-1 local | `aapt2` on the release APK | ✅ FileProvider `app.siteproof.files` not exported, read grants only; no new permissions (camera, location, microphone still optional) |
| 2026-12-12 | R-1 local | Report screen and PDF pages rendered with Robolectric (light and dark, 390×844 dp) | ✅ Preview, switches, buttons; PDF pages (header, photo rows, day headings, measurement, footer). Fixed: job notes indented as if timed; save button invisible in dark theme. The platform PDF writer itself is **not** exercised locally (native code) |
| 2026-12-12 | C-3 CI run 48921664282 on `0f6b4a3` | Android CI: build, unit + Robolectric tests, lint, release build | ✅ Pass — 60 actionable tasks, 60 executed (none from cache); debug APK uploaded as `siteproof-debug-apk` |
| 2026-12-12 | C-3 local (branch `claude/dazzling-mccarthy-zaiflm`) | `assembleDebug`, `testDebugUnitTest` (148 tests), `lintDebug`, `assembleRelease` | ✅ Pass — 20 new tests. Two deliberate breakages (no save when leaving the app; no 10-minute limit) each failed exactly their test. Lint found two new plural candidates — fixed; no new warnings |
| 2026-12-12 | C-3 local | `aapt2 dump badging` on the release APK | ✅ `RECORD_AUDIO` requested; `android.hardware.microphone` not required (camera and location still not required) |
| 2026-12-12 | C-3 local | Screens rendered with Robolectric (light and dark, 390×844 dp) | ✅ Voice card (idle and playing), four-button dock, recording screen. Fixed: play button invisible in dark theme (same colour as the card). Real MediaRecorder/MediaPlayer **not** exercised (fakes) |
| 2026-12-12 | C-2 CI run 48905414127 (`ea90a54`, workflow_dispatch) | `assembleDebug`, `testDebugUnitTest`, `lintDebug` | ✅ Pass — all 60 tasks executed (none from cache). Device check still needed |
| 2026-12-12 | C-2 local (branch `claude/dazzling-mccarthy-zaiflm`) | `assembleDebug`, `testDebugUnitTest` (128 tests), `lintDebug`, `assembleRelease` | ✅ Pass — 23 new tests. Two deliberate breakages (edit not saving the text; Note button doing nothing) made 4 tests fail, as they should. No new lint warnings (one found and fixed: length message made a plural) |
| 2026-12-12 | C-2 local | Screens rendered with Robolectric (light and dark, 390×844 dp) | ✅ Timeline with photo burst, note and measurement cards and the three-button dock match the mockup; new-measurement errors and edit-note screens look right |
| 2026-12-11 | C-1 CI run 48901132198 (`1ac2d8a`, workflow_dispatch) | `assembleDebug`, `testDebugUnitTest`, `lintDebug` | ✅ Pass — first run; all 60 tasks executed (none from cache). Device check still needed |
| 2026-12-11 | C-1 local (branch `claude/dazzling-mccarthy-zaiflm`) | `assembleDebug`, `testDebugUnitTest` (105 tests), `lintDebug`, `assembleRelease` | ✅ Pass — first time this repo's full suite ran in a dev container (Android SDK installed in the session). 28 new tests; two deliberately wrong expectations were checked to fail. No new lint warnings |
| 2026-12-11 | C-1 local | `aapt2 dump badging` on the release APK | ✅ `CAMERA` permission; `android.hardware.camera`, `.camera.any`, `.camera.autofocus` not required (first build showed `camera` as required — fixed) |
| 2026-12-11 | C-1 local | Screens rendered with Robolectric (light and dark, 390×844 dp) | ✅ Job timeline, camera, viewer look as intended. Fixed: 12-hour times ("10:05 AM") wrapped in the time column. Real CameraX preview **not** exercised (fake camera) |
| 2026-12-11 | J-2 CI run 48896876966 (`39062ee`) | `assembleDebug`, `testDebugUnitTest`, `lintDebug` | ✅ Pass — first run; compile, tests and lint executed (not from cache). Device check still needed |
| 2026-12-11 | J-2 local | Phone and email patterns checked with plain Java | ✅ Behave as the tests expect. Nothing else could run locally: this session has no network for the Android SDK or Gradle dependencies, so compile and tests rely on CI |
| 2026-12-05 | J-1a CI run 47559746539 (`653aa01`) | `assembleDebug`, `testDebugUnitTest`, `lintDebug` | ✅ Pass — first run |
| 2026-12-05 | J-1a local | `assembleDebug`, test compile; 24 pure-JVM tests via JUnit | ✅ Pass. Robolectric tests pending CI. `PlatformAddressLookup` (real GPS + Geocoder) has no automated test: device check needed |
| 2026-12-05 | J-1 CI run 47554698554 (`1de6558`) | `assembleDebug`, `testDebugUnitTest`, `lintDebug` on GitHub Actions | ✅ Pass — all 41 tests executed (not from cache), lint clean |
| 2026-12-05 | J-1 CI runs 1–2 | First runs on GitHub | ❌ → fixed: 2 lint errors (locale not observed), schema test read a non-runtime annotation, New job button had no spoken label (caught by UI tests) |
| 2026-12-05 | J-1 local | `assembleDebug`, `assembleRelease`, `bundleRelease` (R8) | ✅ Pass — release APK 1.6 MB (fonts + Room), AAB 3.9 MB |
| 2026-12-05 | J-1 local | `compileDebugUnitTestKotlin` | ✅ All test sources compile |
| 2026-12-05 | J-1 local | `JobInputTest`, `TimeLabelsTest`, `NavigationTest` run directly with JUnit (Gradle test task needs a Maven Central jar) | ✅ 18/18 pass |
| 2026-12-05 | J-1 local | Visual check of new screens | ⚠️ **Not done** — no emulator in the dev container |
| 2026-12-05 | 0.1.0 local | `assembleDebug` | ✅ Pass |
| 2026-12-05 | 0.1.0 local | `assembleRelease`, `bundleRelease` (R8) | ✅ Pass — APK 0.86 MB, AAB 2.1 MB |
| 2026-12-05 | 0.1.0 local | Signed release with throwaway key + `apksigner verify` | ✅ Pass (v2 signature) |
| 2026-12-05 | 0.1.0 local | `aapt2 dump badging` | ✅ app.siteproof, versionCode 100, target 36, no dangerous permissions |
| 2026-12-05 | 0.1.0 local | Exported schema v1 present with 5 tables | ✅ Pass |
| 2026-12-05 | 0.1.0 local | `compileDebugUnitTestKotlin` | ✅ Test sources compile |
| — | — | Launch on a real device | ⚠️ **Not verified** |

## Manual device checklist (run per release candidate)

- [ ] Fresh install launches; light and dark theme correct; no clipped text at
      largest font size.
- [ ] TalkBack reads every control with a meaningful label.
- [ ] Rotate, split-screen and (if available) foldable/tablet layouts.
- [ ] Upgrade install over the previous release keeps all jobs, photos, notes.
- [ ] Backup → uninstall → reinstall → restore reproduces all data.
- [ ] Airplane mode: every non-billing feature works.
- [ ] Permission denial (camera, microphone, location) is handled with a clear path forward.
- [ ] *Use current location*: outdoors with precise location; with approximate
      only (shows the check-the-address note); location switched off; airplane
      mode (lookup fails with a clear message).
- [ ] Low storage: capture fails gracefully without corrupting data.
- [ ] Camera (C-1): first tap on Photo asks for camera access; deny → dialog
      with Open settings; allow → preview fills the 3:4 frame; photos taken
      in portrait and landscape show upright on the timeline and in the
      viewer; flash off/auto/on works; another app holding the camera shows
      "The camera can't open"; photos survive closing and reopening the app.
- [ ] Notes and measurements (C-2): Note opens with the keyboard up; a long
      note (several paragraphs) saves and shows its first 8 lines on the
      timeline; Measure → Next moves to Value → Done saves; back with unsaved
      text asks to discard; edit and delete from the timeline; the new card
      scrolls into view; TalkBack reads "Add note", "Add measurement" and
      "Measurement, <label>: <value>".
- [ ] Voice notes (C-3): first tap on Voice asks for microphone access; deny →
      dialog with Open settings; allow → recording starts, the level meter
      moves with speech; Stop and save → card plays back clearly; play one
      note then another (first stops); incoming call during recording and
      during playback; Bluetooth headset; leave the app mid-recording (saved
      on return); 10-minute limit; delete removes the card; TalkBack labels.
- [ ] Client report (R-1): Report opens the preview; swipe pages; switches
      remake it; Share with client → Gmail/Outlook/WhatsApp attach the PDF;
      Save → Downloads and Drive; open the PDF in a viewer (text selectable,
      photos sharp and upright, no cut-off text); print one page; note the
      file size with 5 and with 20+ photos; Letter (US phone) vs A4; TalkBack
      reads the switches and buttons.
- [ ] Settings and business profile (S-1): gear on Jobs → Settings rows
      open the right screens; fill in every field, Save, reopen (kept after
      restarting the app); choose a logo from photos (camera JPEG taken
      sideways comes out upright; PNG with transparency); Change, Remove;
      make a report → letterhead and "Prepared by" footer, print it;
      Android 8–10 picker fallback; TalkBack; largest font size.
- [ ] Recently deleted (D-1): delete a job with photos and voice notes →
      link under the list → Restore (status kept) → delete again → Delete
      forever (check the photo count in storage settings drops); Delete all;
      set the phone's date 31 days ahead and reopen the app (gone); TalkBack.
- [ ] Backup and restore (B-1): Back up now → Downloads, Drive and a USB
      drive (OTG); the file opens as a zip on a computer; uninstall,
      reinstall, Choose backup file → confirm → every job, photo, note and
      voice note is back and plays; restore the same file again (nothing
      new); restore onto a second phone that has its own jobs (both kept);
      a backup with 300+ photos (time, progress, file size); a file that is
      not a backup; storage nearly full; TalkBack reads progress and results.
