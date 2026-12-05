# LeonidaRemote 0.6.0-dev release validation

This is a private development candidate. It is not physically validated or published. No original loader, game, or ViceOnline session server was executed by automated tests. The only supported live command adapter remains the reviewed v0.4b1 adapter; v0.6 browsing and ViceOnline remain manual/read-only where documented.

## Current computer-side results

| Check | Result |
| --- | --- |
| JVM protocol tests | 249 passed, 0 failed, 0 skipped |
| Python tests with private originals and pinned analysis dependencies | 135 passed, 0 failed, 0 skipped |
| Native host tests | 6 passed |
| Total | **390 passed, 0 failed, 0 skipped** |
| Android lint: Debug, PS5 Test, unsigned Release | 0 errors; 12 warnings and 4 informational findings per variant |
| Android builds | Debug, PS5 Test, and unsigned Release passed |
| GitHub PR #6 checks at `7bce0074c8319579f30e0fa7f6477ca7bed482a7` | Android debug and offline verification passed |
| Compatibility pack 4 | Pinned signature verified; profiles match reviewed built-ins; no v0.6 command adapter |

The lint warnings are reported by Android Lint for dependency age, WebView JavaScript, certificate trust handling, cleartext LAN configuration, and Compose state autoboxing. They were reviewed; none was introduced as an error by this release candidate. Reports are generated under `android/app/build/reports/` when the Android validation command is run.

Validation commands:

```powershell
cd android
./gradlew.bat test lint lintPs5Test lintRelease assembleDebug assembleRelease assemblePs5Test
cd ..
python -m unittest discover -s tests -v
wsl.exe make -C native test
```

The private source originals are read locally for optional evidence checks. They are not tracked or included in APKs.

## Index recovery and library preservation

A legal 1,200-record library with 40-character multibyte categories previously wrote a 524,391-byte JSON index while the reader accepted only 512 KiB. `CommunityStore` now writes a compact bounded index when JSON exceeds the limit. On opening a legacy JSON index up to 768 KiB, it validates and atomically rewrites the index within 512 KiB. Failed writes preserve the prior readable index. Automated tests reproduce the old size boundary, reopen the library, verify all 1,200 records after restart, and back up and restore the full library.

The original-archive regression is also covered: a phone ELF from v0.5b no longer replaces its saved ZIP at startup. The phone copy is imported only when it is a v0.4b1 original not already cached.

## Emulator observations

The Grok rehearsal used the `LeonidaRC_Clean` API 37 AVD at 1344 x 2992. It recorded an in-place RC2-to-development upgrade, preserved favorites/community/ViceOnline records, selected-version startup, offline operation, compatibility pack 4 install/restart/rollback, 1,200-file backup/restore, image QR review, invitation rejection cases, and all six navigation tabs. Pack rollback restored pack 3 while preserving the pack 4 high-water version.

In an independent ADB check, the installed `dev.leonidaremote.ps5test` package was downgraded to the preserved v0.5.0 RC2 APK, then updated in place to version code 600 without uninstalling. The version changed from `0.5.0-ps5test` to `0.6.0-dev-ps5test`, and the previously imported `LeonidaLoader_v0.5b.elf` remained visible. Grok's rehearsal supplied the earlier checks for the seeded favorites, Community Studio records, and ViceOnline records.

The live camera lifecycle was reviewed in source and camera permissions/navigation were exercised in rehearsal. **A camera frame was not pointed at a QR invitation**, so live-camera decode is not claimed. The screenshot automation in [Capture-ReadmeScreenshots.ps1](../tools/Capture-ReadmeScreenshots.ps1) generated 19 screenshots from this private PS5 Test APK at 1344 x 2992 and 360 dpi. The README gallery was visually reviewed. The live camera lifecycle was reviewed in source, but a camera frame was not pointed at a QR invitation.

## Private test APK and signing

The candidate is version `0.6.0-dev`, code `600`; the private package is `dev.leonidaremote.ps5test`. It is debug-signed and cannot replace the permanently signed production package. The observed test-certificate SHA-256 is `5c1320bd5c05d8ccd3598fb9ece01d8ad45d3fe893203bddced36a3a7ba0417b`, matching the retained RC2 signing identity.

The production application ID remains `dev.leonidaremote`. Permanent signing configuration and certificate were not changed or regenerated. The GitHub release workflow remains manual, restricted to `main`, and requires the `physical_ps5_validated` input. It rejects the current `0.6.0-dev` version. Do not set the production version to `0.6.0` or run publication until the physical checklist is complete.

## Remaining physical validation

- Install and update the permanently signed production application in place.
- Validate PS5 storage/Keep both/replacement behavior, interrupted installs, selected startup, duplicate-launch prevention, and original archive retention for v0.4b1, v0.5b, and v0.6.
- Check v0.6 config/language paths and existing file preservation, plus physical FTP and Player audio behavior.
- Exercise supported v0.4b1 and experimental v0.5b effects on the supported PS5/game profile.
- Confirm one private two-console ViceOnline session and original session limits; the app must continue to present manual instructions without a verified companion API.
- Point a live camera at a synthetic invitation QR and verify it opens review only.

Emulator results are not PS5 results. No release is ready for publication until these checks are recorded by the operator.
