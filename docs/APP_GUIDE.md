# App guide

[Home](../README.md) · [Beginner setup](QUICK_START.md)

The five bottom tabs keep setup and everyday use separate.

| Tab | What to do |
| --- | --- |
| Setup | Find/save your PS5 address, inspect the connection, install the original ZIP, open diagnostics. |
| Dashboard | Check console/game status, confirm story mode when prompted, open Payload Manager. |
| Payloads | Install ZIP, upload a standalone ELF to storage, inspect stored payloads. |
| Mods | Saved settings and searchable resource libraries. No live game commands yet. |
| Updates | Check GitHub app releases and component updates. Public signed app releases are not configured. |

## Import once, browse offline

Use Install from ZIP in Setup. The verified loader is stored privately on the phone. The installer now caches the verified loader and optional language template and reloads them without Wi-Fi after a restart. If you imported with build #79, choose the ZIP once again to create the new cache. The saved ELF should still restore independently.

- All menus: expand or collapse provisional groups, or search all labels. These are 766 static labels in 33 candidate groups, not an exact hierarchy.
- Weapons: search 111 labels and filter the 14 categories.
- Animation: search 70,119 records, use the category picker, tap an entry for its original path, and use favorites or recently viewed entries. Recent history is local.
- Character: search 1,664 display labels from the pinned release. No outfit preview or model changing yet.
- Vehicle: expand 24 classes (327 total records); 41 static names are available. The remaining 286 names need runtime resolution, so the app shows counts instead of invented names.
- Saved mod settings: choose On/Off/Default for documented config rows and store named presets on the phone. Export JSON or use the experimental FTP transfer while the game is closed.

The new screens, persistence, animation history and categories require Android testing. Existing screenshots show the earlier #79 layout. They do not prove console-side transfer or live mod control.
