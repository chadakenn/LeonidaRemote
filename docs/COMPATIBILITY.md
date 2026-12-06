# Leonida compatibility

LeonidaRemote checks the SHA-256 fingerprint of your original loader before selecting a compatibility profile. Renaming a file or changing its version label cannot make an unknown loader supported. Compatibility profiles contain resource metadata and capability declarations; they do not contain executable code.

| Original release | Loader version | Static resources | Android commands |
| --- | --- | --- | --- |
| v0.4b1 | 1.7 | Reviewed animation, object and first nine paged-data tables | Existing v0.4b1 controls retained with their current per-action experimental limits and runtime checks |
| v0.6 | 1.9 | Shared LAN1/LDT1/LSP1 catalogs verified against exact original; new config/lang paths and Player directory | None; ViceOnline invitations/manual workflow only |
| v0.5b | 1.8 | Reviewed animation, object, all ten paged-data tables and original menu descriptors | Seven experimental player/vehicle settings with verified static mappings; Player MP3 library management |
| Unknown or modified release | Any | Requires a reviewed profile and supported resource format | Blocked |

## What changed in v0.5b

Static analysis of the supplied originals verified that the animation and object resource bytes are identical across these releases. They contain 70,119 animation leaves and 13,412 objects in 103 groups. Their offsets inside the loader changed, which the compatibility profiles account for.

The paged data resource changed. Its first wardrobe table grew from 12,337 to 12,352 garment records; all earlier garment records retain their exact bytes. Tables 1 through 8 are byte-identical, including 1,404 outfit records, 1,664 character records, 1,563 places, 566 secrets and 377 effects. The tenth table contains 3,568 vehicle-part records. Its bounded four-byte unsigned ID and UTF-8 label format, ordering, uniqueness and page padding are validated. Part IDs remain display selections and are never treated as executable commands.

The original Player implementation scans MP3s from `/data/leonida/player` and rejects files over 64 MiB. Android can list its root library and add an owned MP3 over the existing local FTP service after verifying the running original. A new file is staged, downloaded for SHA-256 comparison and renamed to a unique final name; existing music is preserved. Rescan and playback use the original PS5 menu. Physical song discovery, decoding and audio output still require testing.

Weapon customization, paired animations and VI-Patches show options parsed from the user's exact original menu. These views do not send unreviewed memory writes. Vehicle-part browsing likewise does not install a part. The original changelog also announces AirPlay playback improvements, stance and traffic options, aimbot, worn wardrobe items and UFO tools; announcements alone do not establish an Android command contract.

The changelog removes the phone remote and several original menu functions, including inventory clearing, garage slots, automatic cutscene skipping, vehicle free-look, freeze, on-foot shoulder options, strong aim assist, auto-drive speed selections, the Test Menu and alternate GUI styles. LeonidaRemote does not reuse v0.4b1 addresses for v0.5b.

## Favorites and validation

Favorites retain their original release when an item's identity cannot be established across releases. Animation and object entries share identity when complete resource fingerprints match. Garments and outfits use the SHA-256 of each exact original record, calculated locally, so unrelated data-table changes do not discard them. Older scoped favorites are promoted only from a verified local copy of the original that owned them. Similar names alone do not establish identity. Saving, removing or browsing sends no command.

Static validation proves file identity and supported resource parsing. It does not prove a game effect, console connection or hardware behavior. Existing experimental v0.4b1 controls retain their runtime verification. Seven v0.5b boolean mappings have now been independently checked against descriptors, native consumers and script guards. Player settings cover infinite health (ragdoll), no ragdoll, infinite breath and never wanted; vehicle settings cover god mode, no visual damage and infinite fuel. Each requires the exact imported original, matching live code windows and relocated descriptors, a progressing script tick, a closed menu, unblocked game state, fresh foreground identity, story-mode consent, unchanged current value and write readback. Each edit sends one four-byte write without automatic retry. These controls are experimental until their physical effects are tested. Other gameplay mappings remain blocked. See the [mapping evidence](../compatibility/v05-basic-settings-review.json). A reproducible static comparison checks 284 existing code windows: 26 unique normalized candidates require review, 91 changed, 152 are ambiguous and 15 do not start at the decoded instruction boundaries. Of 24 direct-consumer reference windows, 22 are instruction-aligned and four produce unique candidates. No normalized match is accepted as command validation.

Import a release in Mods; its fingerprint selects the profile without a version chooser. When the debugger identifies a running release, only matching already imported resources can be selected automatically. Support management is in Updates. See the [physical PS5 checklist](PS5_TESTING.md) for hardware verification; static validation alone does not establish game effects.

Use [Update Studio](UPDATE_STUDIO.md) to analyze later originals locally. [Signed compatibility packs](COMPATIBILITY_PACKS.md) can add reviewed metadata for formats already supported by the app without replacing the APK. New formats or executable behavior require an app update.

## Installing your original ZIP

In Setup, choose **Install from ZIP** and select your own original release archive. The installer identifies the loader by SHA-256 and shows the detected Leonida version, loader version and release-specific ELF filename. Both v0.4b1 and v0.5b use this flow. Renamed ZIPs are acceptable when their loader and optional language template still match a reviewed original; modified loaders or templates are rejected.

Installation stores the matching loader without launching it. Older stored releases, configuration and existing translations are kept. Keep both is the default in Setup and the ZIP installer. Different releases are uploaded with the manager's keep-both mode and retain their original filenames, even when the manager groups them as the same component. An already matching filename is preserved by default. To replace that same version, select Replace this version and confirm it explicitly; another release cannot be replaced through this choice. Payload Manager does not expose stored content hashes, so existing entries are reported as filename matches, not remote fingerprint verification. Normal startup uses the selected original's matching filename and existing game/session checks. It never substitutes another stored release.

## v0.6 / Loader 1.9

Original ZIP SHA-256: `b745d575967c32ce6d214258b2cbd7a92f124f19c54684495566b8fd801c4ba0`.
Loader SHA-256: `c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0`, 15,808,504 bytes.

The loader fits the existing 16 MiB verified-original import/upload bound. ZIP inputs remain bounded to 32 MiB compressed / 64 MiB expanded; generic phone ELF transport retains its separate 128 MiB ceiling. Legacy readers retain their pinned limits. No unrestricted increase was needed.

CONFIG.md documents `/data/leonida/config/config.json`; TRANSLATING.md documents `/data/leonida/lang/language.json`. App transfer targets follow the selected verified profile, while legacy releases keep their previous paths. The app does not perform the loader's migration, modify crash guards or overwrite existing translations. The loader itself migrates old files.

The v0.6 animation, data and object blobs match v0.5b exactly. Existing resource and per-record identities carry shared favorites; version-specific command favorites do not gain availability. The reviewed profile selects `commandAdapter: v06-settings` and allows only the operations whose v0.6 mailboxes were checked against the original menu. Teleports, weapons, vehicle-part installation, and the other player and vehicle booleans stay unsupported. Physical gameplay validation is still pending.

The separate LHM1 block stores 1,729 rows in 11 groups. Those rows are 1,689 distinct 64-byte records plus 40 exact copies. Each copy stays in its own group; the browser does not delete a membership to hide a repeat. Prefix words and links stay undecoded and are not coordinates or load commands. Update Studio's `pipeline` command compares a new ZIP with every reviewed profile, names reusable catalog bytes and changed `/data/leonida` paths, and writes an unreviewed candidate. It never replaces a reviewed profile and never approves a command mapping.

Runtime identity uses three unrelocated executable code windows checked against the original embedded ELF. This is a read-only identification candidate at the existing menu mapping, not proof that a physical PS5 is running correctly. It never enables older command adapters or reads their readiness counters. The physical startup and duplicate-launch checks remain release blockers.

[Community XML](COMMUNITY_STUDIO.md) support follows the original v0.6 documentation; validated files can be transferred through the documented ftpsrv service and must be reloaded manually in the original menu. [ViceOnline invitations](VICEONLINE.md) are a LeonidaRemote format, separate from the original's networking protocol. The shipped PC web-rendering server does not establish a session-control interface. Browser/TV commands and unverified extended resource formats remain disabled. Grok's independently reviewed [studio compatibility report](development/V06_STUDIO_COMPATIBILITY.md) confirms shared browse catalogs but no v0.6 command adapter; v0.4b1 routes and v0.5b mappings remain pinned to their original loader fingerprints.
