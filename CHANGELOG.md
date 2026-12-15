# Changelog

All notable changes to Siteproof are documented here. Format based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow
[Semantic Versioning](https://semver.org/). Release tags are `v` + version.

## [Unreleased]

### Added
- Settings and business profile: a **Settings** button on the Jobs screen
  leads to Business profile, Backup and restore, Recently deleted and the
  app version. Add your business name, phone, email, address, licence number
  and logo once, and every client report starts with them and is signed
  "Prepared by" your business.
- Jobs: create, edit, mark complete, reopen, archive, unarchive and move to
  Recently deleted (with Undo). Jobs list with Active / Completed / Archived
  tabs, a "current job" card and per-job photo and note counts.
- Job screen with summary header and notes.
- Job editor with validation and a discard-changes prompt.
- Back stack that survives rotation and process death.
- Site address shortcuts in the job editor: **Use current location** (asks
  for location permission when tapped) and suggestions from addresses used on
  earlier jobs.
- Photos: a **Photo** button on the job screen opens an in-app camera (asks
  for camera access the first time). Take several photos in a row with flash
  off/auto/on. Photos appear on the job's timeline by day and in bursts, open
  full screen (swipe between them) and can be deleted.
- Recently deleted: deleted jobs wait 30 days under **Recently deleted**
  (linked below the jobs list), where they can be restored or deleted
  forever. After 30 days they are removed with their photos and recordings.
- Backup and restore: **Backup and restore** (now under Settings)
  saves every job, client, photo, note and voice note into one file wherever
  you choose (Downloads, Drive, a USB drive…), and restores from one. A backup
  is fully checked before anything is restored; restoring only adds what is
  missing and never changes or removes what is already on the phone.
- Client report: a **Report** button on the job screen makes a PDF of the
  job (photos, notes, measurements and job notes, by day and time) with a
  preview. Photos and times can be left out. **Share with client** sends it
  with any app; **Save PDF to this phone** saves a copy. Photos go in without
  their location data.
- Notes and measurements: **Note** and **Measure** buttons beside Photo on
  the job screen. Notes and measurements (what was measured and the value
  with its unit) appear on the job's timeline in time order with the photos,
  and can be edited or deleted.
- Voice notes: a **Voice** button on the job screen records a voice note
  (asks for microphone access the first time) with a running time and sound
  level meter. Voice notes appear on the job's timeline with play/pause and
  can be deleted. Recordings stop at 10 minutes or when you leave the app,
  and are saved.
- Clients: choose a client for a job from the job editor, search clients by
  name, phone or email, add a new client (chosen straight away) or edit one.
  Clients have name, phone, email, address and notes.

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
