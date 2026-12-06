# LeonidaRemote 0.6.0-dev release validation

This is a private development candidate. It is not physically validated or published. No original loader, game, or ViceOnline session server was executed by automated tests. The only supported live command adapter remains the reviewed v0.4b1 adapter; v0.6 browsing and ViceOnline remain manual/read-only where documented.

## User-reported physical checks

The operator reported successful tests on an Android phone and PS5: private test APK install; automatic PS5 discovery and connection; ELF loader, Payload Manager, and ps5debug reachability; v0.6 import and payload transfer; Keep both preserving the v0.4b1 loader; both loader entries in Payload Manager; v0.6 Dashboard detection; character catalog browsing and universal favorites; the Online tab, session ID validation, invitation sharing, QR generation and image scanning; Community XML import/preview and backup/restore; v0.6 compatibility recognition; and expected development-build/unpublished-pack update messages. I did not independently repeat those physical tests in this session.

The operator also reported that v0.6 character, outfit, and other catalog choices cannot yet be applied remotely. This agrees with the independently reviewed absence of a v0.6 command adapter. Do not present v0.6 gameplay selections as working controls.

## Current computer-side results

| Check | Result |
| --- | --- |
| JVM protocol tests, with private original archives | 256 passed, 0 failed, 0 skipped |
| Python tests with private originals and pinned analysis dependencies | 135 passed, 0 failed, 0 skipped |
| Native host tests | 6 passed |
| Total | **397 passed, 0 failed, 0 skipped** |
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

## Index recovery and library preservation

A legal 1,200-record library with 40-character multibyte categories previously wrote a 524,391-byte JSON index while the reader accepted only 512 KiB. `CommunityStore` now writes a compact bounded index when JSON exceeds the limit. On opening a legacy JSON index up to 768 KiB, it validates and atomically rewrites the index within 512 KiB. Failed writes preserve the prior readable index. Automated tests reproduce the old size boundary, reopen the library, verify all 1,200 records after restart, and back up and restore the full library.

The original-archive regression is also covered: a phone ELF from v0.5b no longer replaces its saved ZIP at startup. The phone copy is imported only when it is a v0.4b1 original not already cached.

## Emulator observations

The Grok rehearsal used the `LeonidaRC_Clean` API 37 AVD at 1344 x 2992. It recorded an in-place RC2-to-development upgrade, preserved favorites/community/ViceOnline records, selected-version startup, offline operation, compatibility pack 4 install/restart/rollback, 1,200-file backup/restore, image QR review, invitation rejection cases, and all six navigation tabs. Pack rollback restored pack 3 while preserving the pack 4 high-water version.

In an independent ADB check, the installed `dev.leonidaremote.ps5test` package was downgraded to the preserved v0.5.0 RC2 APK, then updated in place to version code 600 without uninstalling. The version changed from `0.5.0-ps5test` to `0.6.0-dev-ps5test`, and the previously imported `LeonidaLoader_v0.5b.elf` remained visible. Grok's rehearsal supplied the earlier checks for the seeded favorites, Community Studio records, and ViceOnline records.

The live camera lifecycle was reviewed in source and camera permissions/navigation were exercised in rehearsal. **A camera frame was not pointed at a QR invitation**, so live-camera decode is not claimed. The screenshot automation in [Capture-ReadmeScreenshots.ps1](../tools/Capture-ReadmeScreenshots.ps1) captured 19 screenshots at 1344 x 2992; six ViceOnline and Community images were refreshed from the rebuilt APK and visually reviewed. The gallery contains only synthetic test IDs and community data. The emulator installed the APK with `adb install -r`; this does not establish PS5 behavior.

## Private test APK and signing

The new private candidate is `artifacts/private-testing/LeonidaRemote-v0.6.0-final-validation-ps5test.apk`, version `0.6.0-dev-ps5test`, code `600`, package `dev.leonidaremote.ps5test`, size 23,058,212 bytes, SHA-256 `29894bbb4fd525d1c0869434c453a43883eca481b493c5659177bd0b35640f1a`. It is debug/test signed with APK v2 certificate SHA-256 `5c1320bd5c05d8ccd3598fb9ece01d8ad45d3fe893203bddced36a3a7ba0417b`, matching the retained RC2 certificate. The prior APK and its checksum were not overwritten.

The production application ID remains `dev.leonidaremote`. Permanent signing configuration and certificate were not changed or regenerated. A production-signed update-in-place APK was not built: public repository Actions artifacts are readable by repository readers, so there is no safe private artifact channel prepared here. This remains a release blocker. The GitHub release workflow remains manual, restricted to `main`, and requires the `physical_ps5_validated` input. It rejects the current `0.6.0-dev` version. Do not set the production version to `0.6.0` or run publication until the physical checklist is complete.

## Remaining physical validation

- Install and update the permanently signed production application in place.
- Validate PS5 storage/Keep both/replacement behavior, interrupted installs, selected startup, duplicate-launch prevention, and original archive retention for v0.4b1, v0.5b, and v0.6.
- Transfer each supported community XML type through ftpsrv port 2121, preserve conflicting files, interrupt one transfer, and manually reload each destination in the original menu.
- Check v0.6 config/language paths and existing file preservation, plus physical FTP and Player audio behavior.
- Exercise supported v0.4b1 and experimental v0.5b effects on the supported PS5/game profile.
- Confirm one private two-console ViceOnline session and original session limits; the app must continue to present manual instructions without a verified companion API.
- Point a live camera at a synthetic invitation QR and verify it opens review only.
- Prepare a production-package update APK through a private signing process and check update-in-place over the permanently signed production app, including local data preservation.

Emulator results are not PS5 results. No release is ready for publication until these checks are recorded by the operator.
