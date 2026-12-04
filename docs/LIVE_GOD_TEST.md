# Experimental v0.4b1 live God Mode test

Build #85 confirmed the controller-driven read-only round trip 0/0 → 1/1 → 0/0 on real PS5 hardware. The supplied original loader digest matches the pinned release. Static disassembly shows the menu consumes the requested word and separately updates the tracked byte.

The new experimental command is only for the pinned game and menu, offline story mode, on the confirmed private Wi-Fi subnet. It checks the executable fingerprint, current identity and state, and writable mapping before sending one typed request. It writes only the requested word; the mod itself changes the tracked byte. Both debugger write statuses are consumed and both fields are read back. No automatic mutation retry. Communication errors leave the UI state unknown; this cannot guarantee rollback of a write that was already sent.

## On console

1. Keep the original mod running in story mode, God Mode OFF, and close its menu.
2. Open Mods > Live controls > Player. God Mode reads automatically; expect Off (0/0).
3. Enable the God Mode switch. Expect ON (1/1). Check the original menu on the TV and verify the effect safely in-game.
4. Close the original menu, disable the God Mode switch. Expect OFF (0/0). Confirm on the TV. Do not use the original menu concurrently with a phone command.
5. If any step fails, do not repeatedly send commands. Check the original menu, restore OFF manually if needed, and report the screen.

No fresh payload launch, FTP, game restart, or repeated manual roundtrip is required. Readback confirms two mod fields, not actual damage immunity. Phone ON and OFF readbacks were observed on real PS5 in the user's screenshots. Actual damage immunity still needs separate confirmation. See [live settings](LIVE_SETTINGS.md) for the additional experimental controls.
