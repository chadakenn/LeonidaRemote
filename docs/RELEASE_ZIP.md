# Install the original Leonida release ZIP

Supported: original Leonida v0.4b1 (loader 1.7). The ZIP is user-provided; the app does not download or redistribute the original release.

> Already installed on PS5? Use Mods > Import ZIP or ELF once. This saves the verified resource file locally, with no upload or launch. The steps below are only for a new console installation.

1. Open Setup > Install from ZIP, or Payloads > Install Leonida ZIP.
2. Choose the original release archive from Downloads. Do not extract it first. Archive inspection works offline.
3. The app checks the loader's pinned SHA-256 and, if included, the original language template's SHA-256. Unsafe paths, duplicate entries and oversized archives are rejected. It saves the verified loader on the phone for all studios and caches the verified subset for offline restart.
4. Connect to your confirmed PS5 on the same private network with Payload Manager running. Tap Install to PS5. The loader is stored through Payload Manager and the new named slot is checked in a fresh list. An existing exact filename is kept, not overwritten; its remote contents are not hash-verified.
5. Optional: select Install language template if missing. For this step the game must be closed, there must be no concurrent editor, and a supported FTP server must be running (etaHEN 1337 or ftpsrv 2121). The app checks the directory listing, stages and verifies the template, rechecks existence, then renames it and reads it back. Existing translations are kept. FTP is unencrypted and cannot provide an atomic no-overwrite guarantee against concurrent writers.
6. Return to Dashboard for normal startup. The installer itself does not execute any payloads. Open the original menu in story mode with R3 + D-pad Right, as specified by the author.

The loader is the only required release file. The unfilled language template is optional; English is the default. The original menu generates config.json using Settings > Save settings. The installer never creates or changes config.json or its crash guard. CONFIG.md, TRANSLATING.md and CHANGELOG.txt are documentation, not console installation files. Unrelated payloads in repackaged archives are ignored. Firmware-compatible jailbreak, debugger and manager prerequisites remain separate.

If a transfer fails, the UI reports incomplete installation and any successful loader storage; check the manager before retrying. No automatic retry of mutation requests. The offline ZIP verification and three resource screens were confirmed on Android #79. The new persistence and console transfer still require testing.
