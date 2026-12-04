# Phase 4-C: Database Integrity & Lifecycle Regression

## Scope and evidence

This checkpoint closes the previously documented gap: every completed practice session now persists
the instrument profile snapshot that was pinned when the session started, through a non-destructive
Room migration, and the behavior is covered by regression tests.

Tests added:

- `localstorage/Phase4CInstrumentSnapshotPersistenceRobolectricTest`
  - persists the pinned snapshot across close/reopen (process-recreation simulation) and asserts the
    exact profile id, Persian name, version, category, validation status, and snapshot schema version;
  - saves a session without a pinned profile and asserts the explicit "unknown" marker instead of an
    invented profile;
  - builds an authentic schema v3 SQLite file and migrates it to v4 through the explicit chain only,
    asserting that learner, completions, history, milestones, instrument profiles, and practice rows
    are preserved, that legacy sessions read back with `instrumentSnapshot == null` and raw
    `instrumentProfileSnapshotSchemaVersion = 0`, and that the migrated table accepts new writes;
  - edits and then deletes the underlying instrument profile row after saving, and asserts the saved
    record still reports the snapshot captured at session start;
  - keeps snapshots owned by the correct learner across rapid learner switching, and asserts that
    clearing one learner's progress never touches the other learner's snapshot.
- `app/Phase4CPracticeSessionSnapshotPersistenceRobolectricTest`
  - end-to-end through `SanturAcademyViewModel.finishPracticeSession()`: configure → start →
    repetition → finish writes the snapshot that was pinned at configure time (not a profile lookup
    performed at save time);
  - changes the instrument profile mid-session while RUNNING and asserts the saved record keeps the
    original pinned snapshot while `activeProfileChangedMidSession` is flagged.

Existing coverage retained and extended:

- `RoomMigrationAndProgressPersistenceRobolectricTest` (schema v1 → current, restart isolation).
- `Phase3GInstrumentProfilePersistenceAndMigrationRobolectricTest` (schema v2 → current, profile
  persistence, in-memory active-session snapshot pinning).
- `Phase4CDatabaseLifecycleRegressionTest` (close/reopen, learner-scoped progress clearing).

## Current schema and migration chain

The current Room schema is version **4**. Supported explicit migrations:

- `MIGRATION_1_2` — adds `practice_sessions.repetitionCount` and the `lesson_runtime_progress` table.
- `MIGRATION_2_3` — adds offline instrument profile storage, validation audit log, and selected
  instrument state.
- `MIGRATION_3_4` (Phase 4-C) — adds the six snapshot columns to `practice_sessions`:
  `instrumentProfileId`, `instrumentProfileNameFa`, `instrumentProfileVersion`,
  `instrumentProfileCategory`, `instrumentProfileValidationStatus`, and
  `instrumentProfileSnapshotSchemaVersion` (INTEGER NOT NULL DEFAULT 0).

`MIGRATION_3_4` is additive `ALTER TABLE ... ADD COLUMN` only. No table is dropped, recreated, or
rewritten, so existing learner profiles, lesson progress, history, milestones, instrument profiles,
and practice rows are preserved byte-for-byte. No destructive migration fallback is configured, and
`exportSchema = false` (unchanged), so legacy files are constructed explicitly in tests.

Legacy-safe defaults: rows written before v4 keep NULL in all five profile columns and
`instrumentProfileSnapshotSchemaVersion = 0` (`InstrumentSnapshotRecord.SCHEMA_VERSION_LEGACY_UNKNOWN`),
which is the explicit "snapshot unknown" marker. Version `1` is the first persisted snapshot layout
(profile id, name, version, category, validation status). A row is only reported as having a snapshot
when the schema version is ≥ 1 **and** every column is present; a partially stored snapshot is never
presented as traceable.

## Instrument snapshot design

- `PracticeSessionController.configure()` pins a `PracticeInstrumentSnapshot` for the session.
- While a session is RUNNING or PAUSED, `notifyExternalInstrumentProfileChanged()` must not mutate
  that pinned snapshot; it only sets `activeProfileChangedMidSession`.
- `SanturAcademyViewModel.finishPracticeSession()` persists `finished.instrumentSnapshot`, i.e. the
  snapshot pinned at session start. There is no profile lookup at save time.
- The snapshot is copied by value into `InstrumentSnapshotRecord` (an instrument-agnostic record in
  the `progress` package, so the progress layer stays independent of the instrument model, kharak
  count, and audio engine) and then into the six entity columns.
- Consequence: editing or deleting the instrument profile during or after the session never rewrites
  an already-saved practice record.

## Half-finished session behavior (documented and predictable)

- Only `finishPracticeSession()` writes a `practice_sessions` row. A configured or running session
  that is never finished produces **no** partial or placeholder row.
- Session state lives only in `PracticeSessionController` (in memory). It survives configuration
  changes and app backgrounding, but not process death: an unfinished session is lost rather than
  persisted with guessed values.
- `retrySession()` and `reset()` keep the pinned instrument snapshot; retry increments `retryCount`
  and starts a clean attempt on the same goal.
- Switching learner calls `clearTransientLearningAndPracticeState()`, which stops the metronome,
  resets the practice controller, and writes nothing — an unfinished session is discarded, never
  re-attributed to the newly selected learner.
- `logPlaceholderSession` (preview entry) persists with the snapshot currently pinned in the
  controller, or the explicit unknown marker when nothing is pinned.

## Learner ownership and isolation

- Every practice row is written with the `learnerId` of the learner that was active when the session
  finished, and snapshots are stored on the row itself — never looked up through a shared table at
  read time.
- `clearProgressForLearner()` deletes only that learner's rows; the regression test asserts the other
  learner's session and snapshot remain byte-identical afterwards.

## Recovery and failure behavior

- Database reopen is tested using a file-backed SQLite database (close → reopen simulates process
  death/recreation).
- Supported migrations are explicit; unknown downgrade paths are not silently migrated and there is
  no `fallbackToDestructiveMigration()`.
- Migration failure surfaces as an exception at open time with all rows still present in the file;
  no partial write path exists because `MIGRATION_3_4` only adds columns.
- Instrument profile deletion after a session is safe: history remains readable because the snapshot
  is stored on the practice row itself.
- Physical process-kill/device recovery still requires Phase 4-A device testing. Robolectric
  close/reopen is not a substitute for Android hardware validation.

## Validation status

- Implemented, unit-tested, and locally compiled (`compileDebugKotlin`, `compileDebugUnitTestKotlin`)
  with `assembleDebug` and `lintDebug` passing in the local Termux environment.
- Robolectric tests cannot execute on the local aarch64 device (Robolectric 4.16.1 ships only
  x86_64 Linux natives: "The Robolectric native runtime is not supported on Linux (aarch64)").
  They run in GitHub Actions CI on x86_64, which is the authoritative verification for this issue.
- Issue #4 may only be closed after the full CI pipeline (`:app:testDebugUnitTest
  :app:assembleDebug :app:lintDebug`) is green on the merged commit.
- Physical device install/smoke testing remains `DEVICE_TEST_REQUIRED` (Issue #2 / Phase 4-A).
