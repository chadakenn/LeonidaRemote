# Android client

The native app lives in `android/` and follows [SETUP_WIZARD.md](SETUP_WIZARD.md), [STORED_PAYLOADS.md](STORED_PAYLOADS.md), and [LOADER_DASHBOARD.md](LOADER_DASHBOARD.md). Build steps are in [android/README.md](../android/README.md).

Pinned download URLs, sizes, and SHA-256 values match the GitHub release asset digests queried while this client was written:

- ps5debug-NG 1.3.3 and rollback 1.3.2 from `Pharaoh2k/ps5debug-NG` (GPL-3.0)
- optional elfldr v0.28 from `ps5-payload-dev/elfldr`

Those pins are not "latest", and they are not bundled. Leonida has no download pin. Real console testing and any further upstream validation are still pending. This document does not claim a payload was accepted by a console.

The Research tab follows [COMMAND_ADAPTER.md](COMMAND_ADAPTER.md), [AUTO_LOCATOR.md](AUTO_LOCATOR.md), [READINESS.md](READINESS.md), and [STATE_SYNC.md](STATE_SYNC.md). It shows the pinned v0.3 beta static catalog, character preview, and vehicle or weather labels. Every catalog row stays `live_enabled=false`. The 13-command typed simulator is in-process only (`applied_to_console=false`) and is not a bridge or console command. Menu identification, readiness samples, and the God Mode observer are explicit read-only debugger queries. They refuse memory-write opcodes. A fingerprint match or hook-counter sample does not mean a mod was applied. State sync ignores simulator snapshots and shows unknown, stale, or disconnected instead of a cached ON. None of the live diagnostic paths have been tested on a console.

Mods includes Character Studio, Animation Studio, Weapons Studio, and an All menus checklist of the 28 static Leonida tables in [MENU_PARITY_AUDIT.md](MENU_PARITY_AUDIT.md). Body-shape rows are preview metadata or explicitly labeled phone-demo choices. Presets are stored only on the phone. Weapon names and the animation list come from one user-imported pinned Leonida ELF and are not bundled. Favorites stay on the phone. Unmapped menu rows keep their original control type and stay disabled. The five bridge commands remain the only rows that can be sent, and only after confirmation. The Research tab can run the three-stage read-only God Mode validation from [CONSOLE_VALIDATION.md](CONSOLE_VALIDATION.md). A matching report does not enable writes.
