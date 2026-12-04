# Installer collision fix for v0.4.0

Physical testing reported that Payload Manager treats `LeonidaLoader_v0.4b1.elf` and `LeonidaLoader_v0.5b.elf` as the same component during its NEW-mode check. The earlier local tests did not model that server-side collision. They therefore missed the install blocker.

## Fix

Setup installation plans and the universal ZIP installer now use the same verified original storage flow. New Leonida uploads use KEEP_BOTH directly, preserving each original filename and bypassing the inappropriate NEW-mode component duplicate check. An already matching stored version is kept without another upload by default.

Both screens offer Keep both (the default) and Replace this version. Replacement needs a separate explicit confirmation naming the original ELF. It is limited to the same release filename: a fresh manager check must still identify the confirmed matching slot and filename. A check that points at another version, changes target or fails cannot cause replacement. Other payload uploads keep their existing behavior.

After upload, the app requires a refreshed inventory entry with the exact original filename and confirmed slot, and checks preservation of previous entries other than an approved replacement. Only then does it select the matching release entry for startup. An inconclusive transfer or inventory result is never retried automatically. Payload Manager still does not expose a remote content checksum; inventory confirmation is not remote SHA-256 verification.

Full original fingerprint validation, archive checks, configuration preservation, language-file safeguards and runtime command checks remain in place. Setup now retains installation progress/result messages across connection refreshes. The ZIP installer reports its progress and final status through the same existing message area. The installer does not launch a payload.

## Validation

- 206 JVM tests passed, none skipped, including both private originals.
- 123 Python tests and 6 native host tests passed.
- Root Gradle tests, private PS5 Test APK assembly and unsigned release assembly passed.
- Android lint passed with no errors and 10 existing warnings.
- The new coordinator regression first reproduces NEW-mode rejection with v0.4b1 present, then verifies one KEEP_BOTH upload of v0.5b through both ZIP and raw-ELF Setup flows. Both original filenames remain and v0.5b is selected.
- Additional tests refuse unconfirmed replacement, replacement aimed at v0.4b1, changed manager targets, incorrect newly stored filenames, loss of older entries and invalid original bytes. No failure causes an automatic upload retry.
- On the API 37 emulator, both Setup and ZIP installer views showed Keep both selected by default, an explicit same-version replacement warning and an initially unchecked confirmation. The saved v0.5b package restored, and disconnected installation remained disabled. The delivered APK's SHA-256 matches the installed APK.

The collision is reproduced against a synthetic manager implementing the reported behavior. The fixed upload path still needs physical PS5 retesting using the [updated checklist](../PS5_TESTING.md); no new physical success is claimed.

## Private test APK

Local file: `artifacts/private-testing/LeonidaRemote-v0.4.0-ps5test-keep-both.apk` (20,350,753 bytes).

- Package: `dev.leonidaremote.ps5test`
- Version: `0.4.0-ps5test` / 400
- SHA-256: `b63e1b65512934fd1604a6c86f18ac479395f5f01685bff8c934eb55f7a74757`
- APK Signature Scheme v2 verified with the existing debug certificate.

Earlier private APKs are preserved. The permanent Android signing configuration is unchanged. No original binaries, private keys or APKs are committed, and no public release was published.
