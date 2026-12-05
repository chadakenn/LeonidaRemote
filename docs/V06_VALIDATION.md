# v0.6.0-dev / Leonida v0.6 validation

This build is **not physically validated and is not published**. No original loader or session server was executed. Original archives remain private. Main has not been merged. The v0.5.0 RC2 private APK remains the fallback and was not replaced.

## v0.6.0-dev automated checks

| Check | Result |
| --- | --- |
| JVM protocol tests, with all three private originals available | 243 passed, 0 failed, 0 skipped |
| Python suites, with private originals available | 135 passed, 0 failed, 2 skipped |
| Native host tests under WSL | 6 passed |
| Debug, PS5 Test, and release Android lint | 0 errors; 12 warnings and 4 informational findings per variant |
| Android builds | Debug, unsigned release, and PS5 Test passed |

The two skipped Python tests need the optional pinned analysis dependencies and do not change reviewed command mappings. Lint warnings are existing dependency, cleartext, and trust-manager findings plus newer-dependency notices for the camera libraries. No lint error was introduced.

Emulator check on the existing LeonidaRC_Clean AVD, API 37, with the viewport overridden to 960×1920 at 480 dpi (320 dp wide) and then to landscape 1920×960:

- The bottom bar shows Setup, Dashboard, Payloads, Mods, Online, and Updates. All six labels are fully visible, with gaps between them, in the purple and cyan theme. Online uses the groups icon.
- Online opens the ViceOnline hub. The manual-connection guidance is on screen. Host, Join, Leave, Status, and Send chat are present and disabled.
- Mods still opens Community Studio and does not list a ViceOnline Hub button.
- `leonidaremote://vice/join?v=1&id=123456` opened the Online tab on Join review and said the invitation was ready and nothing connected. The same link sent again still opened review. A link with an extra `password` query was rejected and did not claim a connection.
- When both `dev.leonidaremote` and `dev.leonidaremote.ps5test` are installed, Android shows an Open With chooser for the custom scheme. The handler itself was checked by delivering the intent to the debug activity.

Live camera frames, Community Studio clicks, and the IPL list were not exercised on the emulator in this run. Invitation QR luminance, community XML, backup, and the 1,729-row catalog were covered by the JVM tests, including 1,689 distinct records and 40 repeated rows that stay in every group.

## Private APK for this build

Ignored local file: `artifacts/private-testing/LeonidaRemote-v0.6.0-dev-ps5test.apk`.

- Package: `dev.leonidaremote.ps5test`
- Version: `0.6.0-dev-ps5test`, code `600`
- Size: `23,016,764` bytes
- SHA-256: `29039e3656de812e2b32f37efd9ff4c7c4b9fcc744fb113245ceb6191cb79e0c`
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
