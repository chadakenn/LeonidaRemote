# Leonida v0.4b static research

The supplied original loader is 8,781,776 bytes, SHA-256
`dc7b3da5306566134cdb43ee3382d3c8daa7b746a37c241fa5de10f55c907b12`.
The embedded ELF begins at file offset 0x299c0 and hashes to
`006b3ac2e171a966dd83416099e9bdcba3d6b5d84178e4fbc23fc8c71673fe84`.
These were independently recomputed from the supplied binary. No binaries are distributed.

The new menu has 0x5cfbb executable bytes and its regular symbol table is stripped. In contrast to v0.3 beta, hook behavior includes a changed synchronization path. Static disassembly confirms the old offsets cannot be reused. Two neighboring candidate frame variables (image-relative 0x94cc0 and 0x94cc4) appear in the new initial script path at 0x8e and 0x94, and the latter is the target of an atomic compare/exchange at 0xca. These are hypotheses only: no console read, live hook validation, or complete mapping has been established. No new runtime offsets are enabled in the app.

## Confirmed string inventory additions / areas to audit

Exact labels observed in the v0.4b menu's strings (not proof of executable controls, menu hierarchy, or support by the phone):

- Spawn Entity Into World
- Camera shake
- Give all weapons
- Restore loadout
- Clone last car (model)
- Spawn saved car
- Vehicle attackers
- Wardrobe cam (right stick turns)
- Save loadout
- Keep model after death
- Freeze vehicle
- Delete spawned peds
- Return to my body
- Wardrobe cam (on foot, frozen)
- View & Camera
- Garage (saved cars)
- Delete spawned animals
- Thin body (squeeze through gaps)
- Weapon Editor
- Weapon Editor (held gun)

## Candidate descriptor browser

The offline scan of the pinned ELF found 33 consecutive groups (763 candidate rows) using 16-byte alignment, 64-byte descriptor stride, valid RELR label-pointer relocation locations, printable strings within the read-only data section, and a minimum group size of three. Groups can span adjacent tables and the heuristic excludes small or nonconforming groups; this is not full parity. The Android app can reproduce a bounded version of this scan when the user imports the exact original v0.4b ELF through Mods > All menus > Browse v0.4b catalog. The app reports its actual result count, and only shows labels. No extracted runtime offsets or command IDs are activated.

## Remaining work

Reconstruct the actual menu table structures and match dispatch types to each verified label. Confirm the proposed frame counters, script-call counter, guard and hook-health fields on the correct running menu. Validate God Mode OFF/ON/OFF with the original controller menu before considering any remote activation. Keep the complete v0.3 profile separate. This is a partial static audit, not a complete v0.4b catalog.
