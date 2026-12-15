# Siteproof architecture

## Principles

1. **Offline first, local only.** All data lives on the device. No servers, no
   accounts, no recurring infrastructure cost.
2. **Small dependency surface.** Prefer the Android platform and Jetpack. Every
   new dependency needs a reason recorded here.
3. **Never lose user data.** Versioned schema with tested migrations, no
   destructive fallback, soft delete with recovery, validated backups.
4. **Simple until proven otherwise.** One app module with strict package
   layering. Split into Gradle modules only when build time or boundaries
   demand it.

## Technology stack

| Concern | Choice | Notes |
|---|---|---|
| Language | Kotlin 2.5 | Built into AGP 9 |
| UI | Jetpack Compose + Material 3 | Custom brand theme, no dynamic colour |
| Architecture | Single activity, MVVM / unidirectional data flow | ViewModel + StateFlow |
| Persistence | Room 2.8 (SQLite) | Schema exported to `app/schemas` |
| Settings | Jetpack DataStore Preferences 1.3 | Business profile (S-1); file `filesDir/datastore/settings.preferences_pb` |
| Camera | CameraX 1.7 (core, camera2, lifecycle, compose) | Back camera, preview + still capture; behind `PhotoCamera` so tests use a fake |
| Audio | `MediaRecorder` / `MediaPlayer` (platform) | AAC .m4a voice notes; behind `VoiceRecorder` / `VoicePlayer` so tests use fakes; no new dependency |
| PDF | `android.graphics.pdf.PdfDocument` (platform) | No third-party PDF library; behind `PdfOutput` because it is native code that local tests cannot run (a stand-in draws the same pages into images) |
| Billing | Google Play Billing Library | Added with M-1 |
| DI | Manual (`AppContainer`) | Revisit if it grows unwieldy |
| Build | Gradle 9.9 (wrapper, checksum-pinned), AGP 9.5, version catalog | |
| SDK levels | min 26 · target 36 · compile 37.2 | |

## Package structure (`app/src/main/java/app/siteproof`)

```
SiteproofApplication.kt   Application; owns AppContainer
AppContainer.kt           Manual DI: lazily created singletons
MainActivity.kt           Single activity, edge-to-edge, hosts Compose
data/
  db/                     Room database, entities, DAOs (persistence only)
    entity/               Table definitions + stored enums
    dao/                  Queries
    model/                Query result rows (e.g. job + counts)
  repository/             Job, Client, Photo, Voice and Entry (notes/measurements) repositories: entities <-> domain, validation
  location/               AddressLookup: one-off position + Geocoder (platform only)
  report/                 ReportStyle (fonts, sizes, text measuring), ReportPainter (draws a page on a Canvas),
                          PdfOutput (platform PdfDocument behind an interface), ReportGenerator (cache, preview)
  files/                  MediaStorage (safe paths, atomic store + SHA-256), PhotoLoader (downsampled, upright, cached)
  backup/                 BackupFormat (zip layout, strict JSON), BackupManager (export, check, add-only restore)
  (repository/)           RecentlyDeletedRepository: restore, delete forever with files, 30-day purge (D-1);
                          BusinessProfileRepository: DataStore details + logo PNG under media/branding (S-1)
  (files/)                LogoImage: picked picture → upright PNG ≤600 px (S-1)
domain/model/             BusinessProfile + BusinessDetails (validation), Job, JobInput (validation), AddressSuggestions, Photo, VoiceNote, JobEntry (Note, Measurement)
                          + EntryInput, JobTimeline (days; photo bursts, notes, measurements, voice notes in time order)
domain/report/            ReportBuilder (job → report content in words), ReportLayout (content → positioned pages;
                          pure, measures text through an interface), ReportFileName
ui/
  SiteproofApp.kt         Root composable: navigation + app-level snackbar
  navigation/             Saveable back stack, one ViewModelStore per entry
  components/             Shared composables (buttons, tiles, empty states)
  format/                 Time labels, current locale
  jobs/ job/ editor/      Screen + ViewModel per feature
  camera/                 PhotoCamera (CameraX impl), camera screen + ViewModel
  photo/                  Full-screen photo viewer
  entry/                  Note / measurement editor (add, edit, delete)
  report/                 Client report screen (preview, options, share, save)
  backup/                 Backup and restore screen, BackupFiles (system picker documents)
  deleted/                Recently deleted screen
  settings/               Settings screen, Business profile screen (photo picker for the logo)
  voice/                  VoiceRecorder (MediaRecorder impl), VoicePlayer (MediaPlayer impl, one per app), record screen
  theme/                  Colour, typography, theme
```

Planned as features arrive:

```
ui/<feature>/             Screen + ViewModel + UI state per feature
```

**Layer rules:** `ui` → `domain` ← `data`. UI never touches DAOs or entities
directly. Entities never leave `data`. Business rules live in `domain` and are
unit-tested without Android.

## Database schema (version 1)

All IDs are random UUID strings (so restored backups never collide). All
timestamps are epoch milliseconds, UTC. Enums are stored by constant name.

| Table | Key columns | Relationships |
|---|---|---|
| `client` | id, name, phone, email, address, notes, created_at, updated_at, deleted_at | — |
| `job` | id, client_id, title, site_address, status (ACTIVE/COMPLETED/ARCHIVED), notes, started_at, completed_at, created_at, updated_at, deleted_at | client → **SET NULL** on delete |
| `entry` | id, job_id, type (PHOTO/NOTE/VOICE/MEASUREMENT), caption, body, captured_at, include_in_report, created_at, updated_at | job → **CASCADE** |
| `media` | id, entry_id, kind (IMAGE/AUDIO), relative_path (unique), mime_type, size_bytes, width_px, height_px, duration_ms, sha256, created_at | entry → **CASCADE** |
| `report` | id, job_id, relative_path, page_count, size_bytes, generated_at | job → **CASCADE** |

Indexes: client(name), client(deleted_at), job(client_id), job(status),
job(updated_at), job(deleted_at), entry(job_id), entry(job_id, captured_at),
media(entry_id), media(relative_path UNIQUE), report(job_id).

**Deletion model:** jobs and clients are soft-deleted (`deleted_at`) into
"Recently deleted" and purged after 30 days. Permanent job deletion cascades to
entries, media rows and reports; the repository layer must delete the matching
files in the same operation. Implemented for jobs in D-1
(`RecentlyDeletedRepository`): rows go first in one transaction (which
re-checks that the job is still deleted), then the files and the job's
`photos/<id>` and `voice/<id>` folders, so a failure can only leave unused
files, never rows pointing at missing ones. The purge runs in the background
when the app starts (`AppContainer.purgeExpiredInBackground`) and when the
Recently deleted screen opens. Clients have no delete yet.

**Photos (C-1):** `filesDir/media/photos/<job id>/<photo id>.jpg`, one
`entry` (PHOTO) + one `media` (IMAGE) row each, written in one transaction
after the file is safely on disk (temp file + rename + fsync). `width_px` /
`height_px` are the displayed size (EXIF rotation applied). The camera writes
to `cacheDir/capture/` first; that file is always deleted afterwards.

**Notes and measurements (C-2):** one `entry` row each, no media. NOTE keeps
its text in `body`; MEASUREMENT keeps the label in `caption` and the value,
as typed with its unit, in `body`. `captured_at` is set when first saved and
never changes on edit (`updated_at` does). No schema change.

**Voice notes (C-3):** `filesDir/media/voice/<job id>/<entry id>.m4a`, one
`entry` (VOICE) + one `media` (AUDIO, `audio/mp4`, `duration_ms`) row each,
stored like photos (temp file + rename + fsync, then one transaction). The
recorder writes to `cacheDir/record/` first; that file is always deleted.
`entry.body` is reserved for a transcript (V-1). No schema change.

**Client reports (R-1):** made on demand into `cacheDir/reports/<random>/`
and shared from there through a FileProvider (`res/xml/shared_files.xml`
exposes only that folder); reports older than a day are removed each time a
new one is made. Nothing is written to the `report` table yet (no report
history UI); `include_in_report` is not yet used (every item goes in).
Photos are drawn from scaled copies (about 115 dpi), never the originals.

**Backups (B-1):** a zip of `media/<path>` files, `data.json` (all rows of
`client`, `job`, `entry`, `media`; column names as keys) and `manifest.json`
(written last: format and schema versions, size and SHA-256 of everything).
Export streams straight to the document the user picked and reads the rows
in one transaction. Restore reads the file twice: first to check everything
without writing (no temporary copy, so no double disk space), then to write
the new files; then one transaction inserts the new rows (`BackupDao`, no
schema change). Restore only adds rows whose ids are new. The last backup
time is kept in SharedPreferences (`backup`).

**Business profile (S-1):** the words are kept in a Preferences DataStore
(one store per process, created by `AppContainer` on its app scope; tests
pass their own file). The logo is a PNG under `media/branding/` with a new
name each time, so cached bitmaps never show an old logo; the old file is
deleted after the new one is recorded. Reports turn the profile into a
`ReportBusiness` letterhead (page 1 only). Not included in backups yet.

**Files:** media and reports live under app-private storage
(`filesDir/media`, `filesDir/reports`), referenced by relative path so backups
restore on any device. `sha256` lets backup/restore detect corrupted files.

### Migration rules

1. Every schema change bumps `@Database(version)`, adds a `Migration` to
   `SiteproofDatabase.MIGRATIONS` and commits the new exported JSON.
2. `fallbackToDestructiveMigration` is never used.
3. Every migration gets a test (Room `MigrationTestHelper`) that migrates a
   populated database from every earlier version.
4. Stored enum constants are never renamed or removed without a data migration.
5. `SchemaExportTest` fails the build if a schema version is missing from history.

## Design system

- **Brand:** Siteproof — "proof of work". Mark: camera viewfinder corners with a
  check. Personality: premium, calm, dependable; built for gloves and sunlight.
- **Approved mockups:** "Siteproof — UI mockups v2" (premium direction,
  approved 2026-12-05): https://claude.ai/artifact/SaF5PuFQrHn9zg8kTZRSer
- **Palette** (all text pairs ≥ 4.5:1, UI ≥ 3:1, checked 2026-12-05;
  source of truth `ui/theme/Color.kt`):

| Role | Light | Dark |
|---|---|---|
| Background | Stone `#F5F3EF` | Night `#0F1215` |
| Cards | White `#FFFFFF` | `#1A1E23` |
| Text / secondary / meta | `#16181B` / `#57534D` / `#6B665F` | `#ECEAE6` / `#A3A9B0` |
| Primary action | Copper `#B4470F` (white text) | Amber `#FFA46B` (`#2A1203` text) |
| Hero panels (job header, On site now, Pro, capture dock) | Graphite `#171B20`, raised `#232931` | `#1A1E23`, raised `#262B32` |
| Accent on hero panels | Amber `#FFA46B` | Amber `#FFA46B` |
| Success | Mint `#DCF2E5` / `#14472F` | `#99D5B4` |

  Hero colours have no Material slot; they live in `SiteproofTheme.colors`.
- **Typography:** Inter Tight (SemiBold, Bold) for headings, Inter (Regular,
  Medium, SemiBold) for text, tabular figures throughout. Bundled in
  `res/font`, subset to Latin + trade symbols (° ± ½ ′ ″ Ω), 384 KB total,
  SIL OFL 1.1 (licences shipped in `assets/licenses`).
- **Shape and depth:** cards 22 dp radius with soft shadows rather than
  borders; hero panels 26–28 dp; grouped lists with hairline dividers.
- **Touch targets:** minimum 48 dp; primary capture actions 64 dp+.
- **Themes:** light and dark follow the system setting.

## Build variants

| Variant | App ID | Signing | Shrinking |
|---|---|---|---|
| debug | `app.siteproof.debug` | Debug key | No |
| release | `app.siteproof` | Upload key from secrets / keystore.properties; unsigned if absent | R8 + resource shrinking |

`versionCode = major·10000 + minor·100 + patch`, derived from
`siteproof.versionName` in `gradle.properties`.

## Dependencies

| Dependency | Licence | Why |
|---|---|---|
| AndroidX Core, Activity, Lifecycle | Apache-2.0 | Platform integration |
| Jetpack Compose (BOM 2026.12.00), Material 3 | Apache-2.0 | UI |
| Room 2.8.5 | Apache-2.0 | Database |
| CameraX 1.7.0 (camera-core, camera2, lifecycle, compose) | Apache-2.0 | In-app photo capture (C-1) |
| ExifInterface 1.4.2 | Apache-2.0 | Read photo rotation (C-1) |
| Kotlin stdlib, kotlinx.coroutines | Apache-2.0 | Language/runtime |
| Inter, Inter Tight fonts (subset) | SIL OFL 1.1 | Brand typography |
| *Test only:* JUnit 4 (EPL-1.0), Robolectric (MIT), AndroidX Test (Apache-2.0) | — | Tests; not shipped |

Apache-2.0 and OFL require shipping licence notices: tracked as roadmap item
L-1 (OFL texts already ship in `assets/licenses`).
