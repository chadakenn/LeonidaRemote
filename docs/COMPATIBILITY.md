# Leonida compatibility

LeonidaRemote checks the SHA-256 fingerprint of your original loader before selecting a compatibility profile. Renaming a file or changing its version label cannot make an unknown loader supported. Compatibility profiles contain resource metadata and capability declarations; they do not contain executable code.

| Original release | Loader version | Static resources | Android commands |
| --- | --- | --- | --- |
| v0.4b1 | 1.7 | Reviewed animation, object and first nine paged-data tables | Existing v0.4b1 controls retained with their current per-action experimental limits and runtime checks |
| v0.5b | 1.8 | Reviewed animation, object, all ten paged-data tables and original menu descriptors | Seven experimental player/vehicle settings with verified static mappings; Player MP3 library management |
| Unknown or modified release | Any | Requires a reviewed profile and supported resource format | Blocked |

## What changed in v0.5b

Static analysis of the supplied originals verified that the animation and object resource bytes are identical across these releases. They contain 70,119 animation leaves and 13,412 objects in 103 groups. Their offsets inside the loader changed, which the compatibility profiles account for.

The paged data resource changed. Its first wardrobe table grew from 12,337 to 12,352 garment records; 15 records were inserted and none were removed. The first 1,648 records are byte-identical. Tables 1 through 8 are byte-identical, including 1,404 outfit records, 1,664 character records, 1,563 places, 566 secrets and 377 effects. The tenth table contains 3,568 vehicle-part records. Its bounded four-byte unsigned ID and UTF-8 label format, ordering, uniqueness and page padding are validated for this exact table fingerprint. Part IDs remain display selections and are never treated as executable commands. A future table with the same shape but a different fingerprint stays a review candidate and is not activated.

The original Player implementation scans MP3s from `/data/leonida/player` and rejects files over 64 MiB. Android can list its root library and add an owned MP3 over the existing local FTP service after verifying the running original. A new file is staged, downloaded for SHA-256 comparison and renamed to a unique final name; existing music is preserved. Rescan and playback use the original PS5 menu. Physical song discovery, decoding and audio output still require testing.

Weapon customization, paired animations and VI-Patches show options parsed from the user's exact original menu. These views do not send unreviewed memory writes. Vehicle-part browsing likewise does not install a part. The original changelog also announces AirPlay playback improvements, stance and traffic options, aimbot, worn wardrobe items and UFO tools; announcements alone do not establish an Android command contract.

Update Studio still searches page grammars for tables that do not already have a compiled reader. One non-degenerate fit is a structural candidate. It does not copy labels, derive an address, or select a command adapter. The known v0.5b vehicle-part fingerprint is the only tenth table the app parses for display.

The changelog removes the phone remote and several original menu functions, including inventory clearing, garage slots, automatic cutscene skipping, vehicle free-look, freeze, on-foot shoulder options, strong aim assist, auto-drive speed selections, the Test Menu and alternate GUI styles. LeonidaRemote does not reuse v0.4b1 addresses for v0.5b.

## Command interface

The phone remote is a removed changelog bullet. It is not a string in either loader, and neither language template has a key containing "remote". Four language keys contain "phone" as its own word. That set is unchanged, and those keys are not a command channel. `CONFIG.md` and `TRANSLATING.md` are byte-identical. `CONFIG.md` still describes the local `config.json` toggle file from v0.4b1. That file is applied by the menu itself. It is not a phone protocol, and it still excludes spawn, movement, camera, world, outfit, and online changes.

No added or changed changelog bullet documents a WebSocket, HTTP command server, or other gameplay command channel. The v0.5b notes do document two network uses that already existed beside the menu: AirPlay audio, and copying music files through the console FTP service on port 2121. The loader contains no FTP server marker and no `2121` marker. `Active-Remote`, RTSP, `HTTP/1.1`, and `Content-Type` occur the same number of times in both loaders, and `Active-Remote` sits beside RTSP and AirPlay. Those markers stay with the audio receiver. Update Studio records them as transports and sets `replacement_documented` to false. A changelog phrase that does name a command channel becomes `command.replacement_interface` with status `review_required`. It still uses `commandAdapter: "none"` and carries no address.

The compiled v0.4b1 debugger commands stay on that loader fingerprint. They are not reused for v0.5b. v0.5b has a separate compiled adapter for seven experimental player and vehicle settings. Each setting still requires the reviewed v0.5b fingerprint, a permitted feature id, and the runtime guards described below. Unknown loaders and unreviewed command ids stay blocked. Update Studio candidates always use `commandAdapter: "none"`.

## Favorites and validation

Favorites retain their original release when an item's identity cannot be established across releases. Animation and object entries share identity when complete resource fingerprints match. Garments and outfits use the SHA-256 of each exact original record, calculated locally, so unrelated data-table changes do not discard them. Older scoped favorites are promoted only from a verified local copy of the original that owned them. Similar names alone do not establish identity. Saving, removing or browsing sends no command.

Static validation proves file identity and supported resource parsing. It does not prove a game effect, console connection or hardware behavior. Existing experimental v0.4b1 controls retain their runtime verification. Seven v0.5b boolean mappings have now been independently checked against descriptors, native consumers and script guards. Player settings cover infinite health (ragdoll), no ragdoll, infinite breath and never wanted; vehicle settings cover god mode, no visual damage and infinite fuel. Each requires the exact imported original, matching live code windows and relocated descriptors, a progressing script tick, a closed menu, unblocked game state, fresh foreground identity, story-mode consent, unchanged current value and write readback. Each edit sends one four-byte write without automatic retry. These controls are experimental until their physical effects are tested. Other gameplay mappings remain blocked. See the [mapping evidence](../compatibility/v05-basic-settings-review.json). A reproducible static comparison checks 284 existing code windows: 26 unique normalized candidates require review, 91 changed, 152 are ambiguous and 15 do not start at the decoded instruction boundaries. Of 24 direct-consumer reference windows, 22 are instruction-aligned and four produce unique candidates. No normalized match is accepted as command validation.

Import a release in Mods; its fingerprint selects the profile without a version chooser. When the debugger identifies a running release, only matching already imported resources can be selected automatically. Support management is in Updates. Use the [physical PS5 checklist](PS5_TESTING.md) before making hardware claims or considering publication.

Use [Update Studio](UPDATE_STUDIO.md) to analyze later originals locally. [Signed compatibility packs](COMPATIBILITY_PACKS.md) can add reviewed metadata for formats already supported by the app without replacing the APK. New formats or executable behavior require an app update.

## Installing your original ZIP

In Setup, choose **Install from ZIP** and select your own original release archive. The installer identifies the loader by SHA-256 and shows the detected Leonida version, loader version and release-specific ELF filename. Both v0.4b1 and v0.5b use this flow. Renamed ZIPs are acceptable when their loader and optional language template still match a reviewed original; modified loaders or templates are rejected.

Installation stores the matching loader without launching it. Older stored releases, configuration and existing translations are kept. Keep both is the default in Setup and the ZIP installer. Different releases are uploaded with the manager's keep-both mode and retain their original filenames, even when the manager groups them as the same component. An already matching filename is preserved by default. To replace that same version, select Replace this version and confirm it explicitly; another release cannot be replaced through this choice. Payload Manager does not expose stored content hashes, so existing entries are reported as filename matches, not remote fingerprint verification. Normal startup uses the selected original's matching filename and existing game/session checks. It never substitutes another stored release.
