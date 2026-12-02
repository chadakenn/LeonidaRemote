# Feature profiles

> **Historical development research.** The active Android app supports Leonida v0.4b1 only. Do not use the older v0.3 offsets, tools or profile as a current installation guide. Start with the [project README](../README.md) and [beginner setup](../docs/QUICK_START.md). These original notes are retained for reproducibility, not current hardware support.

leonida-v0.3-beta.json is a static inventory of 76 candidate controls in nine groups. The original embedded menu contains 398 function symbols, 1145 object symbols and 652 objects whose names begin g_. These counts are not mod counts.

Each entry has a stable UI ID, label, category, proposed control kind, candidate symbol names, evidence level and live_enabled=false. Label-and-symbol means the label and candidate names were observed during inspection, but their association and behavior are hypotheses. Code-reference means disassembly references the candidate object in execution code; this still does not prove a UI label association, action value or runtime effect. Some labels recur in multiple menus (e.g. Invincible, Type model name). This is not a complete menu map, nor an executable address table. Preserve the five initial HTTP command IDs. Additional IDs are catalog-only until their request and result semantics are confirmed.

## Integration priorities

1. Player God Mode: compare requested and tracked states with the existing read-only observer. Observe temporary overrides and character changes.
2. Vehicle repair: g_vFix is read and cleared by script_hook. A cleared request is not proof of a repaired vehicle. Establish exact action encoding and prerequisites.
3. Teleport: g_tpReq is read and cleared by teleport_tick; g_tpKind, g_tpFwd, g_tpUpAlt and saved-position fields suggest distinct request variants. Do not equate the auto-waypoint setting with a one-shot teleport.
4. Vehicle spawner: g_vsIdx, g_vsReq and veh_spawn_tick.args appear in a multi-stage pipeline. kVeh and kVehCat tables exist. Do not assume struct layout, index ordering, completion or model-name encoding.
5. Weather/time: kWeather and kTime tables exist; g_wxReq is read and cleared, and g_tmFreeze is tested. Verify allowed values and transitions.
6. Model, outfit, animation and entity spawning: defer until basic commands work. External data may be required (menu text references spawn.bin and the loader helper).

Android can render this catalog as preview metadata, but must only enable commands explicitly supported by the active backend. Keep simulator success separate from console success. No third-party binaries or game assets included.

Run python3 tools/validate_profile.py from repository root. Optional --elf verifies the original loader hash and embedded menu identity, and checks that labels and candidate symbols occur in the embedded binary using GNU readelf and strings. This does not establish semantics. No live operations are performed.
