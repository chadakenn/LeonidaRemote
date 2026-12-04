# Leonida compatibility

LeonidaRemote checks the SHA-256 fingerprint of your original loader before selecting a compatibility profile. Renaming a file or changing its version label cannot make an unknown loader supported. Compatibility profiles contain resource metadata and capability declarations; they do not contain executable code.

| Original release | Loader version | Static resources | Android commands |
| --- | --- | --- | --- |
| v0.4b1 | 1.7 | Reviewed animation, object and first nine paged-data tables | Existing v0.4b1 controls retained with their current per-action experimental limits and runtime checks |
| v0.5b | 1.8 | Reviewed animation, object and first nine paged-data tables | Unsupported: original changelog removes the phone remote; no independently reviewed replacement mapping |
| Unknown or modified release | Any | Requires a reviewed profile and supported resource format | Blocked |

## What changed in v0.5b

Static analysis of the supplied originals verified that the animation and object resource bytes are identical across these releases. They contain 70,119 animation leaves and 13,412 objects in 103 groups. Their offsets inside the loader changed, which the compatibility profiles account for.

The paged data resource changed. Its first wardrobe table grew from 12,337 to 12,352 garment records. The compiled garment grammar is unchanged: 15 records were inserted and none were removed. The first 1,648 records are byte-identical. Tables 1 through 8 are byte-identical, including 1,404 outfit records, 1,664 character records, 1,563 places, 566 secrets and 377 effects.

A tenth table was added. It is 188 pages. The page grammar used for the first nine tables has one non-degenerate fit: a 2-byte count, a 4-byte opaque prefix, and one UTF-8 label. That fit describes 3,568 records, and all 3,568 prefixes are distinct. Prefixes of 5 through 14 bytes also parse, but only by moving label bytes into the prefix; they are the same records. The prefixes do not match Jenkins one-at-a-time over the label. A v0.5b changelog bullet announces 3,568 vehicle-customization names, which is the same integer, and that is the only count correspondence found. The identifier algorithm is still unknown, the labels are not exposed, and `catalog.vehicle_parts` stays `review_required`. The Android reader still does not emit this table.

The same grammar search does not override the nine compiled layouts. It is a candidate finder for tables that do not already have one.

## Announced v0.5b features

These rows are keyword and structure observations. None is a command mapping.

| Feature | What was observed | Android commands |
| --- | --- | --- |
| Vehicle customization | Tenth-table candidate above, plus language keys for stance, camber, ride height and wheel size | Unsupported |
| Wardrobe | 15 new garment records in the existing grammar; language keys for worn items; the variant table is unchanged | Unsupported |
| Weapon customization | Language keys for an aimbot, silent aim, a weapon editor and hidden weapons. No new weapon table was found | Unsupported |
| Paired animations | Language keys for paired actions. The animation resource is byte-identical, so these are not new dictionary entries | Unsupported |
| Music player | Language keys for an MP3 player and AirPlay auto-pause. No new audio resource format was found. The language file and the changelog name different player directories, so neither path is selected | Unsupported |
| VI-Patches | Language keys for a patch menu. Changelog bullets did not match that keyword. No patch table or command adapter was found | Unsupported |
| Traffic | Language keys for traffic density. No new traffic table was found | Unsupported |
| UFO | Language keys containing that keyword. No new resource table was found | Unsupported |

The original changelog also announces vehicle, wardrobe, weapon, animation, and music items. A changelog sentence does not establish an Android command interface. Update Studio records keyword counts and can note when a bullet contains the same integer as an unreviewed table. It does not copy the sentence, derive an address, or select a command adapter.

Menu structure was compared without reusing v0.4b1 descriptor offsets. Each loader contains one nested ELF image. The v0.4b1 image is the pinned menu: offset 265,952, 647,376 bytes, SHA-256 `5963f76f3ba827e67877d6a43947f7e660a4f43c954c2bc165109688d64f18f2`, and it ends at the animation resource. The v0.5b image is a different file at offset 584,672, 659,608 bytes, SHA-256 `58a19ce879a3f4a60e15bc3d8f99819fff2a084d9edabe04c61c7b1a63b179f7`, and it ends 8 bytes before the animation resource. Both images have the same section names. Neither has a `.symtab` section. Both have `.dynsym`. The language templates differ by 263 added keys and 25 removed keys, with no changed values. Those keys are not copied into reports.

The changelog removes the phone remote and several original menu functions, including inventory clearing, garage slots, automatic cutscene skipping, vehicle free-look, freeze, on-foot shoulder options, strong aim assist, auto-drive speed selections, the Test Menu and alternate GUI styles. LeonidaRemote does not reuse v0.4b1 addresses for v0.5b.

## Command interface

The phone remote is a removed changelog bullet. It is not a string in either loader, and neither language template has a key containing "remote". Four language keys contain "phone" as its own word. That set is unchanged, and those keys are not a command channel. `CONFIG.md` and `TRANSLATING.md` are byte-identical. `CONFIG.md` still describes the local `config.json` toggle file from v0.4b1. That file is applied by the menu itself. It is not a phone protocol, and it still excludes spawn, movement, camera, world, outfit, and online changes.

No added or changed changelog bullet documents a WebSocket, HTTP command server, or other gameplay command channel. The v0.5b notes do document two network uses that already existed beside the menu: AirPlay audio, and copying music files through the console FTP service on port 2121. The loader contains no FTP server marker and no `2121` marker. `Active-Remote`, RTSP, `HTTP/1.1`, and `Content-Type` occur the same number of times in both loaders, and `Active-Remote` sits beside RTSP and AirPlay. Those markers stay with the audio receiver. Update Studio records them as transports and sets `replacement_documented` to false. A changelog phrase that does name a command channel becomes `command.replacement_interface` with status `review_required`. It still uses `commandAdapter: "none"` and carries no address.

The compiled gameplay commands remain the v0.4b1 debugger adapter. They require that loader fingerprint, a reviewed profile, and a verified or experimental command capability. v0.5b does not receive those commands.

## Favorites and validation

Favorites retain their original release when an item's identity cannot be established across releases. Animation dictionary entries and object catalog entries can share identity when their complete resource fingerprints match. Similar names alone do not make two favorites equivalent. Saving, removing or browsing a favorite sends no command.

Static validation proves file identity and supported resource parsing. It does not prove a game effect, console connection or hardware behavior. Existing experimental v0.4b1 controls still require their original runtime verification. v0.5b's new gameplay features and additional data table remain unverified.

Use [Update Studio](UPDATE_STUDIO.md) to analyze later originals locally. [Signed compatibility packs](COMPATIBILITY_PACKS.md) can add reviewed metadata for formats already supported by the app without replacing the APK. New formats or executable behavior require an app update.
