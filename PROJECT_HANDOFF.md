# Project handoff

Read this first when continuing Siteproof in a new conversation or with a new
developer. Keep it current: replace stale text rather than appending.

_Last updated: 2026-12-05_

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
- **J-1 Jobs — Implemented:** list with tabs and current-job card, job screen,
  editor, complete/reopen/archive/delete with Undo. 18 pure-JVM tests pass
  locally; 23 Robolectric tests (repository, database, UI) and lint have not
  run yet; nothing has been seen on a device or emulator.
- **Not started:** everything after J-1 (see ROADMAP.md).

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
| UI design | Mockups v2 (premium) approved 2026-12-05, incl. Scan in capture dock and bundled Inter/Inter Tight |

Engineering decisions (routine): Room, Compose, manual DI, platform PDF
renderer, no cloud backup, brand colours instead of dynamic colour,
target 36 / compile 37.2.

## Awaiting the product owner

1. Release blockers RB-1 … RB-5 in ROADMAP.md (repository creation first).

## Next steps (in order)

1. First CI run on GitHub → confirm all tests and lint pass; fix at root cause.
2. Owner installs the debug APK (CI artifact) and checks J-1 on a phone.
3. J-2 Clients, then C-1 photo capture, C-2 notes, C-3 voice, T-1 timeline,
   R-1 PDF report, B-1 backup/restore, D-1 recently deleted, S-1 settings,
   M-1 Pro unlock, A-1/L-1/P-1 release prep.
4. V-1 feasibility spike (on-device speech recognition coverage) before
   promising voice-to-text.

## Environment notes for cloud development sessions

- A personal cloud environment **"siteproof"** allows `dl.google.com`
  (Android SDK + Google Maven) and `downloads.gradle.org` (Gradle wrapper).
- The Android SDK is not preinstalled: install command-line tools from
  dl.google.com, then `platform-tools`, `platforms;android-37.2`,
  `build-tools;37.0.0`, and write `sdk.dir` to `local.properties`.
- Maven Central rate-limited the cloud container on 2026-12-05 (HTTP 429,
  `retry-after` ≈ 3.6 h), which blocked Robolectric's native runtime jar.
  Retry later or rely on CI; do not change project repositories to work
  around it.
- GitHub repository creation from the cloud session was refused (403); the
  owner creates repositories and attaches them to the session.

## Repository conventions

- `main` is the stable default branch; work happens on feature branches.
- Commit messages: imperative summary line, body explaining why.
- Every change updates ROADMAP.md status and TESTING.md verification log.
- Never commit secrets; see SECURITY.md.
