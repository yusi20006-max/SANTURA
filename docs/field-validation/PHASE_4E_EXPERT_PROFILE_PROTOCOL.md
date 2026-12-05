# Phase 4-E: Expert Instrument Profile Validation Workflow

**Status:** infrastructure and template complete; **no expert approval exists yet**. Every musical
profile in the product is `DRAFT` or `PENDING_EXPERT_VALIDATION`; nothing is claimed as `VALIDATED`.
Real musical approval requires a santur expert and a real instrument and stays
`PENDING_EXPERT_VALIDATION` (this issue).

## 1. What already exists in code (verified at `a2fe80d`, CI green)

Phase 3-G shipped the governance model this protocol documents. All references are to production
source or CI-executed tests.

| Requirement (issue #6) | Implementation | Test evidence |
|------------------------|----------------|---------------|
| Auditable approver + source behind every VALIDATED claim | `ValidationProvenance` (`SanturInstrumentProfileGovernance.kt:82-100`): source title/reference, expert name/role, `validatedProfileVersion`, timestamp, scope; `isCompleteForVersion()` requires all fields **and** version match | `Phase3GInstrumentProfileModelAndValidationTest > validated status without complete version-matched provenance is rejected` |
| Approval scope per section/mapping | `ValidationScope` (`:69-75`): `STRUCTURAL_SPEC`, `STRING_GROUP_SPEC`, `INDIVIDUAL_STRING_SPEC`, `MUSICAL_MAPPING_PARTIAL`, `MUSICAL_MAPPING_FULL`; statuses are stored per section (`MusicalMappingSectionSpec`) and per entry (`MusicalMappingEntrySpec`) | `… > partial musical mapping validation validates only the approved section and leaves others unvalidated` |
| Effective-data change invalidates prior validity | Edits increment `SanturInstrumentProfile.version`; `InstrumentProfileValidationService` re-evaluates and `isCompleteForVersion()` fails on version mismatch; `markSuperseded`/audit trail record every transition (`ValidationAuditRecord`) | `… > editing a validated profile increments version and invalidates prior validation` |
| Incomplete/rejected/demonstration data never reaches valid recognition | `evaluateProfile()` blocks unusable states; `toEngineInstrumentProfile()` replaces unverified labels with «اطلاعات موسیقایی تأیید نشده», nulls frequencies, downgrades status; recognition gate rejects at match time | `… > draft and pending_expert_validation profiles are never usable for musical recognition`; `… > rejected, superseded, and demonstration profiles are strictly unusable`; `Phase3HTrackingAndMappingRecognitionTest > D2 … ALWAYS return UNKNOWN_MAPPING`, `D3 … return INVALID_PROFILE`, `D4 partial validation …` |
| Structural ≠ musical validity | Separate status fields (`structuralValidationStatus` vs `overallValidationStatus`/mapping statuses) | `… > structural validation NEVER implies musical mapping validation` |
| Migration/preservation of existing profile data | Room persistence + explicit migration tests | `Phase3GInstrumentProfilePersistenceAndMigrationRobolectricTest > room persists custom profiles, version edits…`, `… explicit migration v2 to v4 preserves all existing learner, completion, progress, and practice rows` |
| No fictional VALIDATED profile | Both built-in profiles are non-valid: GENERIC → `PENDING_EXPERT_VALIDATION` with `musicalMapping = null`; DEMONSTRATION → `DRAFT` (`BuiltInSanturProfiles`, `:501-620`) | `… > built-in generic and demonstration profiles separate structure from musical validity` |

Five-state lifecycle (`ExpertValidationStatus`, `:39-63`): `DRAFT → PENDING_EXPERT_VALIDATION →
VALIDATED | REJECTED`, with `SUPERSEDED` on replacement. Partial approval is expressed as
`MUSICAL_MAPPING_PARTIAL` scope plus per-entry statuses, never by relaxing `VALIDATED` itself.

## 2. Expert registration form (template to fill per profile version)

One form per profile **version**. A new version of any effective field requires a new form; the old
record becomes `SUPERSEDED`.

### A. Profile identity
| Field | Value |
|-------|-------|
| `profileId` | |
| `nameFa` | |
| Profile **version** being validated (integer) | |
| Category (`GENERIC` / `USER_CUSTOM` / `EXPERT_VALIDATED`) | |
| Structural spec version/commit it applies to | |

### B. Structural scope (§ `STRUCTURAL_SPEC` / `STRING_GROUP_SPEC` / `INDIVIDUAL_STRING_SPEC`)
| Field | Value |
|-------|-------|
| Kharak count; positions per side (normalized x/y confirmed or corrected) | |
| Strings per group; gauge/material notes | |
| Body wood, scale-length note, recommended mic distance (cm) | |
| Known deviations of the physical instrument from the generic layout | |

### C. Musical mapping scope (§ `MUSICAL_MAPPING_PARTIAL` / `MUSICAL_MAPPING_FULL`)
| Field | Value |
|-------|-------|
| Tuning system label; reference standard (A4 Hz) | |
| Per group/slot: musical label, scientific pitch, expected frequency (Hz), tolerance (cents) | |
| Sections **included** in this approval (list `sectionId`s) | |
| Sections explicitly **excluded** (remain unvalidated) | |
| Handling of microtonal/ornamental positions (what was and was not verified) | |

> The expert records what was measured/verified on the real instrument. Blank ≠ zero: an entry
> without a provenance record stays `DRAFT` and is never displayed as a note name.

### D. Approver and provenance (→ `ValidationProvenance`)
| Field | Value |
|-------|-------|
| Expert name (`expertName`) | |
| Role/qualification (`expertRoleFa`) — e.g. سنتورنواز/مدرس/سازنده | |
| Source (`sourceTitleFa` + `sourceReference`) — measurement session, notation edition, workshop record | |
| Date (`validatedAtEpochMs`) | |
| Scope granted (`validationScope`) | |
| Notes (`notesFa`), including limits of the approval | |

### E. Verdict
- [ ] `VALIDATED` for the scope in §C (only if §A–§D are complete and version-matched)
- [ ] `PENDING_EXPERT_VALIDATION` — more measurement needed
- [ ] `REJECTED` — with `reasonFa`

Partial outcomes: validate §C for selected sections only; the rest stays `DRAFT` and recognition
returns `UNKNOWN_MAPPING` for those slots (`Phase3H … D4`).

## 3. Lifecycle rules (implemented, tested)

1. **Submit** → `submitForExpertValidation` sets `PENDING_EXPERT_VALIDATION` + audit record.
2. **Approve** → `applyExpertValidation` requires complete, **version-matched** provenance; missing
   fields or a stale version are refused (test §1 row 1).
3. **Edit after approval** → version increments; prior `VALIDATED` is invalidated; status returns to
   `DRAFT`/`PENDING` until a new form is approved for the new version (test §1 row 3).
4. **Reject** → `rejectProfileOrSection`; status `REJECTED`, audit record with reason.
5. **Replace** → new version + `markSuperseded` on the old record; `SUPERSEDED` is unusable for
   recognition (test §1 row 4).
6. **Structural approval never upgrades musical status**, and DEMONSTRATION category always maps to
   `DRAFT` regardless of stored status (`toLegacyValidationStatus`, `:386-393`).

## 4. Acceptance criteria mapping (issue #6)

| Criterion | Status |
|-----------|--------|
| Every VALIDATED claim linked to auditable approver + source | **Enforced by code and tests** (§1); no real claim exists yet |
| Approval scope specified per section/mapping | **Enforced by code and tests** (§1) + form §2C |
| Effective-data change invalidates prior validity | **Enforced by code and tests** (§1) |
| Incomplete/rejected/demonstration data excluded from valid recognition | **Enforced by code and tests** (§1) |
| Migration and preservation of existing profile data tested | **Tested** (§1) |
| No fictional profile VALIDATED before real expert approval | **True today**: all profiles are `DRAFT`/`PENDING_EXPERT_VALIDATION`; built-ins cannot be `VALIDATED` |
| Expert form/template exists | **This document §2** |
| A real expert has approved a real instrument's mapping | `PENDING_EXPERT_VALIDATION` — requires a santur expert + real instrument |

## 5. Limitations (fixed, honest)

- No expert has reviewed anything; no `ValidationProvenance` with a real expert identity exists in
  the product. The template in §2 is empty by design.
- This protocol does not invent tuning, note or kharak values anywhere; filling §2C is the expert's
  work in the dedicated phase (issue #6 dependency).
- `PENDING_EXPERT_VALIDATION` is a real, permanent state of the shipped profiles — it is not a
  placeholder to be cleared without the §2 form.

**Issue #6 stays open until §2 is executed with a real expert (at minimum for structural scope) and
the resulting provenance is recorded.**
