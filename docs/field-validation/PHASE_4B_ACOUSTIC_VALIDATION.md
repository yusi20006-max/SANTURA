# Phase 4-B: Real Santur Acoustic Capture Validation

**Status:** `REAL_SANTUR_RECORDING_REQUIRED` — no real santur recording has been made. Every sample
result below is intentionally empty; nothing here is a PASS. Musical correctness of note/kharak
mappings is out of scope for this issue and stays `PENDING_EXPERT_VALIDATION` (Phase 4-E / issue #6).

## 1. What is already proven without a recording (local/CI evidence)

These items are code-verifiable and were verified at commit `083c8e6` (CI green, 287 tests). They do
**not** substitute for any acceptance criterion that needs real audio.

| Claim | Evidence |
|-------|----------|
| No network capability exists | `AndroidManifest.xml` declares only `android.permission.RECORD_AUDIO`; no `INTERNET` permission — asserted by `Phase3EPracticeAudioIntegrationTest > hardware unavailable state is handled cleanly and manifest declares no INTERNET permission` |
| No raw audio is written to disk | Zero `FileOutputStream` / `openFileOutput` / `createNewFile` / `writeBytes` call sites in `app/src/main`; `WavPcmFixtureLoader.encodePcm16Wav` targets an in-memory `ByteArrayOutputStream`; the developer diagnostics card **reads** a user-picked WAV via SAF `OpenDocument` and never writes one |
| Capture source | `AndroidAudioRecordInputSource` uses `android.media.AudioRecord` (the `MediaRecorder` reference is only the `AudioSource.MIC` constant); frames flow as in-memory `AudioFrame` buffers |
| All six signal-quality states exist with Persian labels and a recognition gate | `SignalQualityAnalyzer.kt:11-17`: `SILENT`, `TOO_QUIET`, `NOISY`, `CLIPPING`, `UNSTABLE`, `USABLE` — only `USABLE.isUsableForRecognition = true`; thresholds at `SignalQualityAnalyzer.kt:312-356` |
| Stop paths are implemented and unit-tested | `Phase3EPracticeAudioIntegrationTest`: `ON_STOP lifecycle event and learner profile switch immediately stop active audio capture`, `mid-session permission revocation duplicate start and repeated start-stop handle resources safely`, `permission denial and permanent denial never crash…` |
| Ambiguous audio is not forced to a note | `FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY` / `NOISY_SIGNAL` and `AudioUnreliabilityReason.UNSTABLE_ESTIMATE` keep estimates out of `USABLE` (`FrequencyAnalysisContracts.kt:212`, `SignalQualityAnalyzer.kt:286-344`) |

## 2. Recording session log (to be filled on device with a real santur)

Each row is one captured sample. Reproducible = same room, same distance/angle, same passage.

| ID | Device + app version | Environment (quiet/noisy) | Mic distance/angle | Passage (single strike / sustained / phrase) | Observed quality state | Stable freq? transients? octave/harmonic jumps? polyphony? | Result | Evidence (log excerpt) |
|----|----------------------|---------------------------|--------------------|-----------------------------------------------|------------------------|-------------------------------------------------------------|--------|-------------------------|
| S-01 | — | — | — | — | — | — | — | — |
| S-02 | — | — | — | — | — | — | — | — |
| S-03 | — | — | — | — | — | — | — | — |
| _(add rows as executed; cover: quiet × noisy, ≥2 distances, ≥2 angles, ≥3 strike intensities, sustained resonance, a musical phrase, and a deliberately overdriven/clipping take)_ | | | | | | | | |

## 3. Stop-path matrix (execute each on device)

| # | Path | Expected | Result | Evidence |
|---|------|----------|--------|----------|
| P1 | Leave practice screen (navigate away) | Capture stops; no leftover session | — | — |
| P2 | Pause practice | Capture stops cleanly; resume restarts | — | — |
| P3 | Revoke microphone permission from system settings while recording | Capture stops safely; banner/permission state re-evaluates; no crash | — | — |
| P4 | Switch learner mid-capture | Capture stops; no audio from previous learner's session persists | — | — |
| P5 | Background the app (ON_STOP) during capture | Capture stops (covered by unit test; confirm on device) | — | — |

## 4. Performance measurements (on device)

| Metric | Method | Value |
|--------|--------|-------|
| Capture→feedback latency | log timestamps / on-screen diagnostic | — |
| CPU % during capture + recognition | `adb shell top` / Profiler | — |
| Memory / stability over ≥10 min continuous session | Profiler + leak watch | — |
| Battery/thermal behaviour | device observation | — |

## 5. Acceptance criteria mapping (issue #3)

| Criterion | Status |
|-----------|--------|
| Device, app version, environment, mic distance/conditions recorded per sample | `REAL_SANTUR_RECORDING_REQUIRED` (§2 template ready) |
| Real audio test set + repeatable method documented | `REAL_SANTUR_RECORDING_REQUIRED` (§2 defines the matrix) |
| Signal-quality state consistent with capture conditions | `REAL_SANTUR_RECORDING_REQUIRED` |
| Ambiguous/polyphonic audio never turned into definitive note/kharak | Code path proven (§1); real-audio confirmation `REAL_SANTUR_RECORDING_REQUIRED`; musical mapping itself `PENDING_EXPERT_VALIDATION` |
| No raw audio persisted or transmitted | **Proven locally** (§1): no INTERNET permission, no disk-write call sites |
| Capture ends on all stop and permission-revoke paths | Unit-tested (§1); on-device confirmation `REAL_SANTUR_RECORDING_REQUIRED` |
| Latency and resource use reported from real measurement | `REAL_SANTUR_RECORDING_REQUIRED` (§4) |

## 6. Limitations (fixed, honest)

- No physical device, no acoustic instrument and no recorded sample exist at the time of writing.
- Unit/CI evidence (§1) covers only code structure and synthetic-signal tests; it says nothing about
  how a real santur behaves in a real room.
- This report makes **no claim** about accuracy of detected notes, kharak positions or tuning —
  those require expert review (`PENDING_EXPERT_VALIDATION`, issue #6).

**Issue #3 stays open until §2–§4 are executed with a real santur and every row carries a verdict
plus evidence.** Reproducible defects found during the run are filed as independent issues.
