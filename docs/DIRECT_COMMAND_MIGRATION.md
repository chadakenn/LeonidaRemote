# Direct command migration (v0.4b1)

Release gate: one consolidated APK, no PBS dependency, no virtual pad, no displayed TV menu. A green build alone is not gameplay validation.

## Current implementation

- Existing ps5debug local transport and pinned PPSA38500 / 01.002.001 profile. No separate command ELF or executable injection for these mapped requests.
- 152 typed live settings, 204 one-shot action profiles, 145 bounded numeric/choice profiles. God Mode retains its separate readback.
- 327 vehicle records, 111 weapons, 1,664 model records, 67 quick animation presets, 70,119 searchable animation dictionaries with runtime clip enumeration and selection.
- 12,337 garment IDs, 1,404 outfit IDs and 442 variant labels. Model-specific body and worn variant refresh and apply paths.
- Dictionary enumeration temporarily uses an internal page selector with the overlay closed. Cleanup is attempted only while the original session still owns the request. Transport loss can prevent cleanup.
- No virtual controller fallback in the active studio UI. Unmapped catalog controls remain reference-only.
- Android music uses the existing AirPlay-compatible receiver, not Google Cast.
- The original loader is user supplied and not bundled.

## Evidence and outstanding release gates

The original static table has 229 actions, 165 toggles, 72 sliders and 90 choices (556 interactive non-submenu rows). Not every row is a unique independent gameplay feature; some are aliases, developer previews or menu appearance controls. The 501 mapped profiles plus three aliases and the existing God Mode route account for 505 of the 556 rows. Three typed-name rows have searchable library alternatives, not arbitrary text entry. They are not proof of total parity. Remaining callback-driven rows and unsupported dynamic pages require independent adapters. Exact profile fingerprints and resource counts can be checked offline, but gameplay behavior requires a compatible physical PS5. Mailbox consumption is not proof of the effect.

Builds #221, #233, #237 and #241 passed. The latest effects studio and catalog changes are being checked by builds #250 and #251. Do not label those builds passed until CI reports success. Do not recommend an intermediate installation.

Hardware acceptance: start the compatible loader and debugger without PBS, close the overlay, exercise each supported studio, verify actual effects and readback, check cancellation and restart, and test Android audio. Verify unsupported profiles fail closed. No automatic retry of one-shot actions.

## Earlier static-row audit (before builds #237 and #241)

The list below is historical: the wanted/relationship/stat/vehicle teleport rows and model persistence flags were subsequently mapped. The typed model, weapon and animation rows now have searchable library alternatives. Do not count them as unrestricted name execution.

37 developer and original overlay presentation rows:
- Preview controls: 63a50, 63a90, 63b10, 63b50, 63b90, 63c10, 63c90, 63d50, 63d90.
- Notification previews: 64670, 646b0, 64730, 64770, 647b0, 647f0, 64870, 648b0, 64930, 649b0.
- Original TV menu layout: 690e0, 69120, 69160, 691a0, 691e0, 69220, 692a0, 692e0, 69320, 693a0, 693e0, 69420, 69460, 694a0, 694e0, 69520, 69560, 695a0.

33 other rows require special adapters:
- Typed model/weapon/animation/entity names and model persistence: 64370, 64570, 645b0, 672e0, 69be0, 69c20, 6a4f0, 6a830, 6d790, 6d850.
- Player stats, relationship and wanted callbacks: 686d0, 68710, 68790, 68810, 68850, 68890, 688d0, 68990, 68a10, 68a50, 68a90, 68ad0, 68e40, 68f40, 69040.
- Other one-shot and special wardrobe/actor actions: 685e0, 69990, 6b170, 6b1b0, 6b1f0, 6b990.
- Vehicle teleport selectors: 6d290, 6d350.

Remaining runtime-generated pages also need adapters; the static row count does not cover those pages. Do not turn on native callbacks by writing a plain field unless the actual consumer and initialization behavior are established. Do not distribute an incomplete APK.

## Effects Studio

The original loader's LDT1 section 7 contains exactly 377 label keys, matching the three embedded post-processing tables (196 screen, 173 camera/grading, 8 fog/haze), with unique nonzero hashes. The Android studio imports these records from the pinned local ELF. It verifies the selected table, record and script consumer in the foreground session before publishing a typed effect request. Build #250 includes tests for exact wire encoding and wrong-record rejection. The original clear-effect action remains separate. Object spooner navigation must not redirect into animation; bodyguard model selection is not equivalent to changing the player model. These dynamic paths remain outstanding. Hardware execution has not been verified.

## Object, bodyguard and teleport studios

Builds #250 and #251 passed for the effect studio. Build #260 passed for the 49 favorite-object records. The bodyguard model adapter configures the original custom guard ordinal and mode (not the player's model mailbox) and verifies both fields. It does not change the original overlay's cached display label. The weapon adapter uses the original dedicated guard weapon request with the pinned weapon library. Consumption is not proof that an existing guard actually receives the weapon. Spawning is a separate original action.

The original LDT1 sections 2 and 3 contain 1,563 places and 566 secrets. The native locations studio imports the exact record coordinates, heading and ordinal, stages the original destination words and verifies them before publishing the appropriate original teleport command. All 2,129 original records were checked locally against the parser's coordinate limits. New unit tests exercise field/command framing and reject nonfinite or out-of-range arguments. The combined build remains to be verified.

The unnamed vehicle resolver's cache refresh at 0x1e29a requires the original overlay to be open and the page to be a vehicle page (37–39). Reading an existing cache is supported, but closed-overlay automatic name resolution is NOT implemented. Do not bypass the open-state guard or mislabel hash placeholders as resolved names. The full entity/spooner editing database and arbitrary typed names remain unmapped; not all special static rows have adapters. Physical PS5 validation remains outstanding. Do not distribute an intermediate APK as finished.

## Release focus

Builds #268 and #277 passed, including guard and location adapters. The ten added code/resource fingerprints and all 85 current choice-table label orderings were checked against the actual original ELF. The original Android UI and direct command protocol remain in use. Further work must focus on outstanding adapters and release blockers, rather than duplicating working screens. The direct-value screen now reads automatically when offline consent is given and retains that visible-screen session for editing; one-shot actions still require fresh authorization. Original strip/nightclub page 13 is not the same as the named places/secrets library and must not be falsely redirected. Vehicle cache read is not automatic name generation. The consolidated APK remains gated on the remaining requested functions, including actual Google Cast support (the current audio receiver is RAOP, not a native Cast receiver), and no physical PS5 runtime test has yet occurred.

## Vehicle identifier coverage complete

The pinned loader has 327 vehicle records, of which 41 have embedded labels and 286 have distinct unnamed model hashes. Local analysis reproduced 213 keys from ASCII tokens and contiguous underscore-delimited resource components without collisions. The remaining 73 hashes exactly match distinct model keys from the public list at https://gta6-vehicles.skbv.online/settings.php.txt. The import now checks equality of the entire unnamed-hash set and the combined key set. External keys are labeled catalog models, not official localized names. Cached PS5 names may still supplement the labels. No model assets or game records from the external catalog are included. This resolves the unidentified model blocker, not game-side localized display names. Build #303 passed before this change.
