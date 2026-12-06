# LeonidaRemote 0.6.0-dev release validation

This is a private development candidate. It is not physically validated or published. No original loader, game, or ViceOnline session server was executed by automated tests. The only supported live command adapter remains the reviewed v0.4b1 adapter; v0.6 browsing and ViceOnline remain manual/read-only where documented.

## User-reported physical checks

The operator reported successful tests on an Android phone and PS5: private test APK install; automatic PS5 discovery and connection; ELF loader, Payload Manager, and ps5debug reachability; v0.6 import and payload transfer; Keep both preserving the v0.4b1 loader; both loader entries in Payload Manager; v0.6 Dashboard detection; character catalog browsing and universal favorites; the Online tab, session ID validation, invitation sharing, QR generation and image scanning; Community XML import/preview and backup/restore; v0.6 compatibility recognition; and expected development-build/unpublished-pack update messages. I did not independently repeat those physical tests in this session.

The operator also reported that v0.6 character, outfit, and other catalog choices cannot yet be applied remotely. This agrees with the independently reviewed absence of a v0.6 command adapter. Do not present v0.6 gameplay selections as working controls.

## Current computer-side results

| Check | Result |
| --- | --- |
| JVM protocol tests, with private original archives | 258 passed, 0 failed, 0 skipped |
| Python tests with private originals and pinned analysis dependencies | 135 passed, 0 failed, 0 skipped |
| Native host tests | 6 passed |
| Total | **399 passed, 0 failed, 0 skipped** |
| Android lint: Debug | 0 errors; 12 warnings, 4 informational findings |
| Android lint: PS5 Test and unsigned Release | 0 errors; 9 warnings, 4 informational findings per variant |
| Android builds | Debug, PS5 Test, and unsigned Release passed |
| Compatibility pack 4 | Pinned signature verified; profiles match reviewed built-ins; no v0.6 command adapter |

Lint warnings report older dependencies, WebView JavaScript, permissive certificate trust for the console transport, cleartext local-network communication, and Compose state autoboxing. These are existing implementation constraints reviewed in this pass; they remain explicit warnings. There were no lint errors. Reports are generated under `android/app/build/reports/`.

Validation commands:

```powershell
cd android
./gradlew.bat test lint lintPs5Test lintRelease assembleDebug assembleRelease assemblePs5Test
cd ..
python -m unittest discover -s tests -v
wsl.exe make -C native test
```

The private source originals are read locally for optional evidence checks. They are not tracked or included in APKs.

The 2026-12-06 continuation preserved the existing implementation and six refreshed screenshots. Two additional transfer regressions cover interrupted uploads/refused renames and destination names reserved by directories or symbolic links. The first local run hit Windows `AccessDeniedException` during an atomic temporary-index replacement; the complete JVM rerun passed all 258 tests, including the 1,200-record organization/restart/backup/restore regression. No storage behavior was weakened to obtain that result. Python (135) and native (6) were rerun successfully with the existing toolchains and private originals. No command adapter, reviewed profile, gameplay address, or publication gate was changed.

## Index recovery and library preservation

A legal 1,200-record library with 40-character multibyte categories previously wrote a 524,391-byte JSON index while the reader accepted only 512 KiB. `CommunityStore` now writes a compact bounded index when JSON exceeds the limit. On opening a legacy JSON index up to 768 KiB, it validates and atomically rewrites the index within 512 KiB. Failed writes preserve the prior readable index. Automated tests reproduce the old size boundary, reopen the library, verify all 1,200 records after restart, and back up and restore the full library.

The original-archive regression is also covered: a phone ELF from v0.5b no longer replaces its saved ZIP at startup. The phone copy is imported only when it is a v0.4b1 original not already cached.

## Emulator observations

The Grok rehearsal used the `LeonidaRC_Clean` API 37 AVD at 1344 x 2992. It recorded an in-place RC2-to-development upgrade, preserved favorites/community/ViceOnline records, selected-version startup, offline operation, compatibility pack 4 install/restart/rollback, 1,200-file backup/restore, image QR review, invitation rejection cases, and all six navigation tabs. Pack rollback restored pack 3 while preserving the pack 4 high-water version.

In an independent ADB check, the installed `dev.leonidaremote.ps5test` package was downgraded to the preserved v0.5.0 RC2 APK, then updated in place to version code 600 without uninstalling. The version changed from `0.5.0-ps5test` to `0.6.0-dev-ps5test`, and the previously imported `LeonidaLoader_v0.5b.elf` remained visible. Grok's rehearsal supplied the earlier checks for the seeded favorites, Community Studio records, and ViceOnline records.

The live camera lifecycle was reviewed in source and camera permissions/navigation were exercised in rehearsal. **A camera frame was not pointed at a QR invitation**, so live-camera decode is not claimed. The screenshot automation in [Capture-ReadmeScreenshots.ps1](../tools/Capture-ReadmeScreenshots.ps1) captured 19 screenshots at 1344 x 2992; six ViceOnline and Community images were refreshed from the rebuilt APK and visually reviewed. The gallery contains only synthetic test IDs and community data. The emulator installed the APK with `adb install -r`; this does not establish PS5 behavior.

## Private test APK and signing

The final local private candidate is `artifacts/private-testing/LeonidaRemote-v0.6.0-release-ready-ps5test.apk`, version `0.6.0-dev-ps5test`, code `600`, package `dev.leonidaremote.ps5test`, SHA-256 `ec3e36b1daf6a5127332f0a89b3e700745198794fc0305ab4b9e6c6d8a9567cb`. APK v2 verification passed with debug/test certificate SHA-256 `5c1320bd5c05d8ccd3598fb9ece01d8ad45d3fe893203bddced36a3a7ba0417b`, matching retained RC2. The complete local Gradle command above passed, including all three builds and lint variants. The emulator accepted `adb install -r` and reported a successful cold launch (10,432 ms adb TotalTime); no uninstall or data clearing was performed. This is an emulator startup check, not a gameplay timing measurement. Previous APKs and checksums were preserved.

The production-signed candidate is `artifacts/private-testing/LeonidaRemote-v0.6.0-production-update-candidate.apk`, size 16,020,786 bytes, SHA-256 `b79dbc436db97107e404da1a7446254a7ea2f1a3af27aeb7ec480d223d90025a`. Package/version/code are `dev.leonidaremote` / `0.6.0-dev` / `600`. APK v2/v3 verification passed locally and its certificate matched the existing `ANDROID_RELEASE_CERT_SHA256` repository variable. The key, password, alias, and pinned signing certificate were not regenerated or changed.

[Signing-only Actions run 47633541777](https://github.com/chadakenn/LeonidaRemote/actions/runs/47633541777) passed on source commit `a7cd018c7dc4645be51bd9ce640d03276cdcd514`. It tested/built the release APK, signed with the existing credentials, verified the pinned certificate, and uploaded only an authenticated CMS AES-256-GCM encrypted artifact with one-day retention. The separate encryption private key stayed local. Local full-APK encryption/decryption preserved bytes, and modified ciphertext was rejected. The downloaded candidate was authenticated/decrypted and its signature, package/version/code and checksum checked locally. Offline CI run `47633546729` also passed. Private-original checks are supplied by the local tests, not assumed from CI.

Production update-in-place on the operator's phone remains untested. Follow [SIGNING.md](SIGNING.md) and the physical checklist without uninstalling the existing production app. The GitHub publication workflow remains manual, restricted to `main`, and requires `physical_ps5_validated`; it rejects `0.6.0-dev`. No release, tag, main merge, or plaintext signed Actions artifact was created. Do not set production version `0.6.0` or run publication until physical validation is recorded.

## Remaining physical validation

- Install and update the permanently signed production application in place.
- Validate PS5 storage/Keep both/replacement behavior, interrupted installs, selected startup, duplicate-launch prevention, and original archive retention for v0.4b1, v0.5b, and v0.6.
- Transfer each supported community XML type through ftpsrv port 2121, preserve conflicting files, interrupt one transfer, and manually reload each destination in the original menu.
- Check v0.6 config/language paths and existing file preservation, plus physical FTP and Player audio behavior.
- Exercise supported v0.4b1 and experimental v0.5b effects on the supported PS5/game profile.
- Confirm one private two-console ViceOnline session and original session limits; the app must continue to present manual instructions without a verified companion API.
- Point a live camera at a synthetic invitation QR and verify it opens review only.
- Use the prepared production-package APK to check update-in-place over the permanently signed production app, including local data preservation.

Emulator results are not PS5 results. No release is ready for publication until these checks are recorded by the operator.
