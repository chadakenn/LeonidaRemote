# Leonida v0.3 beta: adapter investigation

Static observations reproduced from the user-supplied ELF. The original loader and embedded menu are not distributed here.

## Fingerprints

- Loader SHA-256: 3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c
- Embedded menu SHA-256: db670f66e0e8378650a7a671eb27753aed8ca64594f85eff8e75e319fb4332c3
- Embedded menu GNU build ID: 536d9f3fc0899cd46ce86f3ced64108d

## Candidate features

| API command | Candidate menu symbol | Static evidence |
| --- | --- | --- |
| player.god | g_sGod | 4-byte object; script_hook tests for zero/nonzero and calls god_apply during state transitions; self_tick.godOn is separate internal state |
| player.never_wanted | g_wNever | 4-byte object; Never wanted text present; behavior not yet verified |
| vehicle.god | g_vGod | 4-byte object; script_hook references it repeatedly |
| vehicle.repair | g_vFix | 4-byte object; Repair vehicle text present; action semantics unverified |
| world.teleport_waypoint | g_wTeleport | 4-byte object; multiple waypoint options exist, exact semantics unverified |

These are candidate mappings, not a working API. God mode is not necessarily an exclusive boolean: peds_tick also modifies g_sGod, so concurrent updates and restoration must be considered. Never assume that writing an arbitrary value is safe or that a requested state is applied.

## Helper findings

Loader log strings describe helper operations involving settings files, logging, animations, outfits, and data-table pages. No general external mod-command interface has been established. An author-supported interface remains preferable. Do not repurpose the helper mailbox until its ownership and synchronization contract are known.

## Live acceptance gates

1. Verify transport probe artifact build and test on console.
2. Verify current title, menu build identity and menu lifecycle, including restart and exit.
3. Read-only observation: toggle God Mode manually with the existing menu and compare the reported requested and applied states. Check both directions and player transitions.
4. Only after observation succeeds, implement a narrow version-specific command adapter, report applied state separately, and reject unsupported builds.
5. Test coexistence, disconnects, duplicate commands, and rollback before enabling other features.

No console commands or runtime addresses have been verified. Android API remains unchanged.
