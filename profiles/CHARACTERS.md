# Character, outfit and animation preview

The original v0.3 beta loader includes embedded anims.bin (LAN1), data.bin (LDT1) and spawn.bin (LSP1) resources; they are not distributed by this repository.

The model-name routine in the menu uses data table 4. Offline parsing of its 80 512-byte pages produced 1664 nonempty model labels, 1662 unique display names. The model category ranges cover the entire table contiguously. UI must distinguish duplicate names; display positions and names are not validated command parameters.

Wardrobe has 3 root labels and 11 group labels, including the internal "Body (do not offer)" group. Do not offer that group. Outfit menu labels include save, load, clear, random and undo. The loader references /data/leonida/outfits.cfg; preserve existing presets and do not assume its format is stable.

The menu has 14 counted animation categories totaling 70119 advertised entries. The underlying 6688629-byte LAN1 resource is present locally, but its full dictionary/clip index is not decoded yet. These counts are not verified unique playable clips. Do not mistake kAnims (HUD animations) for the character animation library. Target, radius, loop and stop labels exist; runtime parameter semantics are not established.

Android may use character-preview.json for display-only categories. Full model names can be generated locally from a user's own original ELF. Do not redistribute the original embedded resources, and keep live actions disabled pending version-specific validation.

Reproduce from repository root on Linux with Python 3 and GNU readelf:
    python3 tools/extract_characters.py /path/to/LeonidaLoader_v0.3_beta.elf --output /tmp/character-preview.json
    diff -u profiles/character-preview.json /tmp/character-preview.json
    python3 tools/extract_characters.py /path/to/LeonidaLoader_v0.3_beta.elf --include-model-names --output /tmp/local-model-names.json

Nine local extraction checks passed, including fingerprint rejection, reproducibility, category coverage, duplicate display-name accounting and disabled live state. Existing 20 Python tests and 6 native host tests also passed locally. No live console test performed. No Android branch changes.
