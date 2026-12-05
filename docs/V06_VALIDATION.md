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

The earlier 960×1920 and landscape bar check, and the invitation-link check, were not repeated in this run. The emulator exercise was not repeated for the community index fix. Favorites surviving an update, compatibility-pack install, and a physical PS5 session were not run.

## Private APK for this build

Ignored local file: `artifacts/private-testing/LeonidaRemote-v0.6.0-dev-ps5test.apk`.

- Package: `dev.leonidaremote.ps5test`
- Version: `0.6.0-dev-ps5test`, code `600`
- Size: `23,017,783` bytes
- SHA-256: `88a1f95ff42be9c83076619edbe6413d03c3a03071a704e688174f2df0337287`
- Private test certificate SHA-256: `5c1320bd5c05d8ccd3598fb9ece01d8ad45d3fe893203bddced36a3a7ba0417b`, the same debug certificate as RC2. APK v2 signature verified.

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

## Remaining release blockers and limits

- Physical installation/storage, preservation and confirmed same-version replacement for all three originals, selected-version startup, duplicate-launch prevention and interruptions.
- Physical v0.6 config/language migration and FTP preservation/readback. A translation in either legacy or modern location blocks template installation; the original loader owns migration.
- Actual private two-console ViceOnline host/join/password, session limits and connection behavior. Automatic host/join/leave/chat, keyboard forwarding and live session status have no validated production interface and remain unavailable. Live camera review is implemented and was not frame-tested on a device.
- Existing experimental v0.5b effects, Player/FTP/audio and actual production update-in-place validation remain pending.
- Teleport files support known name/author metadata only. Coordinate/game semantics, 3D previews, full structured XML editing and automatic console XML transfer remain unavailable.
- LHM1 runtime fields/links, separate wrap/livery lists, expanded bodyguard/walking controls, performance telemetry and browser/TV control await further verification. No unsupported live command is enabled.

Keep PR #5 unmerged and do not publish an APK or compatibility release until the required physical validation and review are complete.
