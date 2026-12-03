# App guide

[Home](../README.md) · [Beginner setup](QUICK_START.md)

The five bottom tabs keep setup and everyday use separate.

| Tab | What to do |
| --- | --- |
| Setup | Find/save your PS5 address, inspect the connection, install the original ZIP, open diagnostics. |
| Dashboard | Check console/game status, confirm story mode when prompted, open Payload Manager. |
| Payloads | Install ZIP, upload a standalone ELF to storage, inspect stored payloads. |
| Mods | Experimental live God Mode and 24 other typed settings, saved settings, and searchable resource libraries. |
| Updates | Check GitHub app releases and component updates. Public signed app releases are not configured. |

## Live controls (offline story mode)

On the Mods homepage, use Live God Mode or Live controls (24 settings). Confirm offline story mode, close the original menu, select a category and read the current values. Use the switches or speedometer choices. The phone checks the running version and state before each write and reads the result back. A confirmed value is not proof of the gameplay effect. If a command fails, inspect the original menu before retrying. Spawning, character selection and animation playback remain browse-only. See [the live settings guide](LIVE_SETTINGS.md).

## Original menu controller and radio

The optional native controller page sends explicit D-pad and face-button presses to a separately installed/running compatible PBS instance. It requires watching the original TV menu and is not direct catalog action support. No automatic deployment. Radio offers an experimental native sender for local 44.1 kHz stereo 16-bit PCM WAV files, plus receiver discovery and external sender handoff for other audio. Both new paths need hardware validation.

## Import once, browse offline

Use Install from ZIP in Setup. The verified loader is stored privately on the phone. The installer now caches the verified loader and optional language template and reloads them without Wi-Fi after a restart. If you imported with build #79, choose the ZIP once again to create the new cache. The saved ELF should still restore independently.

- All menus: navigate the 55 indexed static pages and 751 rows, or search across the static catalog. Dynamic lists still require the original running menu.
- Weapons: search 111 labels and filter the 14 categories.
- Animation: search 70,119 records, use the category picker, tap an entry for its original path, and use favorites or recently viewed entries. Recent history is local.
- Character: search 1,664 display labels from the pinned release. No outfit preview or model changing yet.
- Vehicle: expand 24 classes (327 total records); 41 static names are available. The remaining 286 names need runtime resolution, so the app shows counts instead of invented names.
- Saved mod settings: choose On/Off/Default for documented config rows and store named presets on the phone. Export JSON or use the experimental FTP transfer while the game is closed.

![Updated Mods and model studios](images/android-studios-preview.webp)

The updated Mods homepage, Character Studio (1,664 labels) and Vehicle Studio (327 records, 24 classes) were observed on a real Android phone offline on December 2, 2026. Earlier screenshots show build #79. Package restoration after force-stop, category expansion, search and animation history still need explicit testing. These screenshots do not prove console-side transfer or live mod control.
