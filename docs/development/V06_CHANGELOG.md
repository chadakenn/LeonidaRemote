# Draft changelog: LeonidaRemote 0.6.0

Unpublished draft. The public prerelease notes, when a release is later cut from `main`, come from `docs/RELEASE_NOTES.md`. Do not publish this file as a GitHub Release.

## Added

- Exact recognition of original Leonida v0.6 / Loader 1.9, with the existing v0.4b1 and v0.5b originals.
- Online tab for the ViceOnline hub: host and join guides, decimal session IDs, private Android sharing, invitation links that open Online, generated QR codes, image scanning, and live-camera review.
- Local friends, nicknames, favorites, recent players, and saved reconnect notes. These stay on the phone and need no account.
- Community Studio for documented outfits, garage vehicles, model favorites, Spooner maps, vehicle builds, and version-2 teleport name and author metadata.
- Community search, folders, categories, favorites, batch import, backup, merge restore, export, and sharing. A shared XML file opens Community Studio.
- IPL browser for all 1,729 stored labels in 11 groups, including the 40 repeated records in every group they belong to.
- Version-aware v0.6 config and language paths. The original loader owns migration.
- Prepared compatibility pack 4, with offline cache and rollback. The pack is unpublished.
- One installer for v0.4b1, v0.5b, and v0.6, with Keep both by default.

## Changed

- The bottom bar is Setup, Dashboard, Payloads, Mods, Online, Updates.
- A saved original archive remains the imported ZIP or ELF when a phone copy of another release is present. An additional v0.4b1 loader is kept only when that legacy original is not already cached.
- A full Community Studio library stays inside the 512 KiB index. A change that would exceed the index is refused, and an older oversized index is rewritten when the library opens.
- Verified community name and author edits are saved as a new file. Restore merges into the phone library and keeps local files that are absent from the backup.

## Unchanged

- Automatic ViceOnline host, join, leave, status, and chat stay unavailable.
- v0.6 gameplay commands stay disabled. The reviewed profile uses no v0.6 command adapter.
- v0.4b1 controls and the seven experimental v0.5b settings stay as previously documented.
- Invitations stay canonical decimal IDs. Passwords and console addresses stay out of links.
- CameraX stays on 1.4.1.
- Permanent production signing and the v0.5.0 RC2 fallback APK stay in place.

## Not in this draft

- Physical PS5 installation, startup, gameplay, FTP, or two-console ViceOnline results.
- A public version number of `0.6.0`. The development version remains `0.6.0-dev` until that release commit.
