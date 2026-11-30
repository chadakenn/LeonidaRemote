# Leonida v0.3 beta integration notes

Original input: LeonidaLoader_v0.3_beta.elf, 8,568,568 bytes. SHA-256: `3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c`.

Static inspection: x86-64 FreeBSD PIE, not stripped. Loader symbols include menu_elf_start, menu_elf_end, helper_poll, and import socket. Embedded ELF file range 0x19720 to 0xacc10 (exclusive), 603376 bytes; also not stripped. The embedded binary has menu_entry, pad_hook, god_apply, g_sGod, g_vGod, teleport_tick, veh_spawn_tick.args, kHotkeys, and wanted_tick local state. Loader strings refer to ps5debug, a helper box, /data/leonida/menu.log, and controller hook chaining with Web Trainer. These are static observations, not verified APIs, signatures, types or live addresses.

## Integration plan
1. Preserve the original menu and loader, never package either in this repo. Start with story mode only. Collect logs and exact title/firmware/menu versions on a console the tester controls.
2. Determine whether the author offers a supported API or extension point. Prefer it over internal integration. Map helper ownership, lifetime and state semantics. Confirm game process identity and menu build before enabling any action.
3. Implement a small separate PS5 bridge with a restricted, versioned command dispatcher. No arbitrary memory or remote code execution endpoint. Reject unknown versions and commands. Marshal actions to the appropriate game/menu thread, confirm execution, and report observed state. Unknown ABI or unavailable menu must fail closed. Use an authenticated transport and limit access to a trusted local network.
4. Prove one non-destructive action in a controlled session, test repeated requests, disconnects, menu restart, and game exit. Then verify each additional feature individually. Do not infer runtime addresses from file offsets.
5. Replace the development simulator with the real adapter only after these checks. Package an Android UI and PS5 ELF when the implementation is verified. No claim of a working PS5 binary yet.

## Protocol v1 prototype
GET /api/v1/status returns mode, ps5_connected, state, last_action. POST /api/v1/command accepts an allowlisted id and explicit boolean value for toggles. The prototype reports simulator state only. Pairing token via Authorization Bearer. HTTP simulator is plaintext; use only on a trusted development network, do not port-forward. A production bridge must use encrypted authenticated transport or an equivalent secure pairing channel, plus request IDs for non-idempotent actions.
