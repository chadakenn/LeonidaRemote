# Compatibility architecture

`profile.schema.json` defines data-only schema version 1. The Android protocol module packages reviewed profiles in `src/main/resources/compatibility/profiles.json`. Profiles contain independently measured SHA-256 fingerprints and resource ranges, not original resource data. Update Studio creates unreviewed candidates; setting a candidate's review flag is a maintainer decision following independent format validation.

The layers are:

| Layer | Responsibility |
| --- | --- |
| Android `CompatibilityPage` | Local import, capability display, paginated search, favorites and explicit pack activation |
| `CompatibilityProfiles` / `CapabilityRegistry` | Exact release detection, strict schema validation and stable feature availability |
| `VerifiedRelease` / `UniversalReleaseImporter` | Bounded input, safe archive paths, full loader identity and per-resource integrity |
| `UniversalCatalog` | Compiled LAN1/LSP1/LDT1 format readers, independent of loader offsets |
| `MenuDiagnostics` and typed `B1*` protocol operations | Existing compiled v0.4b1 command adapter with live code-window, session and command-specific checks |
| `BytePipe` / `SocketPipe` | Debugger transport and framing, independent of Android UI |
| `CompatibilityPackVerifier` / `CompatibilityPackStore` | Pinned-key signature verification, atomic cache activation and rollback |

## Hardcoded v0.4b1 audit

| Existing dependency | Treatment |
| --- | --- |
| `SupportedRelease`, `ReleaseZip`, loader filenames and installer/startup paths in `MainActivity` | Explicit legacy launch policy. Only the reviewed v0.4b1 adapter can use those paths. Universal resource imports are separate and cannot launch payloads. |
| App `V04bCatalog` menu descriptor parser | Moved into the protocol module as `LegacyMenuCatalog.kt`, preserving its exact identity and bounds checks. UI no longer decodes descriptor bytes. |
| `DisplayProfiles`, `WeaponLibrary`, `ModelLibraries`, `AnimationLibrary` and `B1*Library` offsets/counts | Retained for the existing legacy studios. Universal catalogs use profile resource ranges and format validation instead. New releases do not inherit legacy selection targets. |
| `MenuDiagnostics`, `B1DirectCommands`, `B1LiveSettings`, menu routes and associated field enums | Quarantined in the compiled protocol adapter. Shared capability checks additionally guard direct sessions, live settings and God Mode; original live fingerprints remain mandatory before writes. |
| `ResearchHub`, direct-control UI pages and legacy studio labels | Continue to describe v0.4b1 controls. They are never redirected to v0.5b based on an imported catalog. |
| `SavedSettings` / configuration and radio paths | Existing formats and transport retained; v0.5b announcements do not authorize new controls or changed configuration writes. |
| PR #3 favorites scoped preference and animation bookmarks | Existing preference retained and identity metadata migrated on save. Stable semantic feature IDs plus matching full resource digests permit reviewed cross-release identities. Menu, vehicle and other uncertain ordinal IDs stay release-specific. |
| Historical v0.3/v0.4 profiles, resource tools, tests and preview assets | Remain historical/fixture data; they do not grant command availability to new originals. |

`commandAdapter` is an allowlist of compiled implementations. Schema version 1 accepts `none` and `v04b1`; the latter requires the exact pinned original loader fingerprint. Signed profiles can describe new resource locations, but cannot introduce addresses, scripts, plugins or executable command behavior. New transport behavior requires independently reviewed application code.

v0.5b observations from Update Studio do not change that gate. A unique page grammar, a changelog count, a language-key keyword, or a named command-channel phrase can appear only as `review_required` or `unsupported`. FTP file drops and AirPlay audio are not command replacements. The removed phone remote has no documented gameplay command interface. `requireCommand` still demands the reviewed v0.4b1 adapter, the pinned loader hash, and a `verified` or `experimental` command capability. Marking a non-command capability `verified` does not authorize a send. The tenth data table stays out of the compiled catalog reader.

## Verification

Run `python -m unittest discover -s tests -v` and, in `android`, `gradlew :protocol:test :app:assembleDebug :app:assembleRelease`. The release task assembles an unsigned artifact; publication remains confined to the existing signing workflow. Optional private fixture checks use `LEONIDA_RESOURCES` pointing to the user's original archive directory. No original file is required or redistributed in CI.

See the user-facing [compatibility guide](../docs/COMPATIBILITY.md) for supported releases and limits, and [pack format](../docs/COMPATIBILITY_PACKS.md) for trust provisioning.
