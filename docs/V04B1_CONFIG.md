# Leonida v0.4b1: documented settings

Source: the author's v0.4b1 release documentation (CONFIG.md, CHANGELOG.txt, TRANSLATING.md and language.json), supplied by the maintainer. This is a distinct version, loader 1.7, target game 01.002.001. No v0.4b1 binary was supplied for fingerprinting in this update.

Mods > Saved mod settings is an offline editor for the 26 documented boolean keys. Default removes a key instead of guessing the game's default. Import existing JSON, preserve unknown values, choose On/Off/Default, and export config.json. The editor does not upload or apply anything. It is not a live mod adapter.

To test with the original v0.4b1 loader, back up the console's existing /data/leonida/config.json and transfer the exported file using the author's supported file-transfer method while the game is closed. Use the original menu's Load saved settings, or deliberately enable Load on start. Preserve the loader's crash guard; do not remove its marker. Direct config transfer through LeonidaRemote requires a separately verified file-transfer integration; the ELF upload API is not a general config editor.

The official translation template has 1695 non-note keys, including UI strings and messages; this is not a count of controllable mods. The language file and AirPlay features are not integrated in this commit. The supplied documentation is not redistributed here.

Hardware verification of v0.4b1 remains pending. Do not reuse old binary fingerprints or runtime offsets. No live write functionality is enabled by this change.
