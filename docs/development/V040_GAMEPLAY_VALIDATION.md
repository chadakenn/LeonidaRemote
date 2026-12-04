# v0.4.0 gameplay compatibility validation

Validated locally on 2026-12-04. Physical PS5 gameplay results remain pending.

## Integrated research and supported scope

Reviewed `origin/feature/v05b-analysis` at `3e446b9067587b37add0841f28366ace0181523d`. Its bounded embedded-ELF inventory, language/changelog comparisons, page-grammar discovery and defensive tests were integrated in `bf472e5`. Newer verified vehicle-part browsing, wardrobe record identities, Player library discovery and revisioned profiles were preserved. That branch supplied discovery candidates, not validated executable mappings.

`64be186` adds a separately compiled `v05-basic` adapter for seven boolean settings: infinite health (ragdoll), no ragdoll, infinite breath, never wanted, vehicle god mode, no visual damage and infinite fuel. Each enabled setting has an independently checked original descriptor, four-byte native consumer and pinned runtime code window. The [metadata-only evidence](../../compatibility/v05-basic-settings-review.json) can be rechecked with `tools/verify_v05_settings.py`. Static comparison does not prove a physical game effect.

The adapter requires the exact imported original, an allowed capability, matching live fingerprints and relocated descriptors, a supported foreground game, an active script tick, a closed original menu, unblocked game state, continuing offline-story consent and a fresh unchanged value before one four-byte write. Readback is required; failed or lost readback never triggers an automatic retry. Downloaded profiles cannot introduce an address, executable implementation or additional active v0.5b command. General direct commands, remote playback and other unreviewed features remain unavailable.

The v0.4b1 profile is unchanged. Its existing command implementation is retained. Compatibility pack 3 is prepared and signature-tested in source, with v0.5b profile revision 3; no GitHub release was created.

## Automated validation

| Check | Result |
| --- | --- |
| Python discovery, compatibility, signing and original-evidence tests | 123 passed, none skipped |
| Protocol JVM tests, including both supplied originals and all seven setting round trips | 199 passed, none skipped |
| Native host tests | 6 passed |
| Root Gradle `test` | Passed; app variants currently have no separate JVM test sources |
| Debug, unsigned release and PS5 Test APK assembly | Passed |
| Android lint | No errors; 10 existing warnings about dependencies, JavaScript and library code |
| PS5 Test APK signature | APK Signature Scheme v2 verified, debug certificate |
| Original binaries/archives and signing-key files in APK | None found |

Runtime fixture tests cover invalid profiles, unknown commands, wrong foreground versions, changed code or descriptors, stopped ticks, all three block guards, invalid boolean values, stale reads, nonwritable mappings, lost readback, foreground changes and authorization withdrawal. Existing malformed input, signed-pack integrity/rollback and v0.4b1 regression tests remain in the combined suite.

Full lint also exposed three existing Android API-level errors. The media-projection service now uses a lint-recognized Android 10 guard with the same runtime refusal on older versions. Android 10 system-bar attributes live in `values-v29`; the older-device base theme remains available.

## Emulator checks

The exact PS5 Test APK below was installed and launched on `Pixel_10_Pro_XL`, API 37, beside the existing `dev.leonidaremote` app. Its separate package and data did not replace the existing installation.

- Fresh import of the supplied v0.5b archive selected its gameplay pages automatically.
- Player and vehicle pages showed the seven controls and experimental status. Consent, refresh and switches stayed disabled without a confirmed connection and live read. No PS5 command was sent.
- The 12,352-item garment catalog loaded. A garment favorite saved under v0.5b remained available after importing v0.4b1 and opened the matching original wardrobe entry with its star retained.
- v0.4b1 restored its existing 153-setting controls and studios. Its imported resources and favorite survived a cold app restart without a console or compatibility download.

These checks establish Android behavior on this emulator, not PS5 gameplay, older Android runtime behavior, or audio output.

## Private physical-test artifact

Local file: `artifacts/private-testing/LeonidaRemote-v0.4.0-ps5test.apk` (20,340,757 bytes).

- Package: `dev.leonidaremote.ps5test`
- Version: `0.4.0-ps5test` / 400
- SHA-256: `3fcd15fb677b444c1c6dadeacc6e689777ea3365b9a5cc2dbe5ea56f7fbb9ee6`
- Build task: `:app:assemblePs5Test`

This debug-signed testing app installs alongside production and has separate local data. The permanent Android signing workflow was unchanged. The APK and checksum file are local, ignored artifacts; no APK was committed or published. Use the [physical PS5 checklist](../PS5_TESTING.md), test one setting at a time, restore its original value and record gameplay effects separately from readback. Broader v0.5b commands require further implementation review and hardware validation.
