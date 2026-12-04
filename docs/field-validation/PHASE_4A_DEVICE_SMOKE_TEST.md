# Phase 4-A: Physical Device Installation & Smoke Testing

**Status:** `DEVICE_TEST_REQUIRED` — no step below has been executed on a physical device. Every
result field is intentionally empty; nothing in this report may be read as a PASS. Emulator runs do
not substitute for this validation (issue #2, وابستگی و محدودیت).

## 1. Build under test (locally verifiable evidence)

| Field | Value | How to re-verify |
|-------|-------|------------------|
| Repository | `github.com/yusi20006-max/SANTURA` | — |
| Commit | `faf436bdeb5f8c7ba754b7b97252dffafebb0d1b` (merge of PR #12) | `git rev-parse origin/main` |
| Git tree | `181689dbf1affe4c924ba09796329c59e45d3076` | `git rev-parse 'faf436b^{tree}'` |
| applicationId | `com.santura.academy` | `app/build.gradle.kts:16` |
| versionName / versionCode | `3.0.0` / `3` | `app/build.gradle.kts:19-20` |
| Build type | `debug` (debug keystore, local `debug.keystore`) | `app/build.gradle.kts:53-55` |
| APK file | `app/build/outputs/apk/debug/app-debug.apk` (24 819 651 bytes) | `ls -la` |
| APK SHA-256 | `ed77673063a05ff07a8648a97a65b382d04137689ad4e96906238ca25cbb4da7` | `sha256sum app-debug.apk` |

Notes on build identity:

- The APK above was produced from a working tree whose git tree hash equals the tree of
  `faf436b` (verified: both are `181689db…`), i.e. it is byte-content-equivalent in source terms to
  a fresh build of `main`. Debug APKs are not reproducible byte-for-byte (signing timestamps), so a
  device run may either install this exact file or rebuild from `faf436b` and record the new
  SHA-256 in §2.
- Reproduce the build:

  ```bash
  ./gradlew --no-daemon :app:assembleDebug
  sha256sum app/build/outputs/apk/debug/app-debug.apk
  ```

- This is a **debug** build. Release signing is out of scope here and tracked by issue #7
  (`RELEASE_SIGNING_KEY_REQUIRED`).

## 2. Device identification (to be filled during the run)

| Field | Value |
|-------|-------|
| Manufacturer + model | _`DEVICE_TEST_REQUIRED`_ |
| Android version (API level) | _`DEVICE_TEST_REQUIRED`_ |
| Screen size / density (dp) | _`DEVICE_TEST_REQUIRED`_ |
| Build fingerprint | _`DEVICE_TEST_REQUIRED`_ |
| APK SHA-256 actually installed | _`DEVICE_TEST_REQUIRED`_ |
| Date / operator | _`DEVICE_TEST_REQUIRED`_ |

## 3. Test procedure and results

Legend: PASS / FAIL / BLOCKED — all cells start empty (`—`). Reproduction steps are fixed here so
the run is repeatable; evidence = screenshot file name, `adb logcat` excerpt, or recording.

### 3.1 Install and first launch

| # | Steps | Expected | Result | Evidence |
|---|-------|----------|--------|----------|
| A1 | `adb install -r app-debug.apk` | Install succeeds, no signature conflict | — | — |
| A2 | Launch from launcher | Splash → onboarding/dashboard, **no crash** | — | — |
| A3 | Record `versionName` shown in settings/about (if present) and compare with §1 | Matches `3.0.0` (versionCode 3) | — | — |

### 3.2 Learner flows (child and adult)

| # | Steps | Expected | Result | Evidence |
|---|-------|----------|--------|----------|
| B1 | Create a new learner (profile name step) | Learner created, appears in switcher | — | — |
| B2 | Select child track; open dashboard | Child path visible, Persian labels intact | — | — |
| B3 | Switch to an adult learner | Adult path visible; data separated per learner | — | — |
| B4 | Walk main navigation: آموزش، درس، تمرین، پروفایل ساز، تنظیمات | Every screen opens, RTL layout, no clipped text | — | — |

### 3.3 Practice screen: landscape, rotation, backgrounding

| # | Steps | Expected | Result | Evidence |
|---|-------|----------|--------|----------|
| C1 | Rotate to landscape on practice screen | Two-pane layout (≥680dp), board + controls, no overlap | — | — |
| C2 | Rotate back to portrait | Single scrollable column restored | — | — |
| C3 | Home (background) mid-practice, resume from recents | Session state restored or safely re-initialized; **no stuck recording** | — | — |
| C4 | Force-stop (`adb shell am force-stop com.santura.academy`), relaunch | Progress and history persist (Room, offline-first) | — | — |

### 3.4 Microphone permission matrix

| # | Steps | Expected | Result | Evidence |
|---|-------|----------|--------|----------|
| D1 | Deny permission → open practice capture | Persian denial banner, no crash, app stays usable | — | — |
| D2 | Grant permission → record a short session | Capture starts and stops cleanly | — | — |
| D3 | Revoke via system settings while app in background, return | Safe stop, banner/permission state re-evaluates, no crash | — | — |
| D4 | Rotate / background during an active capture | Capture stops safely; no orphaned recording session | — | — |

### 3.5 Defect log

| ID | Description | Severity | Issue link |
|----|-------------|----------|------------|
| — | _(none recorded — no run has happened yet)_ | — | — |

New defects found on device must be filed as **independent issues**, not appended silently here.

## 4. Limitations (fixed, honest)

- **No physical-device evidence exists at the time of writing.** Every `—` above is untested.
- Debug build only; release-signed behavior (Play-style install, upgrade path) is issue #7.
- Robolectric/CI coverage (287 tests green at `faf436b`) validates logic, layout semantics and
  static audits — it does **not** satisfy any checkbox in this report.
- Items inherited from Phase 4-D that only a device can prove (text clipping at 320dp/600dp,
  landscape space, TalkBack pass, AMOLED contrast, real touch feel) are executed as part of §3 and
  tracked under issue #5's checklist.

## 5. Acceptance criteria mapping (issue #2)

| Criterion | Status |
|-----------|--------|
| Model/Android version/screen/build recorded | `DEVICE_TEST_REQUIRED` (§1 done, §2 pending) |
| Install/launch/navigation without crash | `DEVICE_TEST_REQUIRED` |
| Child and adult paths usable | `DEVICE_TEST_REQUIRED` |
| Data persists across force-stop/relaunch | `DEVICE_TEST_REQUIRED` |
| Mic Allow/Deny/Revoke safe | `DEVICE_TEST_REQUIRED` |
| Rotation/backgrounding leaves no broken session or leftover capture | `DEVICE_TEST_REQUIRED` |
| Report contains PASS/FAIL, repro steps, evidence, limits | This document provides structure and limits; PASS/FAIL pending run |

**Issue #2 stays open until §2–§3 are executed on a real device and every result cell carries a
verdict plus evidence.**
