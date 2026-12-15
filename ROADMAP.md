# Siteproof roadmap

Last reconciled against the codebase: **2026-12-12** (through C-3; competitor-gap items K-1…K-9 and Y-1…Y-5 added the same day at the owner's request, iPhone excluded).

This file is the single source of truth for scope. Items are rewritten as they
change — obsolete text is removed, not appended to.

## Status vocabulary

| Status | Meaning |
|---|---|
| Not started | No code |
| In progress | Code partly written |
| Implemented | Code complete, not yet verified |
| Auto-tested | Automated tests written **and passing** |
| Verified | Auto-tested **and** manually checked on a real device |
| Done | Verified and shipped in a release |

Priorities: **P0** release blocker for v1.0 · **P1** major improvement ·
**P2** secondary enhancement · **P3** future opportunity.

## Product summary

- **Who:** solo tradespeople and small crews (1–3 people): electricians,
  plumbers, HVAC, builders, inspectors, property maintenance.
- **Problem:** proving what was done on site (for clients, disputes,
  warranties) is scattered across the camera roll, texts and paper. Existing
  tools (e.g. CompanyCam, roughly $63–79/month per user in 2026) are
  cloud-based team products priced beyond many solo operators.
- **Proposition:** capture everything about a job offline, produce a clean
  client report in under a minute, keep data on the device, pay once.
- **Business model:** free tier + one-time **Pro** unlock via Google Play
  Billing. No accounts, servers, ads or tracking in the core app. Since
  2026-12-12 the owner has approved outside services for the optional
  features that cannot work without one (Y-1…Y-5, K-3 network time); the
  core stays fully offline and usable with no account.
- **AI positioning:** features that run on every supported phone
  (document/receipt scanning, serial-plate OCR) come first; on-device
  speech-to-text where the device supports it; Gemini Nano summaries are a
  labelled bonus on the minority of devices that support them.

## Overview

| ID | Item | Pri | Status | Tests |
|---|---|---|---|---|
| F-1 | Project foundation & build pipeline | P0 | Implemented | Partial — see F-1 |
| F-2 | Database schema v1 | P0 | Implemented | Written, not yet run |
| J-1 | Jobs list, create/edit/complete/archive | P0 | Auto-tested — CI green 2026-12-05; not yet checked on a device | 31 |
| J-1a | Address entry: "Use current location" + earlier addresses | P1 | Auto-tested — CI green 2026-12-05 (run 47559746539); location not yet tried on a device | 10 |
| J-1b | Address type-ahead from Google Places (approved 2026-12-05) | P1 | Blocked — needs owner's Google Cloud project, billing + restricted API key | — |
| J-2 | Clients (create, pick, edit) | P0 | Auto-tested — CI green 2026-12-11 (run 48896876966); not yet checked on a device | 26 |
| C-1 | Photo capture (CameraX), photos on the job timeline, viewer, delete | P0 | Auto-tested — CI green 2026-12-11 (run 48901132198); not yet checked on a device | 28 |
| C-2 | Notes and measurements | P0 | Auto-tested — CI green 2026-12-12 (run 48905414127); not yet checked on a device | 23 |
| C-3 | Voice notes (record/playback) | P0 | Auto-tested 2026-12-12 (CI run 48921664282); not yet checked on a device | 20 |
| T-1 | Job timeline (notes, voice, measurements alongside photos) | P0 | Partly done: photos (C-1), notes and measurements (C-2) and voice notes (C-3) in time order by day | — |
| R-1 | PDF client report + share | P0 | Auto-tested 2026-12-12 (CI run 48973077134); PDF output not yet checked on a device | 37 |
| B-1 | Backup export / restore with validation | P0 | Auto-tested 2026-12-15 (CI run 49588938249); not yet checked on a phone | 36 |
| D-1 | Recently deleted (30-day recovery) | P0 | Auto-tested 2026-12-15 (CI run 49599109192); not yet checked on a phone | 15 |
| S-1 | Business profile & settings | P0 | Auto-tested 2026-12-15 (CI run 49663942325); not yet checked on a phone | 39 |
| M-1 | Pro unlock (Play Billing) | P0 | Not started | — |
| A-1 | Accessibility & large-screen pass | P0 | Not started | — |
| L-1 | Open-source licence notices screen | P0 | Not started | — |
| P-1 | Play Store readiness (listing, privacy policy, data safety) | P0 | Not started | — |
| V-1 | On-device voice-to-text | P1 | Not started — feasibility spike first | — |
| V-2 | Document / receipt / serial-plate scanning | P1 | Not started | — |
| V-3 | Materials list with totals | P1 | Not started | — |
| X-1 | App lock (biometric / device credential) | P1 | Not started | — |
| X-2 | Password-protected backups | P1 | Not started | — |
| Q-1 | Instrumented UI tests on emulator in CI | P1 | Not started | — |
| G-1 | Gemini Nano job summaries (supported devices) | P2 | Not started | — |
| G-2 | Time tracking per job | P2 | Not started | — |
| G-3 | Before/after photo pairs | P2 | Not started | — |
| G-4 | Report templates (checklists and forms are K-5) | P2 | Not started | — |
| G-5 | Raise targetSdk to 37 (before Play's Aug 2027 deadline) | P2 | Not started | — |
| Z-1 | _Moved to Y-3_ | — | — | — |
| Z-2 | Wear OS quick capture | P3 | Not started | — |
| K-1 | Photo markup: draw, arrows, text on a photo (original kept) | P1 | Proposed — not started | — |
| K-2 | Photo tags (room, trade, stage) and filtering | P1 | Proposed — needs schema change approval | — |
| K-3 | Stamped photos: date, time, address and GPS burned in (optional) | P1 | Proposed — network time source approved 2026-12-12 | — |
| K-4 | Floor-plan / site-plan pinning: drop pins on an imported plan, link photos | P2 | Proposed — not started | — |
| K-5 | Checklists and inspection forms with templates (absorbs G-4) | P1 | Proposed — needs schema change approval | — |
| K-6 | Client sign-off: signature on a report or form | P2 | Proposed — after R-1 / K-5 | — |
| K-7 | Quotes and invoices (offline, PDF, numbering, tax) | P1 | Proposed — needs schema change approval | — |
| K-8 | Job scheduling: date/time, calendar view, reminders | P1 | Proposed — needs schema change approval | — |
| K-9 | Data export: CSV and an accounting-friendly file (offline stand-in for integrations) | P2 | Proposed — not started | — |
| Y-1 | Cloud backup and sync to a second device | P2 | Services approved 2026-12-12 — needs design, owner's accounts/keys, cost check | — |
| Y-2 | Online share link / client gallery | P2 | Services approved 2026-12-12 — needs Y-1 foundation, hosting account, cost check | — |
| Y-3 | Team: shared jobs, assignments, comments, permissions (was Z-1) | P3 | Services approved 2026-12-12 — needs Y-1 first, then a design and a cost check | — |
| Y-4 | Accounting (QuickBooks, Xero) and payment integrations (was part of Z-3) | P3 | Services approved 2026-12-12 — needs K-7 first, developer accounts and keys | — |
| Y-5 | Web / desktop viewer | P3 | Not started — needs Y-1 or Y-3 | — |
| Z-3 | _Split: offline quotes and invoices are K-7; accounting and payment integrations are Y-4_ | — | — | — |
| Z-4 | Additional languages | P3 | Not started | — |

## Release blockers (must be resolved before the first Play upload)

| ID | Blocker | Owner |
|---|---|---|
| RB-1 | Confirm permanent application ID (currently `app.siteproof`; it can never change after the first Play upload) | Product owner |
| RB-2 | Confirm brand name after a trademark search (USPTO) and Play Store name check | Product owner |
| RB-3 | Create upload key, store it safely, add the four CI secrets | Product owner |
| RB-4 | Google Play developer account, identity verification, closed-testing requirement for new personal accounts | Product owner |
| RB-5 | Privacy policy URL (proposal: GitHub Pages, free — needs approval as external hosting) | Product owner |

## P0 detail

### F-1 Project foundation & build pipeline — Implemented

- **Requirements:** Kotlin + Compose project; brand theme (light/dark);
  versioning; debug/release builds; secure signing from env/keystore.properties;
  R8 shrinking; CI for build, unit tests, lint; tagged signed APK + AAB with a
  draft GitHub release.
- **Acceptance criteria:**
  - [x] `assembleDebug` succeeds (verified locally 2026-12-05).
  - [x] `assembleRelease` + `bundleRelease` succeed with R8 (verified locally).
  - [x] Release APK signs with provided key and passes `apksigner verify`
        (verified locally with a throwaway key, since deleted).
  - [ ] `testDebugUnitTest` and `lintDebug` pass — **not yet run**: Maven
        Central rate-limited the development container. Will be verified by
        the first CI run.
  - [ ] CI workflow green on GitHub — **not yet run** (repository not yet created).
  - [ ] App launches on a real device and shows the Jobs empty state in light
        and dark theme — **not yet verified**.
- **Outstanding:** CI actions are pinned to major-version tags, not commit
  SHAs (see SECURITY.md).
- **Release readiness:** Not releasable (no features).

### F-2 Database schema v1 — Implemented

- **Requirements:** Room database with client, job, entry, media, report
  tables; UUID keys; foreign keys; soft delete for jobs and clients; exported
  schema committed; no destructive migration fallback.
- **Acceptance criteria:**
  - [x] Schema exported to `app/schemas/.../1.json`.
  - [ ] DAO tests pass: ordering, soft delete/restore, cascade delete,
        client delete keeps jobs, FK enforcement, atomic entry+media insert,
        enum storage — **written, not yet run** (see F-1).
  - [ ] Schema-history guard test passes — written, not yet run.
- **Release readiness:** Ready for feature work once tests pass in CI.

### J-2 Clients — Auto-tested

- **Requirements:** a job can have one client (optional). From the job editor
  the user opens a client picker: search by name, phone or email; choose a
  client; create a new client (chosen straight away); edit an existing one.
  Client fields: name (required), phone, email, address, notes. Removing the
  client from a job leaves the client saved. No schema change (the `client`
  table and `job.client_id` existed since schema v1).
- **Acceptance criteria:**
  - [x] Name required; phone must be digits and separators with at least 3
        digits (extension allowed); email must look like name@domain.tld;
        length limits on every field.
  - [x] Saving a job with a deleted or unknown client is refused with a clear
        message instead of a database error.
  - [x] Client name and contact line show in the editor; the name shows on the
        job screen and in the jobs list (existing J-1 display).
  - [x] Unsaved client form asks before discarding; form and picker survive
        rotation (saved state).
  - [x] Unit, repository and UI tests pass in CI (run 48896876966, 2026-12-11).
  - [ ] Checked on a real phone, including TalkBack labels.
- **Not in J-2:** a separate Clients list screen, deleting clients (belongs
  with D-1 Recently deleted), calling or emailing a client from the job
  screen, contact-book import. Proposed for later, needs owner approval.

### C-1 Photo capture — Auto-tested

- **Requirements:** from an active or completed job, the copper **Photo**
  button in the capture dock (approved mockup v2) opens an in-app camera.
  Camera permission is asked for at that moment; if refused, the app explains
  and offers system settings. The camera takes several photos in a row
  (shutter, flash off/auto/on, latest-photo thumbnail, "N photos added").
  Each photo is stored in app-private storage with its size, SHA-256 and
  dimensions, and appears on the job's timeline grouped by day ("TODAY") and
  by burst (photos within 5 minutes share a card; 4+ show "+N"). Tapping a
  photo opens a full-screen viewer (swipe between photos, "2 of 7", time
  taken) with **Delete photo** after a confirmation. Archived jobs are read-only.
- **Acceptance criteria:**
  - [x] Photo stored and its timeline entry + media row saved together; if the
        database refuses, the stored file is removed (no orphan files).
  - [x] Not-an-image files, deleted jobs and failed shots are refused with a
        clear message; the camera's temporary file is always removed.
  - [x] Stored paths are checked so they can never point outside the media folder.
  - [x] Adding or deleting a photo updates the job's photo count and moves it
        to the top of the jobs list.
  - [x] No location is written into photos (CameraX adds it only on request).
  - [x] Camera optional on Play: `android.hardware.camera*` declared not required
        (checked with `aapt2 dump badging` on the release APK).
  - [x] Unit, repository and UI tests pass locally (fake camera in tests).
  - [x] CI green (run 48901132198, 2026-12-11).
  - [ ] Checked on a real phone: preview, rotation, flash, real permission
        prompt and denial, photo orientation, TalkBack labels, low storage.
- **Not in C-1 (proposed for later):** captions, pinch-to-zoom in the viewer,
  front camera, importing from the gallery, choosing which photos go in the
  report (`include_in_report` exists; see R-1), removing photo files when a
  job is permanently purged (with D-1). Photos are kept at full camera
  resolution; reports use scaled copies (R-1).

### C-2 Notes and measurements — Auto-tested

- **Requirements:** the capture dock (approved mockup v2) gains **Note** and
  **Measure** either side of the copper Photo button; Voice and Scan follow
  with C-3 and V-2. Note opens an editor with one large text box. Measure asks
  for *what you measured* ("Service drop clearance") and the *value* with its
  unit as typed ("3.2 m", "6' 2\""). Both are timed when saved and take their
  place on the job's timeline among the photos: a note is a text card, a
  measurement a card with the label on the left and the value large on the
  right, as in the mockup. A note or measurement added between photos splits
  their burst so the timeline reads in the order things happened. Tapping a
  card opens it for editing (its timeline time stays) or deleting (after a
  confirmation). Leaving with unsaved text asks first. Archived jobs show
  their notes but have no dock.
- **Acceptance criteria:**
  - [x] Text is trimmed (single-line fields also collapse spaces); empty
        notes, measurements without a label or value, and over-long text
        (note 4,000, label 80, value 40 characters) are refused with a reason.
  - [x] Saving, editing or deleting updates the job's "Notes & voice" count
        and moves it to the top of the jobs list.
  - [x] Adding to or editing an entry of a deleted job is refused with a
        clear message; nothing half-saved.
  - [x] The new card scrolls into view when you come back to the job.
  - [x] TalkBack: dock buttons read "Add note" / "Add measurement";
        a measurement card reads "Measurement, <label>: <value>".
  - [x] Unit, repository and UI tests pass locally (128 tests); lint adds no
        warnings.
  - [x] CI green (run 48905414127, 2026-12-12).
  - [ ] Checked on a real phone: keyboard (Next/Done), long notes, TalkBack,
        largest font size, dark theme.
- **Not in C-2 (proposed for later):** structured numbers and unit
  conversion (values are kept as typed), choosing a measurement unit from a
  list, editing the time of an entry, captions on photos, undo after delete
  (comes with D-1 Recently deleted), whether measurements should count under
  "Notes & voice" or get their own count in the header.

### C-3 Voice notes — Auto-tested

- **Requirements:** **Voice** joins the capture dock (approved mockup v2:
  Voice, Note, Photo, Measure; Scan follows with V-2). Microphone access is
  asked for at that moment; if refused, the app explains and offers system
  settings. A dark recording screen starts at once: RECORDING, a running
  time, a live sound-level meter and a large **Stop and save** button.
  Cancel (✕ or back) asks before discarding. Recordings stop and are saved at
  10 minutes, and when the user leaves the app (Android cuts background apps
  off the microphone). On the timeline a voice note is a card with play/pause,
  progress and its length, in time order with everything else. Only one
  plays at a time; playback stops when leaving the job or the app, and gives
  way to calls and other audio. Tapping the card shows its length and time
  with **Delete voice note** (after a confirmation). Archived jobs can play
  their voice notes but not record.
- **Acceptance criteria:**
  - [x] Recording stored (AAC .m4a, mono, 64 kbit/s: about 0.5 MB a minute)
        with its timeline entry and media row (length, size, SHA-256)
        together; empty or zero-length recordings are refused; the temporary
        file is always removed.
  - [x] Recording counts under "Notes & voice" and moves the job to the top.
  - [x] Microphone busy, job deleted while recording, and save failures each
        show a clear message.
  - [x] After process death the app never reopens the recorder (it would start
        recording without being asked).
  - [x] Camera and microphone both optional on Play (`aapt2 dump badging`).
  - [x] TalkBack: "Record voice note", "Play voice note, 1 minute 5 seconds",
        "Pause voice note", "Stop and save", "Cancel recording".
  - [x] Unit, repository and UI tests pass locally (148 tests, fake recorder
        and player); lint adds no warnings.
  - [x] CI green (run 48921664282, 60/60 tasks executed).
  - [ ] Checked on a real phone: real recording and playback quality, the
        level meter moving, permission prompt and denial, a phone call during
        recording and during playback, Bluetooth headset, 10-minute limit,
        leaving the app mid-recording, TalkBack.
- **Differs from the mockup:** the card shows a progress bar where the mockup
  draws a waveform. A true waveform needs the sound levels saved with each
  recording (a schema change) or decoding the audio; proposed for later, needs
  owner approval. The mockup's "Transcribed on this phone" text arrives with
  V-1.
- **Not in C-3 (proposed for later):** pause/resume while recording,
  recording in the background (needs a foreground service and notification),
  playback speed, seeking by dragging, captions/titles for voice notes, undo
  after delete (D-1).

### Competitor-gap items K-1 … K-9 and Y-1 … Y-5 (proposed 2026-12-12)

Added after comparing Siteproof with CompanyCam, Timemark, Jobber, Housecall
Pro, ServiceM8, Tradify, Raken and Fieldwire. iPhone is excluded by the
owner. Nothing here is built. Per the project rules each item gets its
requirements, a mockup (for UI) and approval when it starts; one feature at a
time, existing functionality kept.

**Recommended order:** finish the P0 items first (R-1 report, B-1 backup,
D-1, S-1, M-1, then release prep), because without a report and backup the
app cannot be shipped. Then K-3, K-1, K-5, K-7, K-8, K-2. These keep every
promise of the product (offline, no accounts, no servers). The K items marked
"schema change" each add tables; schema changes need owner approval and a
tested migration.

**K items (fit the current design: offline, no server)**

- **K-1 Photo markup.** Draw, arrows, text and shapes on a photo. The
  original is never altered; the markup is saved separately and both can be
  put in a report.
- **K-2 Tags and filters.** Free-text tags plus suggested ones (room, trade,
  stage); filter the timeline by tag, type and date. Needs a tags table.
- **K-3 Stamped photos.** Optional date, time, address and GPS stamped on the
  picture. Honest limit: a phone clock can be changed, so an on-device stamp
  is _tamper-evident at best_ (we already store a SHA-256 of every photo), not
  proof. Time that competitors call "verified" comes from a network time
  source. Approved 2026-12-12: a public network time server (for example
  Android's own `time.android.com`), which receives no job data. The app
  records whether a check was possible, and the stamp says so.
- **K-4 Floor-plan pinning.** Import a plan (image, later PDF), place pins,
  link each pin to photos and notes.
- **K-5 Checklists and forms.** Reusable templates (inspection, commissioning,
  handover), per-item pass/fail, notes and photos, shown in the report.
  Absorbs G-4.
- **K-6 Client sign-off.** Finger signature with name and time on a report or
  form.
- **K-7 Quotes and invoices.** Line items (reusing V-3 materials), tax,
  numbering, PDF to share. Payment is by whatever the tradesperson already
  uses; collecting card payments in the app is Y-4. This is where competitors
  earn most of their money, so it is the item most likely to change whether
  people choose the app.
- **K-8 Scheduling.** Job date and time, a calendar view, reminders.
  Notifications need a new permission (Android 13+).
- **K-9 Export.** CSV of jobs, materials and invoices, and a file accountants
  can import. This is the no-server substitute for Y-4.

**Y items (add optional services to a product that was "no accounts, no
servers")**

On 2026-12-12 the owner approved outside services wherever a feature needs
one to work. What that does and does not settle:

- Approved: choosing and integrating the service for each item; keeping the
  free offline core working with no account.
- Still comes back to the owner before it goes live: creating the accounts,
  billing and keys (only the owner can; keys go in GitHub secrets, never the
  repo); the expected monthly cost, once known, since some services bill by
  use; and the privacy policy and Play data-safety wording (RB-5), which must
  describe any data that leaves the phone.
- Each item is still built one at a time with its own requirements, mockup
  (for UI) and tests. Cheaper designs that avoid running our own server are
  preferred where they work, for example backup to the user's own Google
  Drive.

- **Y-1 Cloud backup and sync.** Free local backup (B-1) stays. Options: the
  user's own Google Drive, or our own service.
- **Y-2 Online share link.** Needs hosting. Without it, R-1 shares a PDF or
  zip through the Android share sheet.
- **Y-3 Team.** Accounts, a server, permissions, ongoing running costs and
  stronger data-protection duties. This turns Siteproof into a CompanyCam-
  style product and competes with them head-on.
- **Y-4 Integrations.** QuickBooks, Xero, card payments: external services,
  fees and compliance.
- **Y-5 Web viewer.** Only possible with Y-1 or Y-3.

### R-1 PDF client report — Auto-tested

- **Requirements:** a **Report** button on the job header (approved mockup
  v2; Edit stays beside it) opens the client report screen: a live preview of
  the PDF (swipe between pages), **Include photos** and **Show capture times**
  switches, **Share with client** (any app: email, messaging, Drive) and
  **Save PDF to this phone** (the system "Save to" picker, no storage
  permission). The PDF: "WORK REPORT", job title, client and site address,
  dates, a count of photos/notes/measurements, the job notes, then each day in
  time order with photos (never cropped, two per row), notes and
  measurements, and "Prepared <date> · Page x of y" on every page. A4, or US
  Letter in the US, Canada, Mexico and parts of Latin America and the
  Philippines. Words follow the phone's language.
- **Acceptance criteria:**
  - [x] Content in time order by day; job notes first; photos optional;
        times optional; empty job says so; completed jobs say "Completed".
  - [x] Pages: day headings never left at the foot of a page, nothing runs
        into the footer, long notes continue on the next page with no words
        lost, photos keep their shape.
  - [x] Photos placed as pixels only, so no location or other photo metadata
        goes into the PDF; missing photo files show "Photo unavailable"
        instead of failing.
  - [x] Shared through a FileProvider link (read-only, only to the chosen
        app); file named "<job title> - work report.pdf" with unsafe
        characters removed.
  - [x] Save, save failure, cancelled picker, a report that cannot be made
        (with Try again) all handled; buttons disabled while it is being made.
  - [x] Unit, generator and UI tests pass locally (185 tests); lint adds no
        warnings (four new ones found and fixed).
  - [x] CI green (run 48973077134, 60/60 tasks executed).
  - [ ] Checked on a real phone: the actual PDF (the platform PDF writer is
        native code and does not run in local tests: a stand-in draws the
        same pages into images), opened in a PDF viewer, printed, emailed;
        file size with 20+ photos; share sheet targets; save to Downloads and
        Drive; Letter vs A4; TalkBack.
- **Differs from the mockup:** business logo, name and licence number were
  added by S-1; no **Include voice transcripts**
  switch until V-1 exists (voice recordings are never in the PDF); the
  **Remove photo location** switch is replaced by a sentence, because the PDF
  never contains photo location data in the first place.
- **Known risks:** PDF file size is only known on a device. Photos are drawn
  at about 115 dpi; Android's PDF writer may compress them less well than a
  JPEG, so a report with many photos could be several MB. If so, the fix is
  to lower the resolution or move to a PDF library (owner approval needed for
  a new dependency).
- **Not in R-1 (proposed for later):** choosing individual photos/notes to
  leave out (`include_in_report` exists in the schema), a list of reports
  already sent (the `report` table exists; reports are cached for a day and
  remade on demand), business branding (S-1), client signature (K-6),
  templates (G-4/K-5), voice transcripts (V-1).

### B-1 Backup and restore — Auto-tested

- **Requirements:** a **Backup and restore** button on the Jobs screen (moved into Settings by S-1) opens
  a screen with **Back up now** (the system "Save to" picker; suggested name
  "Siteproof backup <date>.zip") and **Choose backup file** (the system file
  picker). It shows what is on the phone (jobs, clients, photos, voice notes,
  total size) and when the last backup was made. Backups are free (never
  Pro-gated) and need no account or storage permission.
- **Format:** one zip: `media/<path>` for every photo and voice note,
  `data.json` (every client, job, entry and media row, deleted ones too) and
  `manifest.json` (format version 1, database schema version, time, app
  version, size and SHA-256 of `data.json` and of every file). Generated PDF
  reports are not included; they can be made again.
- **Restore only adds** (decision taken in this change, to be confirmed by
  the owner): anything in the backup whose id is not on the phone is added
  with its files; nothing already on the phone is changed or removed, so
  restoring the same backup twice adds nothing. A job deleted on this phone
  after the backup was made comes back. The alternative, "replace
  everything", was not built because it destroys data.
- **Acceptance criteria:**
  - [x] Backup then restore on an empty phone reproduces every row and every
        file byte for byte (deleted jobs come back deleted).
  - [x] The whole file is checked before anything is written: not a zip or
        not a Siteproof backup; cut off; made by a newer app (format or
        schema); a file or `data.json` that fails its SHA-256; files the
        manifest does not list; paths that leave the media folder (`..`,
        absolute, hidden); duplicate ids; rows pointing at missing jobs,
        clients or entries; wrong field types; unknown status values.
        Each gives its own message, and nothing changes.
  - [x] All or nothing: files are written (temporary file, fsync, rename),
        then all rows go in one transaction; if anything fails, the files
        written so far are removed. Once started, a restore cannot be
        stopped half-way. Not enough free space is caught first (needs the
        files' size plus 50 MB, as Android's StorageManager counts it).
  - [x] A different file already at a backup file's path is a conflict and
        is left alone; the same file is reused.
  - [x] Photos or voice notes missing from the phone when backing up are
        counted and reported; their rows are still backed up. Files whose
        checksum no longer matches are backed up as they are and reported.
  - [x] Asks before restoring ("Made <date>. It adds 2 jobs, … N jobs
        already on this phone stay as they are."); a backup with nothing new
        says so. Progress shown for backing up, checking and restoring; the
        result stays on screen until dismissed and is scrolled into view.
  - [x] A failed backup deletes the half-written file.
  - [x] Unit and UI tests pass locally (36 new tests); four deliberate
        breakages (no file checksum compare, no clean-up, overwriting rows,
        no reference check) were each caught.
  - [x] CI green (run 49588938249, 60/60 tasks executed).
  - [ ] Checked on a real phone: back up to Downloads, Drive and a USB
        drive; uninstall, reinstall, restore; restore onto a second phone;
        a backup with hundreds of photos (time, size, progress); low storage;
        TalkBack.
- **Not in B-1 (later):** password-protected backups (X-2; until then the
  screen says backups are not password-protected); automatic or scheduled
  backups and a reminder when none was made recently; cloud backup (Y-1).
  Restoring a backup from an older database schema: there is only schema
  v1 so far; the first schema change must add a conversion in
  `BackupJson.readData` (there is a check that refuses unknown versions).

### D-1 Recently deleted — Auto-tested

- **Requirements:** a deleted job (job screen → Delete job, which already
  offered Undo) waits 30 days in **Recently deleted**, then is removed for
  good with its photos, notes, measurements and voice notes. A quiet
  "Recently deleted · N jobs" link appears under the jobs list only while
  something is there. The screen lists each job with its client, address,
  counts and "Deleted <when> · removed in N days" (red in the last 3 days),
  with **Restore** and **Delete forever**; **Delete all** when there are two
  or more. Deleting forever always asks first and says it cannot be undone.
- **Acceptance criteria:**
  - [x] Restore puts the job back with the status it had (active,
        completed or archived); live and unknown jobs are refused.
  - [x] Delete forever removes the job's rows (entries and media cascade)
        and then its files, including anything left in the job's own photo
        and voice folders; other jobs and clients are untouched; a job that
        is not in Recently deleted is refused (checked inside the
        transaction).
  - [x] Jobs deleted more than 30 days ago are removed when the app starts
        (in the background) and when the screen opens; exactly 30 days is
        kept.
  - [x] Confirm dialogs, cancel, messages after restore and delete.
  - [x] Unit and UI tests pass locally (15 new tests); three deliberate
        breakages (deleting live jobs, ignoring the 30 days, leaving files)
        were each caught. A test that tapped the job menu before the job
        screen had loaded failed 2 runs in 3; fixed and passed 4 runs in a
        row.
  - [x] CI green (run 49599109192, 60/60 tasks executed).
  - [ ] Checked on a real phone: delete, restore, delete forever (photos
        and voice files gone from storage), purge after changing the
        phone's date, TalkBack.
- **Not in D-1 (later):** deleting clients (there is no client delete yet;
  the schema supports it the same way); Undo for deleting a single photo,
  note, measurement or voice note (still a confirmed, permanent delete);
  showing Recently deleted somewhere other than under the jobs list (S-1
  Settings may also link to it).

### S-1 Business profile & settings — Auto-tested

- **Requirements:** a **Settings** button (sliders icon) replaces the Backup
  button in the Jobs header. Settings lists **Business profile** (shows the
  business name, or what it is for), **Backup and restore** (last backup
  date) and **Recently deleted** (how many jobs), and the app version. The
  Backup and Recently deleted screens are unchanged; the Recently deleted
  link under the jobs list stays. **Business profile** holds business name,
  phone, email, address and licence number (all optional, saved with
  **Save**, unsaved changes ask before leaving) and a logo chosen with the
  system photo picker (no permission; saved straight away; Change and
  Remove). Every client report then starts with a letterhead: logo on the
  left; name, address, phone · email and "Licence no. …" on the right; the
  footer reads "Prepared by <business>, <date>". With no profile the report
  is exactly as before.
- **Acceptance criteria:**
  - [x] Fields are trimmed; limits 80/40/120/200/60 characters; a mistyped
        email is pointed out; nothing is saved until every field passes.
  - [x] The logo is made upright (EXIF), shrunk to at most 600 px, stored
        as a PNG (transparency kept) under `media/branding/`; pictures over
        25 MB or that are not pictures are refused with a plain message and
        the old logo stays; replacing or removing deletes the old file
        (and anything left by an interrupted change).
  - [x] A damaged settings file reads as an empty profile instead of
        stopping the app.
  - [x] Letterhead on page 1 only, never overlapping the title; very wide
        logos are capped at 160 pt and keep their shape; a missing logo
        file is left out (no grey box).
  - [x] Unit, generator and UI tests pass locally (275 tests, 39 new); five
        deliberate breakages (old logos kept, letterhead dropped, email
        check removed, footer unsigned, missing logo drawn as a box) were
        each caught; lint adds no warnings (three found and fixed).
  - [x] CI green (run 49663942325, 60/60 tasks executed).
  - [ ] Checked on a real phone: photo picker on Android 8–15, a JPEG
        photo of a printed logo, a PNG with transparency, the PDF letterhead
        printed, TalkBack, large font size.
- **Decisions to confirm:** (1) the logo is **free for now**. The
  monetisation note below lists "own logo/branding on reports" as Pro; M-1
  will gate it if the owner keeps that, and should then say what happens to
  a logo already added. (2) The Backup button moved from the Jobs header
  into Settings (one more tap); the jobs-list Recently deleted link is kept.
- **Known gaps:** the business profile and logo are **not in backups**
  (B-1's format holds database rows and job media only); adding them needs a
  backup format version 2. Settings has no theme, units or paper-size
  choice yet (paper size still follows the phone's country).
- **New dependency:** Jetpack DataStore Preferences 1.3.0 (listed as the
  settings store in ARCHITECTURE.md since the start).

### J-1 … P-1

Requirements and acceptance criteria for each will be written here when the
item starts, after mockup approval for UI items. Key decisions already made:

- **Backup is free**, never Pro-gated (data safety must not be a paywall).
- **Free tier:** limited number of active jobs, standard report.
  **Pro:** unlimited jobs, own logo/branding on reports, scanning features,
  templates. Exact limits to be approved with the M-1 design.
- **Photos** are stored in app-private storage; location metadata is stripped
  from images placed in client reports by default.
