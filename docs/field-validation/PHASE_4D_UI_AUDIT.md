# Phase 4-D: UI, RTL, Typography & Accessibility Audit

## Scope and method

This checkpoint audits the production UI (`app/src/main`) against the fixed requirements of issue #5
and records every finding with a location, a reproduction path, a severity and a disposition.

Three verification layers are used:

1. **Static source/resource audit** — `Phase4DUiAuditRegressionTest` (plain JUnit, no Robolectric, so
   it runs on every platform) reads the production sources and resources and fails on font, RTL,
   locale and touch-target violations with the exact file and line.
2. **Compose behaviour tests** — `Phase4DAccessibilityAndTouchTargetRobolectricTest` renders the
   instrument layout screen and the practice screen and asserts real semantics/size values.
3. **Manual regression checklist** — items that only a physical device can prove (see the last
   section); these are tracked under `DEVICE_TEST_REQUIRED` (issue #2 / Phase 4-A).

No visual redesign was performed. The approved SANTURA identity (Dastkhat, Persian RTL, dark studio
palette, flat horizontal santur) is preserved; only audited defects were corrected.

## Fixed requirements — evidence

### Dastkhat is the only font
- The single family is `SanturAppFontFamily` in `designsystem/SanturTheme.kt:91-98`, built from the
  six bundled weights in `app/src/main/res/font/dastkhat_{light,regular,medium,semibold,bold,extrabold}.ttf`.
- All 15 Material typography slots bind `fontFamily = SanturAppFontFamily`
  (`SanturTheme.kt:163-247`, child mode multiplies sizes by `1.06f` at line 160).
- Verified negatives: no `FontFamily.Default/SansSerif/Serif/Monospace/Cursive`, no
  `Typeface.createFromAsset`, no `android:fontFamily` in any resource XML, no `.ttf/.otf` under
  `src/main/assets`, and no Nastaliq reference in code or resources.
- The only other `TextStyle` block in the tree (`com.example.ui.theme.Type`) also binds
  `SanturAppFontFamily`, and the font test fails the build if any new `fontFamily =` value other
  than `SanturAppFontFamily` appears.

### Persian RTL with Latin digits
- `SanturTheme.kt:276` forces `CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)`
  for the whole app, and `AndroidManifest.xml` declares `android:supportsRtl="true"`.
- Verified negatives: no `absolutePadding`, `AbsoluteAlignment`, `Arrangement.Absolute`,
  `TextAlign.Left/Right`, `TextDirection.Ltr/Rtl`, `LayoutDirection.Ltr`, and no bidi control
  characters (LRM/RLM, embedding/override, isolates) anywhere in `app/src/main`.
- Direction-relative padding exists only as `start`/`end` (`OnboardingScreens.kt:754`,
  `SanturPracticeScreen.kt:513`, `LessonRunnerScreen.kt:217`), which mirrors correctly under RTL.
- Digits: `PersianDigits.format` (`designsystem/SanturComponents.kt:46-56`) is used for Persian
  presentation, and every one of the 16 `String.format(...)` technical readouts pins `Locale.US`, so
  numeric output never shifts with the device locale. The static test enforces the explicit Locale.

### Dark studio palette
- The dark identity lives in `SanturColors` (`SanturTheme.kt:23-68`): `StudioDeepBlack #070C10`,
  `StudioSurfaceDark`, `StudioSurfaceElevated`, `StudioBorderSubtle`, `StudioBrightTeal`,
  `StudioAccentBlue`, `StudioDeepBlue` with `SanturDarkColorScheme` (`SanturTheme.kt:144-157`).
- Naming note (honesty): the tokens are named `Studio*`, not "AMOLED/azurite"; there is no token or
  string containing `amoled` or `azurite` in the repository. The visual intent (true-black background
  with the blue/teal accent range) is implemented by the tokens above; renaming them is a cosmetic
  decision that was deliberately **not** taken in this checkpoint to avoid an unrelated diff.

### Flat horizontal top-down santur
- `HorizontalMinimalSanturCanvas` (`SanturPracticeScreen.kt:1307+`) draws flat 2-D geometry only
  (`drawPath`, `drawCircle`, `Stroke`) with no shading/3-D transform, matching the required
  "flat, horizontal, top-down" view. The same rule applies to `SanturProfileCanvas`.

## Findings

| ID | Area | Severity | Location | Reproduction | Disposition |
|----|------|----------|----------|--------------|-------------|
| F-01 | Touch target | Medium | `SanturLayoutScreen.kt:242` kharak chip, `DeveloperAudioDiagnosticsCard.kt:166` expand row, `ProgressAndSettingsScreens.kt:478` instrument picker row | Each is `.clickable` with no size floor; the kharak chip measured ≈40dp (12dp/10dp padding + 12sp label) | **Fixed** — first attempt used `minimumInteractiveComponentSize()`, but CI measured the tagged nodes at 34dp/33dp: that modifier only coerces its *reported* size upward and passes the original constraints down, so the clickable node itself keeps the content size. Corrected fix: explicit constraint propagation (`widthIn(min = 48.dp)` / `heightIn(min = 48.dp)` placed **before** `testTag()`/`clickable()`) on every `.clickable` chain that lacked a floor (15 sites across 10 files); enforced repo-wide by the static 48dp gate, which no longer accepts `minimumInteractiveComponentSize` as sufficient |
| F-02 | Semantics | Medium | `SanturPracticeScreen.kt:763-766` santur board | Board is tappable through `detectTapGestures` (`:1314`) but exposed no role, so a screen reader read it as unstructured text | **Fixed** — `role = Role.Image` with the existing Persian `contentDescription`; group selection remains reachable through `practice_string_group_selector` chips, which carry click actions and 48dp targets |
| F-03 | Accessibility tests | Medium | `app/src/test` | `grep` for accessibility/semantics assertions returned zero matches before this checkpoint | **Fixed** — new `Phase4DAccessibilityAndTouchTargetRobolectricTest` plus the static audit suite |
| F-04 | Keyboard/IME | Medium | `InstrumentProfileManagementScreen.kt:945`, `:1106` (the two text-field dialogs) | Open either dialog, focus a field: the IME could cover the confirm buttons because neither dialog handled IME insets | **Fixed** — `Modifier.imePadding()` applied before `verticalScroll(...)` so the dialog body shrinks above the keyboard |
| F-05 | Keyboard/IME | Low | `OnboardingScreens.kt:535` profile-name field inside `LazyColumn` | Keyboard may cover lower items while typing | **Checklist** — the list is scrollable so content is reachable; verify on device (Phase 4-A) before considering `imePadding()` here |
| F-06 | Typography hygiene | Info | `com.example.ui.theme` (`Theme.kt`, `Type.kt`, `Color.kt`) | Dead Android-template theme, never referenced; it ships a second `Typography` (bound to `SanturAppFontFamily`) and unused purple/teal colors | **Recorded** — removing it is unrelated cleanup; the font test already forbids any non-Dastkhat family, so it cannot silently introduce one |
| F-07 | Semantics breadth | Info | `app/src/main` | Before this checkpoint there were 0 `Role.*` usages; `clickable` controls carry click actions but no explicit role | **Recorded** — roles are now set where they add meaning (F-02); remaining controls rely on their text labels, which the checklist verifies on device |
| F-08 | Adaptive layout | Info | `SanturNavigation.kt:188` (600dp → NavigationRail), `SanturPracticeScreen.kt:329-335` (680dp → two-pane) | Layout uses width thresholds instead of `WindowSizeClass` | **Recorded** — behaviour is correct and covered by tests; adopting WindowSizeClass would be a refactor, not a defect fix |
| F-09 | Landscape practice screen | Info | `SanturPracticeScreen.kt:156-175`, `:287-306` | Orientation is requested explicitly and restored on dispose; two-pane layout engages ≥680dp | **Verified** by `Phase3DInteractivePracticeAndActivitiesTest` (`@Config(qualifiers = "w840dp-h420dp-land")`) — no change needed |
| F-10 | Empty/error/loading states | Info | `EmptySectionCard`, `lesson_overview_error_card`, `lesson_runner_error_card`, `mic_error_banner`, `mic_permission_denied_banner`, inline "در حال بارگذاری…" texts | All states are Persian, tagged and reachable | **Verified** — no state screen is missing; no change needed |

## Tests added

- `designsystem/Phase4DUiAuditRegressionTest` (7 tests, plain JUnit — runs on any platform):
  1. Dastkhat is the only font family referenced by production code;
  2. every bundled font resource is a Dastkhat weight and no font ships through assets;
  3. every Material typography slot is bound to the shared family;
  4. manifest enables RTL and the theme forces the Persian layout direction;
  5. no absolute left-to-right construct or bidi control character is used;
  6. numeric formatting never depends on the device locale;
  7. every `.clickable` control propagates ≥48dp minimum constraints in **both** dimensions
     (requires `widthIn(min = 48.dp)`/`heightIn(min = 48.dp)` (or an equivalent explicit size /
     `fillMaxWidth()`/`weight()` floor) in the modifier chain; `minimumInteractiveComponentSize()`
     alone is rejected because CI proved it does not resize the clickable node) and prints
     the offending file, line and chain.
- `app/Phase4DAccessibilityAndTouchTargetRobolectricTest` (2 tests, Robolectric/Compose — verified in
  CI):
  1. instrument-layout kharak chips expose a click action and a ≥48dp measured touch target;
  2. the santur board is announced as `Role.Image` with a Persian content description mentioning the
     santur, and `practice_group_chip_R2` still meets the 48dp floor.

Existing coverage retained: `NavigationAndRtlRobolectricTest` (RTL enforcement + navigation),
`ResourcesAndTypographyRobolectricTest` (Dastkhat assets + 15 unified styles + fa/en parity),
`Phase3DInteractivePracticeAndActivitiesTest` (landscape two-pane), `MicrophoneCalibrationScreenRobolectricTest`
(RTL permission states).

## Manual regression checklist (device validation, Phase 4-A)

These items cannot be proven by Robolectric and stay `DEVICE_TEST_REQUIRED`:

- [ ] 320dp-wide and 600dp-wide screens: no clipped title, button or Persian label; no text truncated
      mid-word in cards, chips or the top bar.
- [ ] Practice screen in landscape: two-pane layout shows the board and the control column with no
      overlap; rotating back to portrait restores a single scrollable column.
- [ ] Keyboard: profile-creation field and both profile-manager dialogs keep the primary action
      visible above the IME (F-04/F-05).
- [ ] Focus order follows visual order from the top bar through the content; every icon button
      announces a Persian label.
- [ ] Touch targets feel ≥48dp on device for the audited controls (kharak chips, dev-diagnostics
      toggle, instrument picker row) and for the main navigation items.
- [ ] Contrast/readability of the `Studio*` dark palette on a real AMOLED panel, including the
      `PendingExpertValidationChip` and the disabled/locked lesson states.
- [ ] Screen reader (TalkBack) pass over dashboard, learning path, lesson runner and practice:
      santur board announced as an image with its description; chips announced as clickable.

## Validation status

- Local (Termux aarch64): `compileDebugKotlin`, `compileDebugUnitTestKotlin`, `assembleDebug`,
  `lintDebug` pass; the static audit suite (7 tests) passes locally.
- Robolectric tests cannot execute locally (native runtime ships x86_64 only) and are verified by CI.
- Issue #5 may only be closed after the full CI pipeline is green on the merged commit **and** the
  device checklist above has been executed under Phase 4-A (issue #2).
