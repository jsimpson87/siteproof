# Project handoff

Read this first when continuing Siteproof in a new conversation or with a new
developer. Keep it current: replace stale text rather than appending.

_Last updated: 2026-12-11_

## Roles

- **Product owner:** repository owner. Approves architecture changes,
  significant UI redesigns, destructive data changes, recurring costs, external
  services/hosting, scope expansion and production releases.
- **Engineering (AI assistant):** acts as senior engineer, architect, UI/UX,
  security, QA and DevOps. Builds one feature at a time, tests as it goes,
  never removes existing functionality, reports implemented vs tested vs
  verified separately, and explains how to run things on Windows.

## Product in one paragraph

Siteproof is an offline Android app for solo tradespeople and small crews to
document jobs on site (photos, voice notes, notes, measurements) and produce a
professional PDF client report in under a minute. Data stays on the phone.
Monetisation: free tier + one-time Pro unlock via Play Billing. AI features are
layered so the core works on every phone; Gemini Nano is a bonus on supported
flagships only. See ROADMAP.md › Product summary.

## Current state

- **Version:** 0.1.0 foundation, unreleased.
- **Works (builds):** debug, release and AAB; release signing verified with a
  throwaway key; v2 theme and fonts; database schema v1.
- **Repository:** private `jsimpson87/siteproof`, CI green on `main`.
- **J-1 Jobs — Auto-tested:** list with tabs and current-job card, job screen,
  editor, complete/reopen/archive/delete with Undo. All 41 tests and lint
  pass in CI; not yet checked on a real device.
- **J-2 Clients — Auto-tested** (CI green 2026-12-11), merged into `main`
  via PR #5 on 2026-12-15: client picker, search, create and edit from the
  job editor. Not yet checked on a real phone.
- **C-1 Photo capture — Auto-tested** (CI green 2026-12-11) on branch
  `claude/dazzling-mccarthy-zaiflm` (built on top of J-2): Photo button,
  CameraX camera screen, photos on the timeline, full-screen viewer, delete.
  105/105 tests, lint and release build pass locally and in CI; not yet
  checked on a real phone.
- **C-2 Notes and measurements — Auto-tested** (CI green 2026-12-12) on the
  same branch, on top of C-1: Note and Measure in the capture dock, note and
  measurement cards on the timeline, editor with edit and delete. 128/128
  tests, lint and release build pass locally and in CI; not yet checked on
  a real phone.
- **C-3 Voice notes — Auto-tested locally** (2026-12-12) on the same branch,
  on top of C-2: Voice in the capture dock, recording screen (MediaRecorder,
  AAC), voice cards with play/pause (MediaPlayer), delete. 148/148 tests,
  lint and release build pass locally and in CI (run 48921664282); not yet
  checked on a real phone. The card shows a progress bar instead of the mockup's waveform (see
  ROADMAP C-3).
- **R-1 PDF client report — Auto-tested locally** (2026-12-12) on the same
  branch: Report button on the job header, report screen with preview,
  options, share and save; PDF made with the platform PdfDocument. 185/185
  tests, lint and release build pass locally and in CI (run 48973077134). The real PDF file
  has not been produced yet (native code, not runnable in local tests):
  check it on a phone first. Business branding added by S-1.
- **B-1 Backup and restore — Auto-tested locally** (2026-12-15) on the same
  branch: Backup and restore screen from the Jobs header; zip backup with a
  checked manifest; restore checks everything first, only adds, and is
  all-or-nothing. 221 tests, lint and release build pass locally and in CI
  (run 49588938249). Not yet checked on a real phone. Owner to confirm the add-only
  restore rule (ROADMAP B-1).
- **D-1 Recently deleted — Auto-tested locally** (2026-12-15) on the same
  branch: link under the jobs list, screen with restore, delete forever and
  delete all; jobs and their files removed after 30 days. 236 tests, lint and
  release build pass locally and in CI (run 49599109192). Not yet checked on a real phone.
- **S-1 Settings and business profile — Auto-tested locally** (2026-12-15)
  on the same branch: Settings (gear on Jobs) with Business profile, Backup
  and restore, Recently deleted and version; business details and logo on
  every report. 275 tests, lint and release build pass locally and in CI
  (run 49663942325). New
  dependency: DataStore Preferences 1.3.0. Owner to confirm the logo stays
  free until M-1 (ROADMAP S-1). Profile not in backups yet.
- **Not started:** T-1 polish, M-1 onwards (see ROADMAP.md).

## Decisions made (with owner approval)

| Decision | Choice |
|---|---|
| Concept | Offline job documentation for trades; AI as an add-on, not the core |
| Audience | Small business / trades |
| Monetisation | Free + one-time Pro unlock |
| Repository | Dedicated private GitHub repo `siteproof` |
| Working name | Siteproof (trademark check pending, RB-2) |
| Application ID | `app.siteproof` (provisional, RB-1) |
| Min SDK | 26 (Android 8.0) |
| Outside services | 2026-12-12: owner approved using outside services wherever a feature needs one to work (ROADMAP K-3 network time, Y-1…Y-5). Not covered by this approval, so each still comes back to the owner: the account, billing and API keys (only the owner can create them), the monthly cost once known, and the privacy-policy and Play data-safety wording. The offline core stays free of any account or server. |
| UI design | Mockups v2 (premium) approved 2026-12-05, incl. Scan in capture dock and bundled Inter/Inter Tight |
| Address entry | 2026-12-05: step 1 free (current location via platform Geocoder + earlier addresses); step 2 Google Places autocomplete, using the owner's Google Cloud billing with a daily cap and a key restricted to the app |

Engineering decisions (routine): Room, Compose, manual DI, platform PDF
renderer, no cloud backup, brand colours instead of dynamic colour,
target 36 / compile 37.2.

## Awaiting the product owner

1. Release blockers RB-1 … RB-5 in ROADMAP.md (repository now created).
2. For J-1b (Google Places): create a Google Cloud project with billing, enable
   Places API (New), set a daily quota cap, and create an API key restricted to
   Places API and the app's package + signing certificate SHA-1. Store it as
   the GitHub secret `SITEPROOF_PLACES_API_KEY` (never in the repo).

## Next steps (in order)

1. Owner installs the debug APK (CI artifact) and checks J-1 on a phone.
2. Review Dependabot PRs #1–#4 (GitHub Actions major-version bumps).
3. Merge branch `claude/dazzling-mccarthy-zaiflm` into `main` (C-1 photo
   capture, C-2 notes and measurements, C-3 voice notes, R-1 PDF report,
   B-1 backup and restore, D-1 recently deleted, S-1 settings; J-2 is
   already in `main`); then T-1 timeline,
   M-1 Pro unlock, A-1/L-1/P-1 release prep.
4. Competitor-gap items (ROADMAP K-1…K-9, Y-1…Y-5) were proposed on
   2026-12-12; build the K items after the P0 list, one at a time. The Y items
   need owner decisions (servers, accounts, running costs) first.
5. V-1 feasibility spike (on-device speech recognition coverage) before
   promising voice-to-text.

## Environment notes for cloud development sessions

- A personal cloud environment **"siteproof"** allows `dl.google.com`
  (Android SDK + Google Maven) and `downloads.gradle.org` (Gradle wrapper).
- The Android SDK is not preinstalled: install command-line tools from
  dl.google.com, then `platform-tools`, `platforms;android-37.2`,
  `build-tools;37.0.0`, and write `sdk.dir` to `local.properties`.
- Maven Central (`repo.maven.apache.org`, and `repo1.maven.org` under load)
  rate-limits the cloud container (HTTP 429). Working fix (2026-12-11): a
  container-local Gradle init script, `~/.gradle/init.d/central-mirror.gradle.kts`,
  that points Maven Central repositories at Google's official mirror
  `https://maven-central.storage-download.googleapis.com/maven2/`. It is not
  part of the repo; do not change project repositories for this.
- KSP's incremental cache sometimes fails ("Number of loaded files in
  snapshots differs") after edits in the container: delete
  `app/build/kspCaches` and run Gradle with `-Pksp.incremental=false`.
- GitHub repository creation from the cloud session was refused (403); the
  owner creates repositories and attaches them to the session.

## Repository conventions

- `main` is the stable default branch; work happens on feature branches.
- Commit messages: imperative summary line, body explaining why.
- Every change updates ROADMAP.md status and TESTING.md verification log.
- Never commit secrets; see SECURITY.md.
