# Release handoff for Codex: LeonidaRemote v0.6.0 rehearsal

Date of this rehearsal: 2026-12-05. Branch `feature/grok-v06-development`. PR #6 stays open into `feature/universal-compatibility`. Main was not merged. Nothing was published. The v0.6 analysis worktree was not edited.

## Decision

One confirmed bug was fixed: a phone copy of a v0.5b loader replaced the saved v0.5b ZIP on startup because both files share the loader-hash name and v0.4b1 was not cached. The emulator cold start after the fix left the ZIP in place. No other product defect was confirmed in this pass. No feature was added.

## Fix

`OriginalReleaseStore.retainLegacyFavoriteSource` previews the phone file and imports it only when it is v0.4b1 and that legacy original is not already cached. `MainActivity.restoreOriginalRelease` uses that method for the phone Leonida file. An empty original store can still be filled from `compatibility-source.local` or the phone file.

Regression: `:protocol:test`, 48 suites, 249 tests, 0 failures, 0 errors, 0 skipped, at 2026-12-05T18:51:24. The new test is `phoneLoaderDoesNotReplaceASavedArchiveUnlessItIsLegacyV04b1`. Python (135 ran, 2 skipped) and native (6) were not re-run. Lint was not re-run after this change. The previous lint result remains 0 errors, 12 warnings, and 4 informational findings per variant, with CameraX held at 1.4.1.

## Private APKs

Current ignored file `artifacts/private-testing/LeonidaRemote-v0.6.0-dev-ps5test.apk`:

- Package `dev.leonidaremote.ps5test`, version `0.6.0-dev-ps5test`, code 600
- Size 23,017,783 bytes
- SHA-256 `65c902e0307d27112fc2aee861bba01cf6161d43354c0b00ae685971952ad9c9`
- Debug certificate SHA-256 `5c1320bd5c05d8ccd3598fb9ece01d8ad45d3fe893203bddced36a3a7ba0417b`, v2 signature

The upgrade observations used the previous bytes of that same path, SHA-256 `88a1f95ff42be9c83076619edbe6413d03c3a03071a704e688174f2df0337287`, before this rebuild.

RC2 fallback, unchanged: `artifacts/private-testing/LeonidaRemote-v0.5.0-v06-rc2-ps5test.apk`, size 20,864,120, SHA-256 `519be4998672453c87013bab6a2d0544a55b09c707c50b8e227db2c7191377aa`.

## What the emulator showed

Device: LeonidaRC_Clean, API 37, 1344×2992, 480 dpi. Full notes are in `docs/V06_VALIDATION.md`.

- RC2 displayed the seeded favorites, Kept File, session 42, and Rehearsal Friend. Its own launch replaced the seeded v0.5b ZIP with the extracted loader. The later v0.6 upgrade kept those RC2-readable records and the loader bytes.
- After the fix was installed and the ZIP was restored, cold start TotalTime was 3385 ms. Mods showed Leonida v0.5b and Favorites · 2. The ZIP stayed 3,803,346 bytes, SHA-256 `b4376a833819cbf86d46fc231f4d1d57edd369364d8d547d2144ffbb4a71766b`. The phone ELF remained. v0.4b1 was not cached from that ELF.
- Pack 4 installed, survived an airplane-mode restart, and rolled back to pack 3 with `highestVersion` 4. Active digest after rollback: `d67d71084d573cb43b7101ef80fa8849cdcc4c5ede3da419531381d82f5743a9`.
- A 1,200-file community restore merged 1,199 files, rejected 1, and deleted nothing. The index stayed JSON at 250,433 bytes. Search found FindMeKeep. The backup zip was 416,787 bytes and contained all 1,200 XML files plus both named records. A second restore of that zip was not repeated.
- Valid invitation `id=42` was delivered twice and stayed on review. Non-canonical, overflow, password, and version 2 links were rejected. One valid image QR was reviewed. The last extra image ended on "That image has no supported invitation QR code." The live camera was not pointed at a QR code.
- All six tabs opened after the keyboard was closed.
- Timing and memory figures in `docs/V06_VALIDATION.md` are adb upper bounds from this emulator. Idle PSS was about 145 MiB. PSS with the 70,119-entry animation catalog open was about 184 MiB. Close-during-init was not timed.

A System UI "isn't responding" dialog appeared on the first dump after the proving launch. The app process stayed up and the crash buffer was empty.

## Codex audit logs

- `private-analysis/pr6-review-results.json` in the Universal checkout, commit `886ba10`: 246 tests, 1 failure. Diagnostic: legal index write exceeded 512 KiB at organization operation 752 (zero-based). Closed by `841d5c6`. The 512 KiB reader limit was not raised.
- `pr6-python-review.log`: 135 tests, OK. `pr6-independent-tests.log` is the same index failure on the ReleaseReview checkout. v0.4b1 `basic-review.txt`, `root-review.txt`, and `consumers-review.txt` are disassembly notes.
- Android CI run `47398401952` on 2026-12-04 failed `lintAnalyzeDebug` three times because Maven returned HTTP 429. `android/settings.gradle.kts` already uses the Cloud Storage Maven Central mirror, and the Android and release workflows already retry 429. PR checks on `841d5c6` passed: Android debug run `47551962086` and offline verification run `47551962114`. This is not an open product defect.
- `profiles.json` was not changed. Reviewed adapters remain v0.4b1, v0.5b, and none for v0.6.

## Docs prepared

- `README.md`, `docs/APP_GUIDE.md`, `docs/QUICK_START.md`, and `docs/RELEASE_NOTES.md` now describe the Online tab, v0.6 import, Community Studio teleport metadata, and the 512 KiB index.
- `docs/PS5_TESTING.md` starts with a short v0.6.0 physical session. The older regression lists remain.
- `docs/development/V06_RELEASE_ANNOUNCEMENT.md` and `docs/development/V06_CHANGELOG.md` are unpublished drafts. The release workflow does not read them.

## Signing readiness

`Publish signed Android beta` is `workflow_dispatch` only. The job runs when the ref is `refs/heads/main` and `physical_ps5_validated` is true. It signs with secrets `ANDROID_RELEASE_KEYSTORE_B64` and `ANDROID_RELEASE_PASSWORD`, alias `leonidaremote`, PKCS12, and checks variable `ANDROID_RELEASE_CERT_SHA256`. All three names are present on `chadakenn/LeonidaRemote` and were updated on 2026-12-04. Secret values were not read, and the fingerprint was not copied into Git.

`versionName` must match `^[0-9]+\.[0-9]+\.[0-9]+$`. The current value is `0.6.0-dev`, so the sign step refuses this development build. `versionCode` is already 600. Notes would be `docs/RELEASE_NOTES.md`, published as a prerelease. The private APK is debug-signed and is not that release certificate.

`offline-verification.yml` and `native-probe.yml` still use `actions/checkout@v4`. `android.yml` and `release.yml` use `actions/checkout@v5`. That pin difference was left unchanged. Native probe does not run for this PR because `native/**` is unchanged.

## Still blocked before a public 0.6.0

- Physical PS5 installation, Keep both, same-version replacement, selected startup, and interruption behavior for the originals under test.
- Physical v0.6 config and language behavior, FTP, Player audio, and the seven experimental v0.5b effects.
- A real two-console ViceOnline session. Automatic console operations have no production interface.
- A live camera frame pointed at an invitation QR. This rehearsal did not decode one.
- Production update-in-place of the permanently signed application ID. The rehearsal used the separate debug `ps5test` package.
- A release commit that sets `versionName` to `0.6.0` after the physical checklist passes.

Do not merge PR #6. Do not run the publish workflow. Do not overwrite the RC2 APK.
