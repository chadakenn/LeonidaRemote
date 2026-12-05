# v0.6.0-dev / Leonida v0.6 validation

This build is **not physically validated and is not published**. No original loader or session server was executed. Original archives remain private. Main has not been merged. The v0.5.0 RC2 private APK remains the fallback and was not replaced.

## v0.6.0-dev automated checks

| Check | Result |
| --- | --- |
| JVM protocol tests, with all three private originals available | 248 passed, 0 failed, 0 skipped |
| Python suites, with private originals available | 135 ran, 0 failed, 2 skipped |
| Native host tests under WSL | 6 passed |
| Debug, PS5 Test, and release Android lint | 0 errors; 12 warnings and 4 informational findings per variant |
| Android builds | Debug, unsigned release, and PS5 Test passed |

The two skipped Python tests need the optional pinned analysis dependencies and do not change reviewed command mappings. Protocol tests cover the community index fix: Codex's 1,200-file organization case stays readable, a maximum library reopens after restart, a refused write keeps the previous index, and an older oversized index is rewritten on open. Lint is unchanged from the previous 0.6.0-dev run: 12 warnings and 4 informational findings, 0 errors, on debug, PS5 Test, and release. Five GradleDependency warnings predate this branch. The three warnings added since RC2 are `androidx.camera:camera-camera2`, `camera-lifecycle`, and `camera-view` 1.4.1, for which lint offers 1.7.0. Those libraries stay on 1.4.1. The notice says the older version remains usable, and this pass does not take the 1.7.0 bump. The other warnings are the existing JavaScript, trust-manager, and cleartext findings.

Emulator check on LeonidaRC_Clean, API 37, at the AVD's 1344×2992 viewport and 480 dpi, using the debug package `dev.leonidaremote`:

- Community Studio opened from Mods. Search accepted `garage`. The Favorites and Outfits chips switched on, and Newest was selected. A `text/xml` view of a synthetic Favorites file saved it. The detail showed Synthetic, author A, one model entry, and the original favorites destination. Add favorite changed to Remove favorite. The library then showed one starred file.
- The private v0.6 ZIP was imported through the document picker. Mods then showed Leonida v0.6 and IPLs and interiors.
- The IPL browser showed 1,729 labels in 11 groups and said the 40 repeated records stay in every group. Repeated narrowed the list to 80 matches. Search for `Trash` with Repeated on showed 2 matches for Street Trash III city. The row said it is also listed in Minigames, group membership is kept, and undecoded fields are not coordinates or load commands. Original IPL Menu stayed a label, not a load command.
- The Online tab still opens the ViceOnline hub. Host, Join, Leave, Status, and Send chat stayed disabled. The six-tab bar remained Setup, Dashboard, Payloads, Mods, Online, and Updates.
- Live camera asked for permission. Don't allow showed "Camera permission is off" and Close camera, with no preview. After the permission was granted, the scanner showed the review prompt and did not connect. Back returned to the hub. Rotation recreated the activity, closed the scanner, and left the hub on screen without a system ANR. No invitation QR was placed in front of the camera, so a live frame was not decoded.

The earlier 960×1920 and landscape bar check was not repeated in that index-fix run. The release rehearsal below records the RC2-to-v0.6 upgrade, compatibility pack 4, the maximum Community Studio library, invitation links, and the archive-guard cold start. A physical PS5 session was not run.

## Private APK for this build

Ignored local file: `artifacts/private-testing/LeonidaRemote-v0.6.0-dev-ps5test.apk`.

- Package: `dev.leonidaremote.ps5test`
- Version: `0.6.0-dev-ps5test`, code `600`
- Size: `23,017,783` bytes
- SHA-256: `65c902e0307d27112fc2aee861bba01cf6161d43354c0b00ae685971952ad9c9`
- Private test certificate SHA-256: `5c1320bd5c05d8ccd3598fb9ece01d8ad45d3fe893203bddced36a3a7ba0417b`, the same debug certificate as RC2. APK v2 signature verified.
- The upgrade observations below used the previous bytes of this same path, SHA-256 `88a1f95ff42be9c83076619edbe6413d03c3a03071a704e688174f2df0337287`, before the archive-guard rebuild replaced the local file.

This is a debug-signed private test package. It is not a public release. Permanent production signing is unchanged. The RC2 fallback remains `artifacts/private-testing/LeonidaRemote-v0.5.0-v06-rc2-ps5test.apk`, package `dev.leonidaremote.ps5test`, version `0.5.0-ps5test`, code `500`, size `20,864,120`, SHA-256 `519be4998672453c87013bab6a2d0544a55b09c707c50b8e227db2c7191377aa`.

## v0.5.0 RC2 automated checks

| Check | Result |
| --- | --- |
| JVM protocol tests, with all three private originals available | 237 passed, 0 failed, 0 skipped |
| Python suites, with private originals and existing pinned analysis dependencies | 132 passed, 0 failed, 0 skipped |
| Native host tests under existing WSL toolchain | 6 passed |
| Total | **375 passed** |
| Debug, release and PS5 Test Android lint | 0 errors; 9 warnings and 4 informational findings per variant |
| Android builds | Debug, unsigned release and PS5 Test passed |
| Git whitespace and tracked/pending file audit | Passed |
| APK contents audit | Passed; unchanged AndroidX native libraries and Kotlin runtime helper matched the previous private candidate |
| Compatibility pack 4 | Pinned RSA signature verified; three profiles match reviewed built-ins; no v0.6 command adapter |

The final Android command was `gradlew.bat -p android test lint lintPs5Test lintRelease assembleDebug assembleRelease assemblePs5Test`, with the existing Java 17 toolchain and `LEONIDA_RESOURCES` pointing to the user's private originals. Windows' trusted certificate store resolved the local Java TLS trust issue without disabling certificate verification. Python used `python -m unittest discover -s tests -v`; native validation used `make -C native test` in WSL.

Coverage includes exact archive/loader recognition and normalized caches; rejection of modified loaders; three-version cache selection and installer behavior; retained v0.4b1/v0.5b guards; modern config backup paths; signed packs; shared/scoped favorite identities; LHM1 range/label validation; strict invitation parsing; generated QR round-trips and rejected hostile QR content; local-record restarts; malformed XML, DTD/entities, bad hashes, capacities, coordinates, attachment cycles and damaged saved files. These are static or synthetic checks, not console results.

## Emulator observations

Android API 37, existing clean-test AVD, 1080 × 1920 viewport. The private app updated in place with its previous test signing identity; existing original caches and favorites remained.

- Host/join pages, expandable instructions, explicit unavailable status and Android keyboard entry were exercised.
- A valid custom invitation deep link opened for review. An extra query field was rejected with no connection claim.
- Android sharing exposed only the synthetic ID link. No recipient was selected or message sent.
- A generated invitation QR was captured, selected through Android's photo picker, and decoded to the expected ID. The UI reported review readiness, not connection success.
- With Wi-Fi and mobile data disabled, invitations reopened after force-stop and saved reconnect notes remained visible. The prior connectivity state was restored afterward.
- Community Studio accepted a valid synthetic XML, previewed metadata, saved a favorite, exported identical bytes by SHA-256 and opened the XML share sheet. A DTD/entity attack was rejected and the saved file remained intact.
- The Android SAX provider difference was found during this test and fixed before retesting valid/malicious imports. Explicit limits and external-entity protections remain enforced.
- The exact v0.6 ZIP imported while offline. All 1,729 IPL/interior labels in 11 groups appeared. A version-scoped favorite saved and reopened from the Favorites hub.
- Previous favorites stayed stored; two verified shared favorites were available under v0.6, while version-specific entries stayed disabled. Adding an IPL favorite increased the available count to three.
- The final staged APK restored the selected v0.6 original and favorite count after restart while still offline. A version-2 teleport fixture opened as metadata with the explicit warning that coordinates and original-menu acceptance are unverified.
- RC2 treats every explicit invitation as a review event: reopening the identical link from the Hub returned to Join review. An edited ID survived configuration rotation without replaying the old invitation. These checks also exercised the physical 1344 × 2992 viewport and landscape.
- The installed final RC2 APK's SHA-256 matched the staged candidate. RC1 remains preserved separately.

These observations are not a complete device matrix or a physical PS5 session test. Camera scanning is not implemented; QR scanning reads selected images.

## Private APK

Ignored local file: `artifacts/private-testing/LeonidaRemote-v0.5.0-v06-rc2-ps5test.apk`.

- Package: `dev.leonidaremote.ps5test`
- Version: `0.5.0-ps5test`, code `500`
- Size: `20,864,120` bytes
- SHA-256: `519be4998672453c87013bab6a2d0544a55b09c707c50b8e227db2c7191377aa`
- Private test certificate SHA-256: `5c1320bd5c05d8ccd3598fb9ece01d8ad45d3fe893203bddced36a3a7ba0417b`, matching the previous candidate. APK v2 signature verified.

This is the separate debug-signed private test package. Permanent production signing configuration and external keys remain unchanged. Production release output is unsigned locally and unpublished. The existing public signing workflow retains its physical-validation gate.

## Release rehearsal

Emulator LeonidaRC_Clean, API 37, 1344×2992 at 480 dpi, package `dev.leonidaremote.ps5test`. These are emulator observations. They are not a physical PS5 session.

### Upgrade from RC2

The RC2 package `519be4998672453c87013bab6a2d0544a55b09c707c50b8e227db2c7191377aa` was installed over a seeded phone. RC2 showed favorites Rehearsal God and Rehearsal Anim, community file Kept File, ViceOnline session 42 "Kept session", and friend Rehearsal Friend.

During that RC2 launch, `restoreOriginalRelease` re-imported the phone's v0.5b loader because v0.4b1 was not cached. The seeded v0.5b ZIP, 3,803,346 bytes, SHA-256 `b4376a833819cbf86d46fc231f4d1d57edd369364d8d547d2144ffbb4a71766b`, was replaced by the extracted loader, 9,913,616 bytes, SHA-256 `7e9e78eef279ffd912852583ba4f0bc6176b4fad316f711b807663427a871338`. The recognized release stayed Leonida v0.5b.

The in-place upgrade to the pre-fix v0.6 APK kept the RC2-readable records. Favorites preferences stayed SHA-256 `324f2b5d78ddc5257dba7982fcda147c509baa84ef1bee55c0fad01cebe1a946`. Vice `local.json` stayed SHA-256 `5c7fc24d017550d86edc12ba9857076116eeaa5b8c2cc03b4b6e7ca9402861f5` (172 bytes). The community XML `731f07b5a9886355cbc2fba15ccd6dff3854408edcb8978b25263b5975e5f743` stayed until the later maximum restore, which kept that file. Mods showed Leonida v0.5b, Favorites · 2, and Community Studio. Online showed the saved session and friend. The six tabs were present. The stored loader bytes were unchanged by that upgrade.

### Archive guard

`OriginalReleaseStore.retainLegacyFavoriteSource` ignores a phone loader unless it is an uncached v0.4b1 original. Protocol tests after the change: 249 passed, 0 failed, 0 skipped, including `phoneLoaderDoesNotReplaceASavedArchiveUnlessItIsLegacyV04b1`. Python and native suites were not re-run for this Kotlin-only change. Lint was not re-run after it. The PS5 Test APK above was assembled from this change.

On the emulator, with the app force-stopped, the v0.5b ZIP was written back to the loader-hash path and the v0.5b phone ELF remained at `files/imports/LeonidaLoader_v0.5b.elf`. Cold start `TotalTime` was 3385 ms. After Mods showed Leonida v0.5b and Favorites · 2, the ZIP was still 3,803,346 bytes, SHA-256 `b4376a833819cbf86d46fc231f4d1d57edd369364d8d547d2144ffbb4a71766b`, with its previous timestamp. `selected.sha256` was still the loader hash. No v0.4b1 original was added. The first UI dump met a System UI "isn't responding" dialog. The app process stayed up, the crash buffer was empty, and Wait returned the app.

### Compatibility pack 4

Local import activated pack 4. The Updates page said "Compatibility pack 4 is verified and available offline." and "Verified compatibility pack activated." Airplane mode, force-stop, and restart kept the offline sentence. Rollback said "Compatibility pack 3 is verified and available offline." and "Previous verified compatibility pack restored." The pack index then had active `d67d71084d573cb43b7101ef80fa8849cdcc4c5ede3da419531381d82f5743a9` and `highestVersion` 4. The selected original stayed v0.5b, so this screen did not show new v0.6 commands. `preparedPack4VerifiesAndDoesNotEnableV06Commands` covers the adapter.

### Community Studio capacity

Restoring a 1,200-file backup while Kept File already held one model-favorite slot reported "Restore merged 1199 new files, recognized 0 duplicates, and rejected 1. Existing files were not deleted." The library then had 1,200 XML files plus `index.json`. The index was 250,433 bytes of JSON, under 512 KiB. Search for FindMeKeep, with the keyboard closed, showed that starred file and "1 files shown." The backup control wrote "Library backup written. It contains your saved XML and local organization." The saved zip was 416,787 bytes, with 1,201 entries, 1,200 XML files, and both Kept File and FindMeKeep. The search box did not limit the backup. Both named files were visible after process death. A second restore of the same zip, and the extra one-file zip, were not repeated on device.

### Invitations and tabs

With the keyboard closed, Setup, Dashboard, Payloads, Mods, Online, and Updates each opened. Valid `id=42`, delivered twice, showed "Invitation ready for review. Nothing connected." and "Valid invitation ID: 42. Console acceptance and availability are unverified." The second delivery reached the running instance. `id=00042`, `id=4294967296`, `id=42` with a password field, and version 2 each showed "Invitation rejected. Use a LeonidaRemote invitation with a decimal session ID." The valid invitation image showed "QR invitation ready for review. Nothing connected." Further images from that batch ended on "That image has no supported invitation QR code." Separate notes for each extra image were not captured. Nothing connected. The live camera was not pointed at a QR code in this rehearsal.

### Emulator timing and memory

These figures include adb and UI-dump waits. They are upper bounds, not in-app timers.

| Observation | Result |
| --- | --- |
| RC2 cold start, then relaunch | 1843 ms, then 2014 ms |
| First v0.6 cold start | 1876 ms |
| Offline relaunch with pack 4 cached | 2316 ms |
| Cold start while the large library was still being recognized | 5556 ms to first frame |
| Three later cold starts with the 1,200-file library | 3059 ms, 3092 ms, 3134 ms |
| Archive-guard cold start | 3385 ms |
| Animation catalog, 70,119 entries | Visible within a 5297 ms bound that includes a 2 s sleep. First page "70119 matches · 1–50" |
| Animation search `yoga` | "20 matches · 1–20" within a 9840 ms bound |
| Community library open | Visible on the first poll, about 4109 ms including a 700 ms sleep |
| Memory with the animation catalog loaded | TOTAL PSS 188,820 KB, Java heap 71,608 KB, native heap 28,760 KB, TOTAL RSS 319,868 KB, swap 0. One sample |
| Idle after cold start, before a catalog | TOTAL PSS 144,905 KB, TOTAL RSS 268,164 KB, swap 0 |

Close-during-init was not timed separately.

## Remaining release blockers and limits

- Physical installation/storage, preservation and confirmed same-version replacement for all three originals, selected-version startup, duplicate-launch prevention and interruptions.
- Physical v0.6 config/language migration and FTP preservation/readback. A translation in either legacy or modern location blocks template installation; the original loader owns migration.
- Actual private two-console ViceOnline host/join/password, session limits and connection behavior. Automatic host/join/leave/chat, keyboard forwarding and live session status have no validated production interface and remain unavailable. Live camera review is implemented and was not frame-tested on a device.
- Existing experimental v0.5b effects, Player/FTP/audio and actual production update-in-place validation remain pending.
- Teleport files support known name/author metadata only. Coordinate/game semantics, 3D previews, full structured XML editing and automatic console XML transfer remain unavailable.
- LHM1 runtime fields/links, separate wrap/livery lists, expanded bodyguard/walking controls, performance telemetry and browser/TV control await further verification. No unsupported live command is enabled.

Keep PR #6 unmerged and do not publish an APK or compatibility release until the required physical validation and review are complete.
