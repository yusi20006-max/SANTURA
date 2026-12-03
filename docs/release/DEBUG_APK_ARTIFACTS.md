# Debug APK artifacts for physical-device validation

The Android CI workflow uploads a debug APK after unit tests, debug assembly, and lint all pass.

## Download

1. Open the repository Actions page: https://github.com/yusi20006-max/SANTURA/actions/workflows/android.yml
2. Select a successful workflow run for the commit you want to test.
3. In the run summary, download the artifact named `SANTURA-<version>-<code>-debug-run-<run>`.
4. Extract the archive. It contains the APK, `SHA256SUMS.txt`, and `BUILD-INFO.txt`.

Always choose the artifact from the intended commit. Verify the commit SHA in `BUILD-INFO.txt` before installing.

## Verify the APK

On a machine with SHA-256 utilities, run:

```sh
sha256sum -c SHA256SUMS.txt
```

The check must report `OK`. Do not install an APK whose checksum fails.

## Important signing and distribution limits

- This is a **debug** APK for Phase 4-A physical-device smoke testing only.
- CI creates an ephemeral debug keystore for each workflow run. The APK is not signed with a durable release key.
- Because the signing key changes between runs, a later CI debug APK may not install as an update over an earlier one. Uninstall the earlier debug build first if Android reports a signature conflict. Back up any local app data before uninstalling.
- Do not use this artifact for production distribution, Play Store submission, or as a release upgrade.
- No release keystore, passwords, signing secrets, or production signing workflow are configured by this change.
- Artifacts are retained for 14 days.

The full Phase 4-F release-candidate pipeline remains gated by the physical-device and other field-validation issues. Uploading a debug artifact does not satisfy the release-signing or release-readiness criteria in Issue #7.
