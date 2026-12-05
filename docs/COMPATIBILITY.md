# Leonida compatibility

LeonidaRemote checks the SHA-256 fingerprint of your original loader before selecting a compatibility profile. Renaming a file or changing its version label cannot make an unknown loader supported. Compatibility profiles contain resource metadata and capability declarations; they do not contain executable code.

| Original release | Loader version | Static resources | Android commands |
| --- | --- | --- | --- |
| v0.4b1 | 1.7 | Reviewed animation, object and first nine paged-data tables | Existing v0.4b1 controls retained with their current per-action experimental limits and runtime checks |
| v0.5b | 1.8 | Reviewed animation, object, all ten paged-data tables and original menu descriptors | Seven experimental player/vehicle settings with verified static mappings; Player MP3 library management |
| v0.6 | 1.9 | Same animation, object and paged-data bytes as v0.5b, at new offsets. One added LHM1 catalog is structural only | Blocked. The unreviewed candidate is not installed |
| Unknown or modified release | Any | Requires a reviewed profile and supported resource format | Blocked |

## What is known about v0.6

Offline comparison of the supplied archives found loader `v0.6`, embedded loader version `1.9`, and SHA-256 `c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0`. The loader is 15,808,504 bytes. That fits the current 16 MiB profile limit, with 968,712 bytes of headroom. A larger future loader is rejected before a candidate is written.

The animation, paged-data and object resources are byte-identical to v0.5b, including all ten tables. Their offsets changed. Identical bytes preserve catalog identity for favorites. They do not preserve command addresses, and v0.5b mappings are not reused. No changelog phrase documents a replacement command channel. The candidate profile stays `reviewed: false` with `commandAdapter: "none"`. It is stored at `compatibility/candidates/leonida-v0.6.unreviewed.json` and is not part of the built-in profile list, so Setup will not install or launch this loader until a reviewed profile is added deliberately.

A new `LHM1` block follows the object resource. It stores 11 groups and 1,729 rows of 64 bytes. Those rows are 1,689 distinct records plus 40 exact copies. Every copy is listed once in the first group and once in one of 6 other groups, and no group contains an internal duplicate. The 2,526 links are not row or group indexes. On each side, 1,793 link words also occur in a row identity prefix and 733 do not, so the link layout stays undecoded. The eight prefix words are counted for zeros and distinct values. Words 2 through 7 stay undecoded, and 120 rows store zeros in words 2 through 5. Update Studio reports these counts and a fingerprint only. It omits row labels and does not create a load command. No sum of the 11 group sizes equals the changelog's 1,692, that number is not a header field, and it does not appear as ASCII in the loader. The changelog's 9 categories are a separate description from these 11 groups. The 3-record gap between 1,689 distinct rows and 1,692 is not explained by the table.

The original README documents startup as an ELF send to port 9021 with ps5debug already running, then story mode. That is a documented requirement, not a physical test result from this analysis. New configuration directories are described in [v0.6 resources](development/V06_RESOURCES.md). ViceOnline and community XML have their own interface notes and do not enable multiplayer or gameplay commands.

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
