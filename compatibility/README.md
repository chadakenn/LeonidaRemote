# Compatibility architecture

`profile.schema.json` defines data-only schema version 1. The Android protocol module packages reviewed profiles in `src/main/resources/compatibility/profiles.json`. Profiles contain independently measured SHA-256 fingerprints and resource ranges, not original resource data. Update Studio creates unreviewed candidates; setting a candidate's review flag is a maintainer decision following independent format validation.

The layers are:

| Layer | Responsibility |
| --- | --- |
| Android Mods / `UniversalGameplayPage` | Gameplay catalogs, favorites and shared local imports with automatic identity selection |
| Android `CompatibilityUpdatesSection` | Support status, independent pack checks, explicit activation, offline import and rollback in Updates |
| `CompatibilityProfiles` / `CapabilityRegistry` | Exact release detection, strict schema validation and stable feature availability |
| `OriginalReleaseStore` | Atomic fingerprint-selected original cache, fresh runtime selection, migration and offline restoration |
| `VerifiedRelease` / `UniversalReleaseImporter` | Bounded input, safe archive paths, full loader identity and per-resource integrity |
| `UniversalCatalog` | Compiled LAN1/LSP1/LDT1 format readers, independent of loader offsets |
| `V05Resources` / `V05OriginalMenu` | Reviewed tenth-table and record identities, plus bounded display-only original menu descriptors |
| `LeonidaPlayer` / FTP adapter | Bounded MP3 library transfer, unique staging, readback integrity and no implicit playback command |
| `MenuDiagnostics` and typed `B1*` protocol operations | Existing compiled v0.4b1 command adapter with live code-window, session and command-specific checks |
| `BytePipe` / `SocketPipe` | Debugger transport and framing, independent of Android UI |
| `CompatibilityPackVerifier` / `CompatibilityPackStore` | Pinned-key signature verification, atomic cache activation and rollback |

## Hardcoded v0.4b1 audit

| Existing dependency | Treatment |
| --- | --- |
| `SupportedRelease`, `ReleaseZip`, loader filenames and installer/startup paths in `MainActivity` | Explicit legacy launch policy. A selected v0.5b original cannot silently launch a retained v0.4b1 loader. Identified originals are never duplicated. Shared imports never launch payloads. |
| App `V04bCatalog` menu descriptor parser | Moved into the protocol module as `LegacyMenuCatalog.kt`, preserving its exact identity and bounds checks. UI no longer decodes descriptor bytes. |
| `DisplayProfiles`, `WeaponLibrary`, `ModelLibraries`, `AnimationLibrary` and `B1*Library` offsets/counts | Retained for the existing legacy studios. Universal catalogs use profile resource ranges and format validation instead. New releases do not inherit legacy selection targets. |
| `MenuDiagnostics`, `B1DirectCommands`, `B1LiveSettings`, menu routes and associated field enums | Quarantined in the compiled protocol adapter. Shared capability checks additionally guard direct sessions, live settings and God Mode; original live fingerprints remain mandatory before writes. |
| `ResearchHub`, direct-control UI pages and legacy studio labels | v0.4b1 keeps its existing controls. v0.5b routes to separate gameplay views; local/runtime identity never redirects a legacy write to a new address. |
| `SavedSettings` / configuration and radio paths | Existing formats and transport retained; v0.5b announcements do not authorize new controls or changed configuration writes. |
| PR #3 favorites scoped preference and animation bookmarks | Existing preference retained. Full animation/object resource digests and locally computed wardrobe record digests establish shared identities. Scoped legacy records are promoted only from their verified owning original. Other uncertain IDs remain release-specific. |
| Historical v0.3/v0.4 profiles, resource tools, tests and preview assets | Remain historical/fixture data; they do not grant command availability to new originals. |

`commandAdapter` is an allowlist of compiled implementations. Schema version 1 accepts `none`, `v04b1` and `v05-basic`; executable adapters require their exact pinned original loader fingerprints. Signed profiles can describe new resource locations, but cannot introduce addresses, scripts, plugins or executable command behavior. New transport behavior requires independently reviewed application code.

Profiles also carry a positive `revision`, independent of pack version. For an exact loader fingerprint, the highest reviewed revision wins, with a signed downloaded declaration winning ties. This preserves newer bundled support when an older signed pack is still cached.

The static command comparison is reproducible with `tools/compare_commands.py`; its metadata-only report is [v05-command-review.json](v05-command-review.json). A normalized match remains a review candidate. The separate `v05-basic` adapter permits only seven statically reviewed boolean settings. Its [mapping evidence](v05-basic-settings-review.json) and `tools/verify_v05_settings.py` check the exact originals, descriptors, four-byte consumers, native operation literals, guard references and unrelocated runtime windows. Physical effects remain experimental. No other v0.5b command is enabled.

v0.5b observations from Update Studio do not change that gate. A unique page grammar, a changelog count, a language-key keyword, or a named command-channel phrase can appear only as `review_required` or `unsupported`. FTP file drops and AirPlay audio are not command replacements. The removed phone remote has no documented gameplay command interface. `requireCommand` accepts only a reviewed profile whose adapter is `v04b1` or `v05-basic`, and only when the observed loader hash matches that profile. The v0.5b adapter permits the seven compiled settings and no other command id. Every command still needs a `verified` or `experimental` capability. Marking a non-command capability `verified` does not authorize a send. The compiled catalog reads the tenth data table only for the verified v0.5b vehicle-part fingerprint. A same-shaped table with any other fingerprint stays unparsed and cannot enable a command.

## Verification

Run `python -m unittest discover -s tests -v` and, in `android`, `gradlew :protocol:test :app:assembleDebug :app:assembleRelease`. The release task assembles an unsigned artifact; publication remains confined to the existing signing workflow. Optional private fixture checks use `LEONIDA_RESOURCES` pointing to the user's original archive directory. No original file is required or redistributed in CI.

See the user-facing [compatibility guide](../docs/COMPATIBILITY.md) for supported releases and limits, and [pack format](../docs/COMPATIBILITY_PACKS.md) for trust provisioning.
