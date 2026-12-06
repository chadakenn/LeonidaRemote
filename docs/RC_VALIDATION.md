> Historical v0.4.0 candidate evidence. Current work is recorded in [v0.6 validation](V06_VALIDATION.md).

# v0.4.0 release candidate validation

Validated locally on 2026-12-04. This candidate is ready for the remaining physical PS5 checks, not public publication. No physical installation, startup, gameplay or audio success is claimed.

## Automated checks

| Check | Result |
| --- | --- |
| JVM tests | 216 passed, no failures or skips, with both private originals available locally |
| Python tests | 125 passed and 2 skipped. The skips are the optional pinned analysis-dependency checks. Original ZIP analysis ran |
| Native host tests | 6 passed; host build uses warnings as errors |
| Android variants | Private PS5 Test APK rebuilt for this integration. Debug and unsigned release were built for the previous candidate |
| Android lint | No errors; 9 warnings and 4 informational findings |
| Release file audit | Tracked/pending files and pending-history blobs checked; no prohibited artifacts or recognized credentials found |

The retained lint warnings concern five pinned dependency versions, JavaScript required by the restricted manager view, two unused FTPS trust-manager implementations in Commons Net, and intentional LAN cleartext configuration. Automatic backup and device-transfer exclusions are now explicit. Dependency upgrades are outside this candidate's scope.

Installer coverage includes the reported cross-version duplicate collision, original filenames and keep-both mode on the HTTP wire, explicit same-version replacement, changed targets, missing/new inventory entries, preservation failures, modified originals and a connection lost after the server stores the upload. A failed or inconclusive mutation is never automatically resent or launched. Later explicit inspection can recognize the existing entry without another upload.

GitHub offline verification passed. The first Android CI attempt exhausted retries on Maven Central HTTP 429 responses. GitHub Actions now uses the documented [Cloud Storage Maven Central mirror](https://storage-download.googleapis.com/maven-central/index.html), with dependency versions and normal build failure checks unchanged. The same repository configuration was validated locally across all Android variants.

## Emulator checks

Two API 37 emulator installations were used: an existing private test installation updated in place, and a separate clean installation. Existing production app data was not cleared.

- A 21-view sweep covered the main tabs, v0.5b Player and vehicle settings, Player library, all ten catalog views, and the weapon, paired-animation and patch views.
- A further 16-view v0.4b1 sweep covered live settings, Radio, saved configuration and its existing studios. Settings and Diagnostics also opened successfully.
- Catalog stars, removal, favorite search and reopening were exercised. Favorites survived process restarts and the private APK update. Saving a setting did not grant story-mode consent or execute a command.
- With network access disabled, importing v0.4b1 selected its existing UI automatically. A verified shared garment favorite remained available and reopened; v0.5b-only identities stayed labeled and disabled.
- A clean ZIP inspection rejected a synthetic modified loader. The genuine v0.4b1 ZIP displayed loader 1.7, its canonical filename, default Keep both and a disabled disconnected install action. Both originals have automated archive and installation coverage.
- Signed pack 3 imported offline and restored after a process restart. Its signature was independently checked with OpenSSL and its profiles match the bundled reviewed profiles. Corruption, downgrade, cache recovery and rollback have JVM coverage.
- No LeonidaRemote crash was observed. UI automation itself encountered service contention during overlapping hierarchy reads; those checks were rerun sequentially. Representative PSS samples were approximately 195-197 MiB, not a peak-memory or gameplay-performance measurement.

## Candidate artifacts

The private APK is local and ignored by Git:

`artifacts/private-testing/LeonidaRemote-v0.4.0-rc-ps5test.apk`

- Package: `dev.leonidaremote.ps5test`
- Version: `0.4.0-ps5test`, code 400
- Size: 20,351,806 bytes
- SHA-256: `929bcadc0063e514ec38beb3d1396a4d3b965005de0863f5a5395364d5d37808`
- Rebuilt after integrating the remaining audit fixes: duplicate filenames are not auto-selected, an upload is confirmed only for the expected slot, filename-only preservation is unverified, parsed catalogs are cached, and a future vehicle-part-shaped table stays unsupported.
- Debug-signed for side-by-side testing. The emulator observations above were recorded for the previous private APK and were not repeated for this rebuild. No physical PS5 result is claimed.

The reviewed data-only compatibility pack is prepared at `compatibility/packs/v3/compatibility-pack.json`, with a canonical local publication copy under `artifacts/private-testing/compatibility-v3/`. Pack SHA-256: `7dcc33dceb37496165831ed80776abc1ff75f0cb1fab6d14b093e0be2113ecfe`. Preparation does not publish it.

Production remains `dev.leonidaremote`, version `0.4.0`, code 400. The published v0.3.0 APK's permanent certificate matches the existing repository certificate pin. The signing configuration and key were preserved. An actual production-signed v0.4.0 in-place update has not been performed; verify it after the gated signing workflow runs. The private side-by-side APK does not replace production.

## Review and remaining gates

PR #3's changes were already integrated as equivalent cherry-picks and extended with verified cross-release identities. PR #4's documentation commit `70cc7832b0c19cefb3c8f78a4ef65c5171f25806` is merged into this feature branch. Useful research from `feature/v05b-analysis` was independently checked and incorporated without reverting newer profiles or enabling unverified transports. PRs #3, #4 and #5 had no inline review threads at this review.

Complete the [physical PS5 checklist](PS5_TESTING.md), especially keeping both loaders, confirmed same-version replacement, interruption recovery, matching selected-version startup without duplicate launches, configuration preservation, and the seven experimental settings. Payload Manager has no remote content-hash API: an inventory match is not remote byte verification. Gameplay effects, console FTP/Player behavior and audio remain unverified.

The public release workflow requires main and an explicit completed-physical-validation input. No main merge, public APK or pack publication was performed. Historical milestone reports are kept under [development](development/V040_INSTALLER_CONFLICT_FIX.md); this document supersedes their older artifact names and test totals.
