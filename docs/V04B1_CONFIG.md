# Leonida v0.4b1: documented settings

Source: the author's v0.4b1 release documentation (CONFIG.md, CHANGELOG.txt, TRANSLATING.md and language.json), supplied by the maintainer. This is a distinct version, loader 1.7, target game 01.002.001. The original v0.4b1 ELF has now been supplied and statically inspected.

Mods > Saved mod settings is an offline editor for the 26 documented boolean keys. Default removes a key instead of guessing the game's default. Import existing JSON, preserve unknown values, choose On/Off/Default, and export config.json. The editor does not upload or apply anything. It is not a live mod adapter.

To test with the original v0.4b1 loader, back up the console's existing /data/leonida/config.json and transfer the exported file using the author's supported file-transfer method while the game is closed. Use the original menu's Load saved settings, or deliberately enable Load on start. Preserve the loader's crash guard; do not remove its marker. Direct config transfer through LeonidaRemote requires a separately verified file-transfer integration; the ELF upload API is not a general config editor.

The official translation template has 1695 non-note keys, including UI strings and messages; this is not a count of controllable mods. The language file and AirPlay features are not integrated in this commit. The supplied documentation is not redistributed here.

The loader is 8,952,896 bytes (SHA-256 dd965f19b3da7ae409fa0b73bcfbbe11d144b419355d14400f0da5efde3a88f7). Its embedded ELF starts at 0x40ee0, size 0x9e0d0, SHA-256 5963f76f3ba827e67877d6a43947f7e660a4f43c954c2bc165109688d64f18f2. Three executable-window hashes are independently calculated and added to the version recognizer. Static descriptor scanning found 33 candidate groups and 766 rows, not a complete verified menu tree. The import catalog now supports both v0.4b and v0.4b1. Hardware verification of v0.4b1 remains pending. Do not reuse old binary fingerprints or runtime offsets. No live write functionality is enabled by this change.
