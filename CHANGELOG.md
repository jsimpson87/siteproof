# Changelog

All notable changes to Siteproof are documented here. Format based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow
[Semantic Versioning](https://semver.org/). Release tags are `v` + version.

## [Unreleased]

### Added
- Jobs: create, edit, mark complete, reopen, archive, unarchive and move to
  Recently deleted (with Undo). Jobs list with Active / Completed / Archived
  tabs, a "current job" card and per-job photo and note counts.
- Job screen with summary header and notes; the timeline is a placeholder
  until capture (C-1, C-2) lands.
- Job editor with validation and a discard-changes prompt.
- Back stack that survives rotation and process death.
- Site address shortcuts in the job editor: **Use current location** (asks
  for location permission when tapped) and suggestions from addresses used on
  earlier jobs.
- Notes and measurements: Note and Measure buttons in the capture bar.
  Measurements keep the value as written, with one-tap units and recent
  labels. Tap a note or measurement on the timeline to edit or delete it.
- Photos: a capture bar on the job screen opens the in-app camera (flash
  auto/on/off, several shots per visit). Photos appear on the job timeline
  grouped by day; tap one to view it full screen, swipe through the job's
  photos or delete one. Photos are stored on the phone without location
  data.
- Clients: choose a client for a job from the job editor, search clients by
  name, phone or email, add a new client (chosen straight away) or edit one.
  Clients have name, phone, email, address and notes.

### Changed (C-1)
- The Photos count on jobs now counts photos rather than timeline items.

### Fixed
- TalkBack read the New job button as an unnamed "Button".
- Dates on the Jobs and Job screens now follow a change of system language
  without restarting the app.

### Changed
- Visual design v2 (approved mockups): stone/graphite palette with copper and
  amber accents, bundled Inter and Inter Tight fonts (SIL OFL), new shapes,
  updated launcher icon colours.

## [0.1.0] - 2026-12-05 (not released to users)

### Added
- Project foundation: Kotlin, Jetpack Compose, Material 3; min SDK 26,
  target SDK 36, compile SDK 37.2.
- Siteproof brand theme (light and dark) and adaptive launcher icon with
  themed (monochrome) variant.
- Jobs screen shell with empty state. No user features yet.
- Local database schema v1: clients, jobs, timeline entries, media, reports;
  soft delete for jobs and clients; exported schema.
- Database and UI tests (pending first CI run).
- Release signing from CI secrets or local `keystore.properties`; R8 shrinking.
- GitHub Actions: debug APK, unit tests and lint on every push/PR; signed APK +
  AAB with draft GitHub release on version tags.
- Project documentation: README, ROADMAP, ARCHITECTURE, TESTING, SECURITY,
  PROJECT_HANDOFF.

### Security
- Cloud backup disabled; device-to-device transfer allowed.
- No permissions requested.
