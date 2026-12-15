# Siteproof roadmap

Last reconciled against the codebase: **2026-12-05** (v0.1.0 foundation).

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
  Billing. No accounts, servers, ads or tracking.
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
| C-1 | Photo capture (CameraX) | P0 | Auto-tested — CI green 2026-12-15 (run 49604011031); camera not yet tried on a device | 27 |
| C-2 | Notes and measurements | P0 | Auto-tested — CI green 2026-12-15 (run 49618529003); not yet checked on a device | 21 |
| C-3 | Voice notes (record/playback) | P0 | Not started | — |
| T-1 | Job timeline | P0 | Not started | — |
| R-1 | PDF client report + share | P0 | Not started | — |
| B-1 | Backup export / restore with validation | P0 | Not started | — |
| D-1 | Recently deleted (30-day recovery) | P0 | Not started (schema ready) | — |
| S-1 | Business profile & settings | P0 | Not started | — |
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
| G-4 | Report templates | P2 | Not started | — |
| G-5 | Raise targetSdk to 37 (before Play's Aug 2027 deadline) | P2 | Not started | — |
| Z-1 | Team sync (requires a server — needs owner approval) | P3 | Not started | — |
| Z-2 | Wear OS quick capture | P3 | Not started | — |
| Z-3 | Invoicing integrations | P3 | Not started | — |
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

- **Requirements:** a capture bar on the job screen (approved mockup; Photo
  only for now) opens an in-app camera. Several shots per visit; each visit
  is one timeline entry. Flash auto/on/off. Photos stored upright, long side
  at most 3000 px, JPEG quality 88, no EXIF. Timeline groups entries by day
  with times; tapping a photo opens a full-screen viewer that swipes through
  the job's photos and can delete one (with confirmation, file removed too).
- **Acceptance criteria:**
  - [x] Camera permission asked on opening the camera; denial explained with
        *Allow camera* and *Open settings*; no camera → clear message.
  - [x] A photo taken just before leaving the camera is still saved.
  - [x] File written atomically before its database row; a failed database
        write removes the file. Size and SHA-256 recorded for backups.
  - [x] Photo counts on the Jobs list and job screen count photos.
  - [x] Unit, repository and UI tests pass in CI (run 49604011031, 2026-12-15).
  - [ ] Tried on a real phone: shutter speed, rotation in portrait and
        landscape, flash, low storage.
- **Not in C-1:** importing from the gallery, captions, include/exclude in
  the report, pinch-zoom in the viewer, orphan-file clean-up (with B-1/D-1),
  Voice/Note/Measure/Scan buttons (C-2, C-3, later items).

### C-2 Notes and measurements — Auto-tested

- **Requirements:** Note and Measure join Photo in the capture bar. A note is
  free text (≤ 4,000 characters). A measurement is a label ("Window width",
  ≤ 80) and the value as written ("1.2 m", ≤ 40), kept as text so any unit
  or format is recorded exactly. One-tap units replace a unit already typed;
  recent labels are offered as chips. Both show as timeline cards; tapping
  one edits it or deletes it (with confirmation). Editing keeps the item's
  time on the timeline.
- **Acceptance criteria:**
  - [x] Validation messages for empty note, missing label or value, limits.
  - [x] Discard prompt for unsaved changes; editors survive rotation.
  - [x] Adding to a job deleted meanwhile is refused; editing an item deleted
        meanwhile says so.
  - [x] Unit, repository and UI tests pass in CI (run 49618529003, 2026-12-15).
  - [ ] Checked on a real phone, including TalkBack on the capture bar.
- **Not in C-2:** numeric unit conversion, measurement photos/sketches,
  per-item include/exclude for the report (with R-1).

### J-1 … P-1

Requirements and acceptance criteria for each will be written here when the
item starts, after mockup approval for UI items. Key decisions already made:

- **Backup is free**, never Pro-gated (data safety must not be a paywall).
- **Free tier:** limited number of active jobs, standard report.
  **Pro:** unlimited jobs, own logo/branding on reports, scanning features,
  templates. Exact limits to be approved with the M-1 design.
- **Photos** are stored in app-private storage; location metadata is stripped
  from images placed in client reports by default.
