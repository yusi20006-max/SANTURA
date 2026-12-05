# Phase 4-F: Release Pipeline Readiness

**Reviewed:** 2026-12-05
**Repository:** yusi20006-max/SANTURA
**Application:** com.santura.academy
**Version:** 3.0.0 (versionCode 3)

## Current CI configuration

The Android workflow is configured to use:
- JDK 21
- Android SDK 36.1
- Build Tools 36.0.0
- An ephemeral debug signing key

Configured Gradle command:

    ./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:lintDebug

After successful execution, CI packages a debug APK in dist/, generates
SHA256SUMS.txt and BUILD-INFO.txt, and uploads the artifact for 14 days.
Test failure reports are retained for 7 days.

These are workflow configuration details, not proof of a current passing run.

## Release status

The current workflow builds a debug APK. It does not currently demonstrate
a production-signed APK or an AAB.

The Gradle release configuration references:
- KEYSTORE_PATH
- STORE_PASSWORD
- KEY_PASSWORD

The configured signing alias is upload.

The existence of release Gradle tasks and signing configuration does not
prove that a valid production keystore or CI secrets are configured.

## Remaining release requirements

1. Configure protected production signing credentials.
2. Add and verify a release build workflow.
3. Generate and verify the intended APK and/or AAB.
4. Verify signature, package ID, version and checksum.
5. Install and smoke-test the release artifact.
6. Document provenance and distribution steps.

Never commit passwords or signing keys. Never use the ephemeral debug key
as a production signing key.

## Status

DEBUG CI PIPELINE CONFIGURED.
PRODUCTION RELEASE PIPELINE NOT YET VERIFIED.
