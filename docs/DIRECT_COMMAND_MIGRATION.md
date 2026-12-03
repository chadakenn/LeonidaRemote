# Direct command migration (v0.4b1)

Release gate: one consolidated APK, no PBS dependency, no virtual pad, no displayed TV menu. A green build alone is not gameplay validation.

## Current implementation

- Existing ps5debug local transport and pinned PPSA38500 / 01.002.001 profile. No separate command ELF or executable injection for these mapped requests.
- 119 typed live settings, 196 one-shot action profiles, 58 bounded numeric/choice profiles. God Mode retains its separate readback.
- 327 vehicle records, 111 weapons, 1,664 model records, 67 quick animation presets, 70,119 searchable animation dictionaries with runtime clip enumeration and selection.
- 12,337 garment IDs, 1,404 outfit IDs and 442 variant labels. Model-specific body and worn variant refresh and apply paths.
- Dictionary enumeration temporarily uses an internal page selector with the overlay closed. Cleanup is attempted only while the original session still owns the request. Transport loss can prevent cleanup.
- No virtual controller fallback in the active studio UI. Unmapped catalog controls remain reference-only.
- Android music uses the existing AirPlay-compatible receiver, not Google Cast.
- The original loader is user supplied and not bundled.

## Evidence and outstanding release gates

The original static table has 229 actions, 165 toggles, 72 sliders and 90 choices (556 interactive non-submenu rows). Not every row is a unique independent gameplay feature; some are aliases, developer previews or menu appearance controls. The 373 mapped profiles are not proof of total parity. Remaining callback-driven rows and unsupported dynamic pages require independent adapters. Exact profile fingerprints and resource counts can be checked offline, but gameplay behavior requires a compatible physical PS5. Mailbox consumption is not proof of the effect.

Builds #188, #190 and #192 passed. Later builds include additional mappings, numeric controls, interruption cleanup and tests. Do not label those builds passed until CI reports success. Do not recommend an intermediate installation.

Hardware acceptance: start the compatible loader and debugger without PBS, close the overlay, exercise each supported studio, verify actual effects and readback, check cancellation and restart, and test Android audio. Verify unsupported profiles fail closed. No automatic retry of one-shot actions.
