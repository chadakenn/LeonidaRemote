# Static menu dispatch investigation

Source: original v0.3 beta loader and embedded menu with the fingerprints in extract_dispatch.py.

Disassembly establishes two principal dispatch paths. pad_hook calls get_item to obtain a descriptor, then run_action for ordinary actions (and some selectors with associated actions), or change for toggles, integer sliders and selectors. change also updates g_valRev and, for certain controls, pending menu state. run_action uses a dispatch table and includes a conditional guard involving g_guardBad and the relationship between g_frame and g_scriptFrame. Some branches submit requests for game-side processing, whereas others update menu settings or call additional functions. It is not a public remote API and calling it from an arbitrary thread would not preserve the original execution context.

## Extracted descriptor totals
28 static page tables contain 461 64-byte descriptors: 111 action, 67 submenu, 111 toggle, 54 slider, 42 selector, 13 other, 63 heading. 118 descriptors (including seven selectors) have action dispatch tags spanning 38 distinct tags. These counts exclude dynamic menu construction and do not represent unique mods.

## Corrections to initial inventory
- Open doors, Random style and Delete previous spawn are toggles, not one-shot actions.
- Delete previous spawn refers to g_vsReplace; Delete last spawned is a distinct action.
- Auto teleport to waypoint refers to g_mbAutoWp, not g_wTeleport.
- Player and vehicle God mode are separate toggles (g_sGod and g_vGod).
- Weather selection resolves a preset through kWeather before submitting the request; a displayed row index is not itself a verified remote command.
- Integer slider display bounds include sweat 0–100 step 10, jump height 1–10 step 1, forward distance 5–500 step 5, hour 0–23, minute 0–59. These are UI bounds, not verified game units or a live API.

Generate a local descriptor catalog from the user's original ELF:
    python3 tools/extract_dispatch.py /path/to/LeonidaLoader_v0.3_beta.elf --include-rows --output /tmp/dispatch-profile.json

The tool uses GNU readelf, rejects unknown fingerprints, and exports display metadata only. It does not export callable addresses, implement a remote dispatcher, or access the PS5. Static control type and associated symbols can inform the UI, but successful execution still requires runtime evidence. Existing Android API IDs preserved. All live features remain disabled.

11 local extraction checks passed on the original ELF; existing 20 Python tests and 6 native host tests passed. GitHub CI and live console tests are not verified by this report.
