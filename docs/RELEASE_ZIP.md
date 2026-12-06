# Install your original Leonida ZIP

Supported originals: **v0.4b1 / Loader 1.7** and **v0.5b / Loader 1.8**. Supply your own archive; LeonidaRemote does not download or redistribute it.

Already installed? Import the ZIP or ELF in Mods to save verified resources on your phone without uploading or launching anything.

1. Open **Setup > Install from ZIP** or **Payloads > Install Leonida ZIP**.
2. Choose your original archive. The app checks its loader fingerprint and optional language template, then shows the detected release, loader version and filename. Inspection works offline.
3. Connect to your confirmed PS5 on the same trusted Wi-Fi, with Payload Manager running.
4. Leave **Keep both** selected. The original filenames stay separate: `LeonidaLoader_v0.4b1.elf` and `LeonidaLoader_v0.5b.elf`. If that exact release is already listed, it is kept. Other stored releases are preserved.
5. Only to replace that same version, choose **Replace this version** and check the confirmation naming its file. A fresh manager check must still identify that exact entry; another release cannot be replaced through this choice.
6. Tap **Install to PS5**. Watch the progress and result. A new entry must be confirmed in the refreshed manager list before the app selects it for startup. A filename match is not a remote content hash check.
7. Return to Dashboard for normal story-mode startup. The installer does not launch the loader. Startup checks the game and selected release and will not launch an already identified menu again.

## Language and saved settings

English is the original default. The optional **Install language template if missing** step needs the game fully closed, no concurrent config editor, and a supported FTP service (etaHEN 1337 or ftpsrv 2121). Existing translations are kept. The app stages and checks the original template before publishing it; FTP cannot provide a transaction lock against another writer.

The installer does not write `config.json` or its crash guard. Save original-menu settings through the original menu. Documentation and other release extras are not installation files. Ambiguous archives containing multiple ELF files are rejected.

## If installation fails

Read the result before trying again. After an incomplete or unconfirmed transfer, inspect Payload Manager first; the app never retries an upload automatically. Keep both avoids cross-version component duplicate checks. If replacement points at another version, use Keep both instead.

Unknown or modified loaders, wrong-release templates, unsafe paths and malformed archives are refused. Physical installation and startup must still be checked on your PS5 before treating this candidate as validated for your setup.

## v0.6 original

Loader 1.9 uses the same fingerprint-checked installation and selected-version startup flow. Keep both preserves earlier loader filenames. The 15,808,504-byte original fits the existing bounded uploader. Optional language installation targets `/data/leonida/lang/language.json`; v0.4b1/v0.5b retain `/data/leonida/language.json`. Existing translations are preserved and readback must confirm any staged new template. No physical v0.6 installation/startup result is claimed.
