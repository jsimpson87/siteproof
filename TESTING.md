# Testing

## Strategy

| Layer | Tool | Runs where | What it covers |
|---|---|---|---|
| 2026-12-15 | C-2 CI run 49618529003 (`e8b6b93`) | `assembleDebug`, `testDebugUnitTest`, `lintDebug` with all C-2 tests | ✅ Pass, first attempt |
| 2026-12-15 | C-1 CI run 49604011031 (`a3be58c`), attempt 2 | `assembleDebug`, `testDebugUnitTest`, `lintDebug` with all C-1 tests | ✅ Pass. Attempt 1 failed before compiling: Maven Central rate limit (HTTP 429), not a code problem. Earlier run on `4f991be` failed to compile a test fake (name clash), fixed |
| 2026-12-15 | C-1 CI run 49601065784 (`1ed42e7`) | Compile + existing tests and lint, before C-1 tests were added | ✅ Pass |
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
| `EntryInputTest` (5) | Note and measurement normalising, required fields, limits |
| `UnitsTest` (4) | One-tap units added after the number, replacing an existing unit |
| `RoomEntryRepositoryTest` (7) | Add/order/count; edit keeps time; wrong kind or missing; invalid; deleted job; delete with photo files; recent labels |
| `SiteproofAppTest` note tests (2) | Add note and measurement (with unit chip), edit and delete note; empty note error |
| `MediaFilesTest` (5) | Atomic write, size and SHA-256, delete, unsafe path rejection |
| `PhotoEncoderTest` (3) | Output size for rotations and scaling; rotated, scaled JPEG with no EXIF |
| `RoomPhotoRepositoryTest` (7) | New entry and file; same visit joins entry; photo count; job bumped; other-job/deleted entry starts new; deleted job leaves no file; delete photo and empty entry |
| `CameraViewModelTest` (3) | Shots share one entry; save failure shown and cleared; deleted job closes the camera |
| `CameraScreenTest` (6) | Shutter with a fake camera; flash cycle applied; saved count; failure message; no permission; no camera |
| `TimelineGroupingTest` (1) | Group by local day, newest day first, entries oldest first |
| `SiteproofAppTest` photo tests (2) | Photo on timeline opens in viewer and deletes; capture bar opens the camera, which asks for permission |
| `SiteproofAppTest` client tests (3) | New client from the job editor is chosen and shown on the job; search and choose an existing client, then remove it; client name required |
| `SiteproofAppTest` (8) | Empty state in light, dark and 320×480 dp; create job → detail → back to list; title required; pick an earlier address; *Use current location* fills the address (fake location service) and explains when location is off |

## Verification log

Newest first. Record what was actually executed — not what was intended.

| Date | Build | Check | Result |
|---|---|---|---|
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
