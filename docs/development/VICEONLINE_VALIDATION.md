# ViceOnline private candidate validation

Validated 2026-12-06 in the separate `feature/viceonline-integration` worktree, based on `b531b57`. Grok's worktree, existing mod implementation/guards, previous APKs and production signing material were not changed. No release was published or merged.

| Check | Result |
| --- | --- |
| JVM protocol suite with private originals | 287 passed, zero failures/skips |
| Python suite with private originals and analysis dependencies | 191 run: 189 passed, 2 skipped |
| Native historical probe host tests (WSL GCC) | 6 passed |
| Android PS5 Test lint | 0 errors, 4 existing warnings |
| PS5 Test APK build | Passed, offline Gradle |
| Release audit / feature profile validator / diff whitespace | Passed |
| Exact original mailbox verifier | Passed; 9 relocation-free windows and original opcode dispatch |

The two Python skips are real TCP pinned/CA TLS checks on a Windows host where Avast replaced the fixture certificate. Exact production TLS-context certificate/SAN verification passed through SSL MemoryBIO. Android exact certificate-pin checks and deterministic request/error/state fixtures passed. Security software and certificate validation were not weakened.

An isolated `Pixel_10_Pro_XL` emulator (`emulator-5556`) was booted; the already running `LeonidaRC_Clean` emulator was left untouched. The final APK installed successfully in place. Reviewed the actual purple/cyan Online layout and all six navigation labels. Valid deep links populated review without connecting; extra password fields were rejected. Create/join/leave remained disabled without a qualified companion; host/password length limits were displayed. Pairing to a real local TLS fixture with **no console backend** failed safely with the fixed TLS verification message. This is not successful pairing or console execution. Synthetic fixture token occurrences in system `adbd` logs came from the automation's `input text` command, not app logging; no real credentials were used. No pairing token was found in app files/shared preferences/cache.

The original mailbox and full runtime transport were exercised using controlled fixtures, covering host/name/create, actual ID return, join, leave, matching sequence/result, authentication input bounds, completed original rejection, two-player roster, code/foreground/helper mismatches, stale mapping, bounded discovery, malformed framing, duplicate requests, interruptions, uncertain outcomes and no automatic retries. Controlled fixtures do not establish original server availability or physical mapping behavior.

## Private APK

`artifacts/private-testing/LeonidaRemote-v0.6.0-viceonline-ps5test.apk`

- Size: 23,192,377 bytes.
- SHA-256: `54828327acc03418ded5cb6be660925fbe2eba1321281933172b1aa0f5e025b5`.
- Package: `dev.leonidaremote.ps5test`; version code 600, `0.6.0-dev-ps5test`.
- APK Signature Scheme v2 verification passed. Existing test certificate SHA-256: `5c1320bd5c05d8ccd3598fb9ece01d8ad45d3fe893203bddced36a3a7ba0417b`.
- Test signed; not a production release. APK and private provenance stay ignored by Git.

## Required physical checks

1. Pair over authenticated pinned TLS on the real private phone/computer network.
2. On one PS5, validate discovery of the exact menu **and separate loader consumer**, heartbeat, helper mappings and exclusive request ownership. Create once and compare the actual returned ID with the original menu. Refresh/leave and confirm exit. Check refusal and interruption without duplicate creation.
3. On two PS5s, verify wrong/correct passwords, explicit join from manual/deep-link/image/live-camera review, ID matching, two-player restriction, disconnect/reconnect and peer gameplay. Original session membership alone is not peer connectivity.

No physical PS5, session server or multiplayer success is claimed. Loader discovery may fail safely if debugger access is denied, the loader lives outside discoverable processes, its mapping is split/nonstandard, or the bounded inventory is exceeded. The original sequence protocol cannot atomically arbitrate simultaneous controller and phone writers; keep the original menu closed during phone operations. After an uncertain write, reconcile on console before restarting the companion. Chat, advanced world/player controls and connection quality remain unavailable as detailed in [the integration report](VICEONLINE.md).
