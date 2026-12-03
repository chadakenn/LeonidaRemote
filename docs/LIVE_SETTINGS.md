# Experimental live settings: v0.4b1

The existing God Mode command has observed 0/0 and 1/1 phone-command readbacks on real hardware. This change adds the other 24 documented gameplay setting rows in one screen. Hardware tests for these new controls are pending.

## Mapping evidence

Original user-supplied loader SHA-256: dd965f19b3da7ae409fa0b73bcfbbe11d144b419355d14400f0da5efde3a88f7. Embedded menu at file offset 0x40ee0; virtual addresses in the menu are file offsets minus 0x1000 for the code/descriptor/label segments. Config allowlist: labels at 0x93190, group IDs at 0x93310, keys at 0x93330. Menu group descriptor table at 0x62890, 16-byte group entries and 64-byte row descriptors. Row kind at +0, label pointer at +8, value pointer at +16. Original config application function at 0x5256c performs a bounded four-byte write through the row's value pointer (0x52609–0x5264d). Type 2 is 0/1; speedometer type 4 is 0/1/2 (Off/km/h/mph). The runtime client verifies the pinned executable, config mapping code, consumer instruction and relocated descriptor before permitting access. No general-purpose write API is exposed.

| Category | Setting | Row RVA | Requested value RVA |
|---|---|---|---|
| Player | Infinite health (ragdoll) | 0x67be0 | 0xbfcf0 |
| Player | No ragdoll | 0x67c20 | 0xbfcd4 |
| Player | Infinite breath | 0x67c60 | 0xbfd50 |
| Player | Infinite stamina | 0x67de0 | 0xbfcf8 |
| Player | Infinite focus | 0x67e20 | 0xbfd08 |
| Wanted level | Never wanted | 0x68ec0 | 0xbfea4 |
| Wanted level | Police ignore me | 0x68fc0 | 0xbfeb4 |
| Wanted level | Crimes add no stars | 0x69000 | 0xbfea8 |
| Vehicle | Vehicle God Mode | 0x66270 | 0xc6234 |
| Vehicle | No visual damage | 0x662b0 | 0xc61d0 |
| Vehicle | Bulletproof tyres | 0x66330 | 0xc623c |
| Vehicle | Infinite fuel | 0x66370 | 0xd38d4 |
| Vehicle | Auto flip | 0x663b0 | 0xc61bc |
| Vehicle | Speedometer | 0x66730 | 0xd38e0 |
| Spawn options | Spawn inside | 0x6d590 | 0x9c0fc |
| Spawn options | Delete previous spawn | 0x6d5d0 | 0x9c0f8 |
| Spawn options | Random style | 0x6d610 | 0xb4aa0 |
| Spawn options | Spawn customized | 0x6d650 | 0xb4aa4 |
| Weapons | Infinite ammo | 0x674e0 | 0xc7458 |
| Weapons | No reload | 0x67520 | 0xc745c |
| Screen effects | No vignette | 0x6ddd0 | 0xc3ed4 |
| Screen effects | No depth of field | 0x6de10 | 0xd3960 |
| Screen effects | No dark edges | 0x6de50 | 0xd3964 |
| Screen effects | No lens flare | 0x6de90 | 0xd3968 |

God Mode retains its two-field readback. Load on start is deliberately excluded from live writes because it governs persistent startup and crash recovery. Spawn options only affect subsequent original menu spawns. No config file edits or automatic payload launch are performed by this screen.

## One APK, category-level test

Open Mods > Live controls, confirm offline story mode, close original menu, choose a category and Read category. Change any desired setting individually. The app checks its prior value and session, sends a single typed write, reads it back, and refreshes the category. Other settings may interact. If a command fails or the session changes, readback is cleared; inspect the original menu before retrying. No automatic write retries or rollback claims.

Check visible game behavior, not only the stored requested value. New settings have static mapping evidence and requested-value readback, not proof of gameplay effects. All one-shot actions, spawns, model/outfit changes, animation playback and arbitrary menu activation remain separate work. No third-party ELF is distributed.
