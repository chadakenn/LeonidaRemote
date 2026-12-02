# Android client implementation notes

For the current user-facing instructions, see the [README](../README.md), [quick start](QUICK_START.md), [troubleshooting](TROUBLESHOOTING.md) and [build guide](../android/README.md).

The native app lives in `android/`. It uses Kotlin, Compose and a protocol module. Historical design documents ([SETUP_WIZARD.md](SETUP_WIZARD.md), [STORED_PAYLOADS.md](STORED_PAYLOADS.md), [LOADER_DASHBOARD.md](LOADER_DASHBOARD.md)) describe earlier implementation stages; where they differ from the current quick start, the current guide takes precedence.

## Transport

The existing PLDManager HTTP client handles storage and launch requests. The direct ELF loader is a separate path and is not an automatic fallback on manager failures. Pinned download URLs, sizes and digests are recorded in the component catalog. Imported files are hashed locally; a matching local fingerprint is not an independently published checksum.

The debugger client uses the read-only commands and bounded response framing described in [native/PS5DEBUG_NG.md](../native/PS5DEBUG_NG.md). Diagnostics are serialized with startup polling. The active app supports v0.4b1 only. Real-console identity recognition passed. Its runtime hook fields remain unverified; legacy profiles are retained only for historical tests and rejecting unsupported versions.

## UI

Setup prioritizes local discovery, with manual address entry as a fallback. Manager-only discovery uses the documented manager version/configuration responses on a bounded Wi-Fi subnet. Dashboard exposes startup status, story confirmation, and a route to Payload Manager. The Payloads page offers native file-picker storage upload and an embedded console-hosted manager dashboard. The latter uses the manager's own configuration rather than a duplicate autoload implementation.

Mods includes static catalog browsing, character and vehicle display resources, animation history, weapon browsing and documented saved settings. The original ZIP is checked before its verified subset is cached locally for offline restoration. The user-facing simulator controls have been removed; the historical Python simulator remains for development. The original menu is not modified. The optional bridge prototype is not a validated remote adapter.

## Validation

See [COMMAND_ADAPTER.md](COMMAND_ADAPTER.md), [AUTO_LOCATOR.md](AUTO_LOCATOR.md), [READINESS.md](READINESS.md), [STATE_SYNC.md](STATE_SYNC.md), and [CONSOLE_VALIDATION.md](CONSOLE_VALIDATION.md) for historical research. Some of those documents refer specifically to the v0.3 beta build and are not applicable to v0.4b1 without new evidence.

A menu match, a hook activity result, or a successful build never enables live remote commands by itself. The release checklist remains open for full automatic startup, manager autoload editing, file upload, local discovery, new build diagnostics, and actual game-state transitions. Keep the existing read-only safeguards and reject unknown builds.
