# Universal installer validation

Historical validation before physical follow-up: a manager-wide component collision was subsequently found. See [the collision fix](V040_INSTALLER_CONFLICT_FIX.md) for current results.

Validated locally on 2026-12-04. This extends the earlier [gameplay validation](V040_GAMEPLAY_VALIDATION.md).

## Result

The PS5 ZIP installer now shares `UniversalReleaseImporter` fingerprint and archive validation with resource imports. `ReleaseZip` exposes the verified profile, original loader and optional matching language template. It rechecks bytes before preparing a cache or starting installation.

`ReleaseInstallation` handles storage and startup independently of gameplay command adapters. Filenames follow the reviewed profile's bounded release identifier: `LeonidaLoader_v0.4b1.elf` and `LeonidaLoader_v0.5b.elf` for the supplied originals. Signed reviewed profiles using the same filename convention can use this storage transport without enabling any gameplay commands or downloading executable code. Unknown fingerprints and unsupported filename conventions remain blocked.

The Android installer displays detected Leonida and loader versions and the matching filename. Local caches are keyed by full loader SHA-256, and separate phone loader filenames preserve earlier versions. Legacy installer caches remain readable. New manager uploads use NEW mode, never replacement. Matching existing entries are preserved, with explicit disclosure that Payload Manager does not expose their content hashes. Configuration and crash guards are untouched; optional language installation retains existing files.

Startup filters stored entries to the selected verified original. A different version cannot substitute for it. Phone transmission rechecks the complete loader fingerprint against that selected original. Existing foreground-game, connection, story consent, menu-identification and single-launch checks remain in place.

## Checks

| Check | Result |
| --- | --- |
| JVM protocol suite, including private originals | 202 passed, none skipped |
| Python suite, including original evidence checks | 123 passed, none skipped |
| Native host tests | 6 passed |
| Root Gradle tests; debug, unsigned release and PS5 Test assembly | Passed |
| Android lint | 0 errors, 10 existing warnings |
| Private APK signature | APK Signature Scheme v2 verified, debug certificate |
| Original archives, ELF files or signing credentials in APK | None found |

Archive tests exercise both original releases and normalized cache round trips, renamed members, unknown/modified ELF files, mismatched language templates, ambiguous loaders, duplicate names, traversal, corrupt CRCs and excessive input sizes. Installation tests check exact filenames and bytes, preservation of older entries, existing-entry handling, mutation before network access and refusal of unconfirmed uploads without automatic retry. Startup tests cover both installed releases, refusal to substitute another version, and duplicate-launch protection. A synthetic trusted future profile tests reuse of the storage transport while command execution stays unavailable.

## Emulator checks

The rebuilt `dev.leonidaremote.ps5test` APK was installed over the previous private test app on `Pixel_10_Pro_XL` (API 37), preserving app data and the separate production installation.

- The ZIP installer detected v0.5b / Loader 1.8 and v0.4b1 / Loader 1.7 with the correct filenames and SHA-256 verification labels.
- Installation remained disabled without a confirmed PS5 connection; inspecting an archive sent nothing to a console.
- Switching archives retained both phone ELF copies and both per-fingerprint ZIP caches. Device-side SHA-256 checks still matched each pinned original.
- An unsupported ELF ZIP fixture was rejected and no install controls were offered; both earlier verified copies and caches remained intact.
- A cold app restart restored the v0.5b phone loader and the saved installer package as v0.5b / Loader 1.8 without reimporting.

Physical Payload Manager transfer, remote file preservation and resulting PS5 startup still require the [physical testing checklist](../PS5_TESTING.md). Manager acceptance or a matching filename does not prove remote bytes or a loaded game menu. No physical results are claimed here.

## Private artifact

Local file: `artifacts/private-testing/LeonidaRemote-v0.4.0-ps5test-installer.apk` (20,342,849 bytes).

- Package: `dev.leonidaremote.ps5test`
- Version: `0.4.0-ps5test` / 400
- SHA-256: `1bb40c4c9f8cc5bf1c97fbceed32f825da71c0a957b56132ddaf63a7aef58180`

The earlier gameplay test APK was preserved. No APK, original release file or private signing key was committed, and no public release was created. The permanent Android signing configuration is unchanged.
