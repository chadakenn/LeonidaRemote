# LeonidaRemote 0.6.0-dev

Private development build on top of the v0.5.0 RC2 candidate. Not a public release. The RC2 APK remains the fallback.

The notes below include the v0.5.0 candidate work plus the Online tab, camera lifecycle review, Community Studio folders and backup, and the full IPL browser. The camera path was exercised in the emulator, but live QR decoding from a camera frame remains unverified. Automatic ViceOnline console operations stay disabled.

## Final validation candidate updates

- Community Studio can transfer validated v0.6 XML through documented ftpsrv FTP on port 2121. It preserves original bytes, uses a unique destination, checks the staged and installed SHA-256, honors the 200-file folder limit, and requires manual reload in Leonida. Transfer does not apply a file.
- ViceOnline puts host/join, session entry, share, QR, and scan actions first; detailed manual instructions are collapsed. It continues to require PS5-side hosting and joining; automatic session control and chat remain unavailable.
- Development-build update checking now explains that public release comparison is unavailable for a development version.
- Grok's independent comparison confirms v0.6 browsing catalogs but no command adapter. v0.4b1 and v0.5b commands remain gated by their original exact loader fingerprints.
- A permanent-certificate production-package update test remains a physical release blocker; no production-signed APK is placed in public repository artifacts.

# LeonidaRemote v0.5.0 development candidate

Adds original Leonida v0.6 / Loader 1.9 compatibility before publishing the previous release candidate. No public release or main merge has occurred.

- Exact loader, original archive, language and shared resource fingerprints reviewed. v0.6 uses the existing non-destructive installer, private original cache, selected-version startup and shared favorite identities. Unknown or modified loaders stay blocked. A saved original archive remains the imported ZIP or ELF when a phone copy of another release is present. The app keeps an additional v0.4b1 loader only when that legacy original is not already cached.
- v0.6 config and language transfers select the documented config/ and lang/ directories. The loader owns migration; app backups, readback checks and existing-file preservation remain.
- ViceOnline Hub is the Online tab, between Mods and Updates. It supports host/join guides, decimal session ID entry, private Android share, custom invitation deep links that open Online directly, generated QR invitations, image scanning, and live camera review. Local friends, nicknames, favorites, manually recorded recent players, and saved reconnect notes work offline without accounts. Invitations never carry console addresses or passwords. Automatic host, join, leave, status, and chat stay disabled.
- Community Studio imports and validates documented outfits, garage vehicles, model favorites, Spooner maps, and vehicle builds. Preview, search, folders, categories, favorites, batch import, backup and restore, export, and private sharing preserve original XML bytes. Shared XML opens Community Studio. Verified name and author edits are stored as a new file. Restore checks the backup index and each file hash before import, keeps local folder, category, and favorite when the file is already saved, and accepts an app-created backup within the documented size limits. A full library stays within the 512 KiB index, a change that would exceed it is refused, and an older oversized index is rewritten when the library opens. Version-2 teleport files have limited name/author metadata support; coordinate records remain opaque and game semantics unverified.
- v0.6 retains 70,119 animation dictionaries, 13,412 objects, 12,352 garments and 3,568 vehicle customization records through byte-identical reviewed resources. Player MP3 management retains the original directory; playback stays in the original menu.
- Read-only v0.6 runtime fingerprint candidate added. No v0.6 gameplay or automatic ViceOnline actions, live chat or session-status implementation is enabled. App validation is not physical console proof.
- Compatibility pack 4 prepared with three reviewed profiles; previous packs and permanent production signing remain unchanged.

See [ViceOnline](VICEONLINE.md), [Community Studio](COMMUNITY_STUDIO.md) and [v0.6 validation](V06_VALIDATION.md) for current evidence and release blockers. The separately fingerprinted LHM1 browser exposes 1,729 verified IPL/interior row labels in 11 groups, with version-scoped favorites. Runtime fields remain opaque. Separate wrap/livery lists and expanded live features await further review; unsupported commands stay disabled.

---

# LeonidaRemote v0.4.0 Beta

A major compatibility and usability update for the Android companion app.

## What's new

- One installer for Setup and original ZIPs: Keep both preserves release-specific filenames; replacement requires confirmation and targets only the selected version. Upload acknowledgement and stored selection are checked before startup.
- Scrollable Payloads controls, clearer operation feedback and favorites for wardrobe variants and the seven experimental settings.
- Automatic recognition of original Leonida v0.4b1 and v0.5b resources.
- Shared compatibility profiles and independent, signed, data-only updates, with offline caching and rollback.
- A searchable Favorites hub with persistent stars across supported studios. Verified shared item identities survive compatible release changes.
- Dedicated Updates tab for compatibility management.
- v0.5b resource browsing: 3,568 vehicle-part records, 12,352 garments, 1,404 outfits and original weapon customization, paired-animation and patch options.
- Seven experimental v0.5b settings: infinite health (ragdoll), no ragdoll, infinite breath, never wanted, vehicle god mode, no visual damage and infinite fuel.
- v0.5b Player MP3 library browsing and staged, integrity-checked transfers. Playback is controlled from the original menu.
- Existing v0.4b1 command support retained.

## Before updating

Install over the previous permanently signed APK. Do not uninstall a working installation just to update. Older debug-signed builds may require a one-time uninstall; this clears local app data. Keep your original release archives.

Import your exact original supported ZIP or ELF, then let the app identify it. Use offline story mode on a supported PS5/game setup and verify effects in game.

## Beta limitations

v0.5b support is partial. The seven settings have static and automated validation, but physical game effects remain unverified. Remote vehicle-part installation, weapon customization, paired-animation playback, patch execution and most other v0.5b commands remain unavailable. Player audio output and console transfers require physical testing. Do not bypass runtime checks.

Compatibility packs can update reviewed metadata for already supported formats; new executable behavior may require an APK update. Original releases and game files are not included.

[Quick start](QUICK_START.md) Â· [Compatibility](COMPATIBILITY.md) Â· [Troubleshooting](TROUBLESHOOTING.md) Â· [Report a bug](https://github.com/chadakenn/LeonidaRemote/issues)

---

# LeonidaRemote v0.3.0 Beta

Initial permanently signed Android beta for Leonida v0.4b1. Included automatic live category loading, mapped vehicle/model/weapon actions, shared original-resource imports, searchable studios, experimental wardrobe and animation playback, and AirPlay-compatible Android audio streaming.
