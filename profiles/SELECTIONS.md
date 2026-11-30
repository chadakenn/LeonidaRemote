# Selection preview

The v0.3 beta embedded ELF contains 327 vehicle entries in 24 classes, with contiguous class ranges and 41 explicit fallback vehicle names. The other 286 names require runtime resolution. get_item uses kVehText fallback labels where available, otherwise checks g_vehNameOk and reads g_vehName (327 records of 28 bytes). Do not fabricate missing vehicle names. Some labels may be localized or unresolved in the running game.

kWeather has 14 entries with relocated string pointers. run_action uses the selected entry's value for the weather request. This confirms the table's purpose but not live weather application. kVehGroup has seven customization group labels. kVehCat is a separate customization table, not the vehicle class table.

Android should use selection-preview.json as display metadata for class browsing, static name search and weather selection. Keep all actual commands disabled until the active backend advertises support. Display remaining vehicle names as pending, not as invented models; do not treat preview row positions as command parameters. Vehicle customization options depend on the selected vehicle and remain unverified.

Reproduce on Linux using the user's original ELF and GNU readelf:
    python3 tools/extract_selections.py /path/to/LeonidaLoader_v0.3_beta.elf --output /tmp/selections.json
    diff -u profiles/selection-preview.json /tmp/selections.json

Six local checks passed with the original ELF: reproducible export, modified loader rejection, class and vehicle totals, live-disabled flag, unique weather labels and unique customization groups. No console access or game execution was performed. Original binary not included.
