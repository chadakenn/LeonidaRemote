# Physical PS5 testing checklist

The short v0.6.0 session below is the release pass. The later sections keep the longer v0.4.0 and v0.5b regression lists. Automated tests and an emulator cannot verify gameplay, audio output, a PS5 FTP server, or the live debugger's memory mappings. No physical results are claimed here.

## v0.6.0 session

Complete this pass on one supported console before the longer lists. Record the commit, the installed package, and the original release under test. Keep logs, console addresses, pairing details, private keys, and game content out of public reports.

### Prepare

- [ ] Use offline story mode on the supported profile PPSA38500 / 01.002.001. Start with the original mod and no unrelated patches. Use a disposable story-mode session.
- [ ] Install the private ps5test package beside the permanent app. It is `dev.leonidaremote.ps5test` and keeps its own imports, connection settings, and favorites.
- [ ] Import the exact original you will run. After a phone restart, Mods must still name that same release. A phone copy of another release must leave the saved archive in place.

### Install and startup

- [ ] With an older original already stored, import v0.6 and install with Keep both. Both filenames remain, and startup selects v0.6.
- [ ] Replacement stays unavailable until its confirmation is checked, and it targets only the selected version.
- [ ] Restart the phone. The selected original starts once. The other stored original is left in place. An already identified menu is left running.
- [ ] A modified loader or malformed ZIP fails inspection before any transfer.

### Online, Community Studio, and IPL

- [ ] Open all six tabs: Setup, Dashboard, Payloads, Mods, Online, Updates.
- [ ] On Online, phone-controlled hosting, joining, leaving, live status, and chat remain unavailable. The Host/Join pages provide manual PS5 instructions and invitation tools. A valid invitation link and one image QR open for review and stay unconnected. A non-canonical ID, an extra password field, and a non-invitation image are rejected.
- [ ] Import one documented community XML file, star it, write a backup, and restore that backup. Local files absent from the backup remain.
- [ ] Configure the documented ftpsrv FTP service on port 2121. Transfer a validated Community Studio file over the same private Wi-Fi, verify the final path/hash, and confirm another file with the same destination name remains unchanged. Reload its folder in Leonida and record whether the original menu accepts it. File transfer itself does not apply the content.
- [ ] Confirm v0.6 character, outfit, garment, vehicle, animation, object, weapon, teleport, bodyguard, IPL and setting catalogs do not claim to execute remote game actions. Those controls remain unavailable until a v0.6 command interface is independently verified.
- [ ] Open IPLs and interiors. All 1,729 labels in 11 groups are listed. A repeated record stays in every group it belongs to. No row offers a load command.

### Compatibility pack and stop

- [ ] In Updates, the active verified pack is still described as available offline after a phone restart without a network. Rollback restores the previous verified pack, and the highest installed version stays recorded.
- [ ] Stop on any crash, a substituted loader, a disabled command that runs, or an invitation that claims a connection.

## Earlier regression lists

These lists remain for a fuller session after the v0.6.0 pass.

## Prepare

- [ ] Keep the existing working Android installation and permanent signing certificate. Use the private `ps5Test` APK (`dev.leonidaremote.ps5test`, debug signed) alongside it. This separate app has its own imports, connection settings and favorites; it does not replace the production app. Record the candidate commit and installed version privately.
- [ ] Use the compatible PS5/game setup and offline story mode. Confirm the actual foreground title and game version match the app's supported game profile.
- [ ] Keep originals locally. Verify the imported loader fingerprint in Updates against the original being run on PS5.
- [ ] Keep logs, console addresses, pairing details, private keys and game content out of public reports.
- [ ] Start with the original mod and no unrelated game patches. Use a disposable story-mode session for changes; keep normal saves untouched.

## Universal ZIP installer

- [ ] Regression blocker: leave v0.4b1 stored, import v0.5b, and install with Keep both from Setup and from the ZIP installer. Both original filenames and entries must remain; startup must select v0.5b. No NEW-mode duplicate warning should block this path.
- [ ] Select Replace this version without checking its confirmation. Installation must remain unavailable. Confirm replacement of an existing v0.5b only; v0.4b1 and all config/language files must remain unchanged. If the manager identifies v0.4b1 as the replacement target, the app must refuse and offer Keep both.

- [ ] Inspect v0.4b1 and v0.5b originals in Install from ZIP. Check Leonida/loader versions (v0.4b1 / 1.7, v0.5b / 1.8), SHA-256 verification and their distinct ELF filenames.
- [ ] Install each version with language installation off. Confirm the new matching manager entry is selected, the older entry remains, and neither payload is launched by the installer.
- [ ] Inspect the same version again and install. Its existing entry must be preserved without a replacement upload. Existing remote bytes cannot be verified by filename alone.
- [ ] With both versions stored, restart Android and perform normal startup for the newly selected original. Verify the matching installed version is launched once; the other version must never be substituted. A running identified menu must not be launched again.
- [ ] Compare config, existing language files and crash guards privately before/after installation. They must remain unchanged. Test optional language installation only with the game fully closed and the language file absent.
- [ ] Choose a modified loader, wrong-release language template and malformed ZIP. Inspection must fail before any transfer or installation becomes available.

- [ ] Disconnect during upload, after the manager stores bytes, and before inventory verification. The app must report failure or an inconclusive result without retrying or launching. Reconnect and inspect storage before a new manual attempt.
- [ ] Force-stop Android during a transfer, then reopen. No upload or launch may resume automatically; existing files and configuration must remain intact.

## Automatic selection and favorites

- [ ] Import v0.4b1 once. Confirm Mods opens the existing studios without a version chooser.
- [ ] Save a garment, outfit, animation and object favorite. Reopen each from Favorites; saving/removing alone must not affect the PS5.
- [ ] Import v0.5b while offline. Confirm its Player and catalogs appear automatically and uncertain v0.4b1-only entries remain separate.
- [ ] Confirm the shared garment/outfit, animation and object favorites remain recognized. Added v0.5b garments and vehicle parts must keep their own identities.
- [ ] With both originals cached, run each release on PS5 and reconnect. The fresh runtime fingerprint must select its matching cached original; it must never launch another loader over an already identified mod.
- [ ] With v0.5b selected and an older v0.4b1 loader cached, check startup before loading a mod. The app must not substitute or launch v0.4b1.
- [ ] Run a modified/unknown release. Its fingerprint must not acquire a known command adapter or enable a write.
- [ ] Restart Android without internet. Reopen Favorites and confirm the saved original and verified pack restore.

## v0.4b1 regression

- [ ] Read a live category, change one reversible setting, verify its effect on TV, and restore it.
- [ ] Read and toggle God Mode through its existing state checks; restore the initial value.
- [ ] Test one vehicle, model, weapon, wardrobe item, animation and object through the existing validated paths. Record gameplay observations separately from command readbacks.
- [ ] Open the original overlay, change foreground game/session, or withdraw story-mode consent. Commands must refuse to continue.
- [ ] Background Android or disconnect Wi-Fi during a pending operation. No one-shot command may be retried automatically.

## v0.5b basic player and vehicle settings

- [ ] Open Player settings. Confirm offline story mode once, keep the original menu closed, and read current values. Cross-check them in the original menu, close it again, and refresh.
- [ ] Test each setting separately: infinite health (ragdoll), no ragdoll, infinite breath and never wanted. Observe the effect on TV, restore its starting value and check that the effect reverses. Record game effect separately from Android readback.
- [ ] Enter a normal vehicle. Test vehicle god mode, no visual damage and infinite fuel separately; restore initial values. Test changing vehicles and exiting to foot. Confirm there is no unintended player or nearby-vehicle change.
- [ ] Open the original menu, pause/block gameplay, change foreground title or stop the script tick. Reads/edits must refuse. Resume, close the overlay and refresh before editing.
- [ ] Change a setting on PS5 after Android has read it. Android must reject the stale edit and request refresh.
- [ ] Background Android, revoke consent or disconnect Wi-Fi before/during an edit. Verify no automatic retry. After an inconclusive write, inspect the original setting before a new manual attempt.
- [ ] Run v0.4b1 with v0.5b resources selected. Runtime fingerprints must reject the v0.5b edit; reconnect should select the cached matching original.
- [ ] Unknown, modified or unsupported loader/game versions must never permit writes. Do not bypass these checks to complete a test.

## v0.5b resources and Player

- [ ] Search the 3,568 vehicle-part records and compare selected entries with the original customization menu. This does not authorize remote part installation.
- [ ] Compare wardrobe records, including the 15 added garments, against the original menu. Verify that pre-existing outfit identities still match.
- [ ] Open weapon customization, paired animations and patches in Mods. Confirm their options match the original menu and unavailable remote actions remain blocked.
- [ ] Start Leonida Player in the original menu so its music folder exists. Select the actual FTP service in Android and refresh the library.
- [ ] Add a small, owned MP3. Confirm Android verifies staged bytes, preserves every existing song, and publishes one new uniquely named MP3 only after verification.
- [ ] Rescan/play from the original Player menu. Verify song discovery, decoding, mono/stereo handling, audio output and any AirPlay interaction on physical hardware.
- [ ] Try a malformed file and an oversized MP3. Android must refuse them before publishing a song.
- [ ] Interrupt transfer or disconnect Wi-Fi. Existing songs must remain intact; incomplete staging must not be recognized as a song. Inspect the console before retrying an inconclusive operation.
- [ ] Confirm Android does not imply it remotely started playback, installed a part, applied a patch or played a paired animation when that command mapping is unavailable.

## Compatibility updates

- [ ] Confirm support management is in Updates and gameplay/favorites remain in Mods.
- [ ] Import a valid signed pack offline, restart, and verify cache restoration. A newer bundled profile revision must not be replaced by an older cached declaration.
- [ ] Try a corrupted envelope, unknown key, unsupported schema, unreviewed candidate and replayed older pack. Each must leave active support intact.
- [ ] Install two increasing test packs, roll back to the previous verified pack, and confirm the recorded highest installed version is retained.
- [ ] Check GitHub independently from app updates. A compatibility check must never download or install an APK.

## Release decision

- [ ] Record each item as passed, failed or untested, with the precise original release and affected feature.
- [ ] Resolve crashes and unintended changes before considering publication. Keep remaining experimental or unsupported features clearly labeled.
- [ ] Prepare a `dev.leonidaremote` update APK through a private maintainer-controlled signing process. Verify the permanent certificate and checksum locally, install it over the permanently signed production app, and confirm update-in-place plus local data preservation. Do not put this signed APK in public Actions artifacts. This is separate from the debug-signed `dev.leonidaremote.ps5test` app.
- [ ] Re-run automated checks and the unsigned release build after fixes. Publishing an APK remains a separate action.
