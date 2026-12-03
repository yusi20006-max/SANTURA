# Phase 4-C: Database Integrity & Lifecycle Regression

## Scope and evidence

This checkpoint adds a file-backed Room regression test that exercises:

- Two independent learner profiles (adult and child).
- Per-learner lesson runtime progress, lesson completion, practice sessions, history, and milestones.
- Active learner selection across database close/reopen (process-recreation simulation).
- Exact practice duration and repetition restoration.
- Clearing one learner's progress without mutating the other learner's records.
- Preservation of learner profile records when progress is cleared.

Existing migration coverage remains in:
- `RoomMigrationAndProgressPersistenceRobolectricTest` (schema v1 → v3 and restart isolation).
- `Phase3GInstrumentProfilePersistenceAndMigrationRobolectricTest` (schema v2 → v3, profile persistence, and in-memory active-session instrument snapshot behavior).

## Current schema and migration chain

The current Room schema is version 3. Supported explicit migrations are:
- `MIGRATION_1_2`
- `MIGRATION_2_3`

No destructive fallback is configured. The tests construct legacy SQLite files and open them through the explicit migration chain.

## Known gap, not accepted as complete

The active practice controller pins a `PracticeInstrumentSnapshot` while a session is running, and the existing Phase 3-G test verifies that changing the selected profile does not mutate that in-memory snapshot. However, `PracticeSessionEntity` and `PracticeSessionRecord` do not currently persist the instrument profile ID/name/version/validation status with a completed practice record. Therefore, post-restart historical traceability of the exact instrument snapshot is not yet guaranteed.

This issue must remain open until one of the following is implemented and tested:
1. Persist immutable instrument snapshot fields on each practice session with a non-destructive Room migration and legacy-safe defaults; or
2. Explicitly revise the acceptance criterion if historical instrument traceability is intentionally out of scope.

## Recovery and failure behavior

- Database reopen is tested using a file-backed SQLite database.
- Supported migrations are explicit; unknown downgrade paths are not silently migrated.
- Progress clearing is learner-scoped and the regression test asserts that another learner's rows remain untouched.
- Physical process-kill/device recovery still requires Phase 4-A device testing. Robolectric close/reopen is not a substitute for Android hardware validation.

## Validation status

Pending CI execution for this checkpoint. Do not mark Issue #4 complete until the persisted instrument snapshot gap is resolved and the full test/build/lint pipeline passes.
