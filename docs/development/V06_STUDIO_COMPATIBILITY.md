# v0.6 studio compatibility research

Independent comparison of characters, outfits, garments, vehicles, and animations across the reviewed v0.4b1, v0.5b, and v0.6 profiles. This note records reusable browsers and exact command blockers. It does not enable a command, change a reviewed profile, or bypass a runtime check.

The regression is `V06StudioCompatibilityTest`. The private-original half runs when `LEONIDA_RESOURCES` points at the user's original ZIPs. Those ZIPs stay outside Git.

## Reusable browsing

| Studio | v0.4b1 | v0.5b | v0.6 | Reuse |
| --- | --- | --- | --- | --- |
| Animations | LAN1, 70,119 leaves | Same bytes, different loader offset | Same bytes as both | `UniversalCatalog` LAN1 reader and `dict:` favorite identities |
| Objects | LSP1, 13,412 records | Same bytes, different offset | Same bytes as both | LSP1 reader and `catalog:` identities |
| Garments | 12,337 records | 12,352 records | Same data bytes as v0.5b | Record SHA-256 identities. The 12,337 older records match. Fifteen records exist only on v0.5b and v0.6 |
| Outfits | 1,404 records | Same record bytes | Same record bytes as both | `OUTFIT:` identities and record digests |
| Characters | 1,664 LDT1 rows | Same rows | Same rows | Display rows inside `catalog.data`. Favorite keys stay release-scoped |
| Vehicle parts | No reviewed table | 3,568 sorted part IDs | Same part rows as v0.5b | `V05Resources.vehicleParts` for browsing. v0.4b1 refuses this reader |
| Vehicle models | v0.4b1 menu page, 327 entries | No shared resource blob | No shared resource blob | No portable model catalog |
| Paired animations, worn items, weapon options, patches | v0.4b1 direct commands where already pinned | Descriptors from the v0.5b menu window only | No `catalog.controls` capability | Descriptor reader requires the v0.5b loader hash |

Animation and object resource offsets differ on every release. A matching SHA-256 does not make a v0.4b1 address valid in the v0.6 loader.

## Command blockers

`commandAdapter` is pinned to one loader fingerprint:

- v0.4b1 uses `v04b1` and loader `dd965f19b3da7ae409fa0b73bcfbbe11d144b419355d14400f0da5efde3a88f7`.
- v0.5b uses `v05-basic` and loader `7e9e78eef279ffd912852583ba4f0bc6176b4fad316f711b807663427a871338`.
- The reviewed v0.6 profile uses `v06-settings` and loader `c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0`. Unreviewed candidates stay on `none`.

Copying `v04b1` or `v05-basic` onto the v0.6 profile fails validation. `requireCommand` also requires the observed loader hash to match the profile. A verified browse capability is not a command: `catalog.animations`, `catalog.data`, `catalog.objects`, and `catalog.vehicle_parts` can be browsed on v0.6 and still fail `requireCommand`. The reviewed adapter separately allows experimental model, wardrobe, vehicle-spawn, object, and animation mailboxes after those v0.6 consumers were checked. Those checks do not copy v0.4b1 addresses. Teleport, weapons, and vehicle-part installation stay unsupported.

These feature IDs stay blocked on v0.6, including when the caller passes a v0.4b1 or v0.5b registry with the v0.6 hash:

- `command.direct`, `command.live_settings`, `command.god`
- `animation.paired`, `wardrobe.worn_items`, `vehicle.stance`
- `catalog.characters`, `catalog.wardrobe`, `catalog.vehicles`, `catalog.controls`
- the six `CompatibilityProfile.V05_COMMANDS` settings other than the separately reviewed v0.6 `command.player.no_ragdoll`

The seven v0.5b settings still pass `requireCommand` only for the v0.5b loader hash. v0.4b1 `command.direct` still passes only for the v0.4b1 hash. `V05OriginalMenu.read` accepts the v0.5b original and rejects the v0.4b1 and v0.6 originals, so paired-animation and weapon-option descriptors are not a v0.6 interface.

Character and vehicle spawn on v0.4b1 use pinned menu routes in that loader (`B1StudioKind.CHARACTER` page 18, 1,664 entries; `B1StudioKind.VEHICLE` page 39, 327 entries). `validateB1StudioResource` refuses a character target. Those routes are not a v0.6 mapping.

## Favorite portability

Portable favorites are animation dictionary rows, object rows, and wardrobe records whose locally computed digest matches. Character rows, v0.4b1 vehicle menu indices, vehicle-part IDs, paired-animation IDs, and wardrobe-variant IDs have no resource digest. They remain available only on the release that saved them, even where the underlying v0.5b and v0.6 bytes match. That is intentional until a separate review changes `FavoriteIdentities.resourceFor`. Matching bytes alone must not enable a spawn, dress, or part-install command.

## Documented interfaces that are not command channels

The v0.6 original documents these as console-menu behavior. None of them adds a phone command server:

- Community files are read by the original loader after XML is copied over FTP and the person chooses Reload folder. The documented share port is the console FTP service on port 2121. LeonidaRemote now supports validated file transfer over that service; transfer still does not reload or apply content.
- Garage XML is the documented way to keep a car's parts, neon, and handling tags. Part IDs in that file are not Android write addresses.
- Outfit XML keeps a model hash, an optional base outfit, item hashes, and opaque `0xF0F1....` tag-map entries. The original says a damaged tag-map block is ignored by the menu. The phone preserves the bytes and does not dress a model.
- Character display rows match across the three originals. v0.6 also documents model favorites, outfit XML, bodyguard outfits, and "use Lucia's or Jason's animations" as menu actions. Those sentences are not a compiled adapter.
- v0.6 config documents animation and vehicle setting keys. The same document excludes outfit presets and wardrobe or body-shape state from `config.json`. Copying `config.json` does not restore a look, and writing a key is not permission to poke the v0.5b setting mailbox.
- v0.5b removed the phone remote. The v0.6 changelog does not restore it. ViceOnline remains a console session with its own password, separate from LeonidaRemote's password-free invitation links. Animations are documented there as not fully synchronised.

## Community XML transfer requirements

The current in-app transfer applies these checks before publishing the final remote XML:

1. Parse with `CommunityXml.read`. The accepted roots are `Outfit`, garage `Vehicle`, `Favorites`, `SpoonerPlacements`, vehicle-build `Vehicle`, and `Teleports` version 2.
2. Keep the parsed `bytes` unchanged. The content SHA-256 is the library identity. The app uses a unique non-hidden `LR-<hash>.xml` name, preserves existing files, and checks the final file by readback.
3. Transfer those bytes over ftpsrv FTP on port 2121 into the documented directory under `/data/leonida/xml/`:

   | Kind | Directory |
   | --- | --- |
   | Outfit | `outfits` |
   | Garage vehicle | `garage` |
   | Model favorites | `favorites` |
   | Spooner map | `spooner/maps` |
   | Spooner vehicle build | `spooner/vehicles` |
   | Teleport metadata | `teleports` |

4. On the console, choose Reload folder in the original XML Community Menu. Transfer alone does not spawn, dress, attach, or teleport.

Bounds from the original documentation, enforced by the parser:

- Name and author are at most 31 UTF-8 bytes. Thirty-two ASCII bytes, or sixteen `é` characters, are refused.
- Outfit, garage, and model-favorite files are at most 64 KiB. Item, part, and model counts stay within 255, 250, and 255. Neon is 0 through 10.
- Spooner files use the 384 KiB parser cap, at most 72 placements, and at most 32 objects, 32 peds, and 8 vehicles. The original may skip one bad entry inside an otherwise readable Spooner file. This app rejects the whole file instead. That stricter rule stays.
- A `0xFEEC....` handling tag and a `0xF0F1....` outfit tag-map item stay inside the saved bytes. They are not turned into commands.
- Directory segments reject empty, `.`, and `..` names. Export does not fetch a URL.

`XML_TELEPORTS.md` is named by the original and is not present in the v0.6 ZIP. Teleport support remains the version-2 name and author template already tested. Coordinate records stay opaque.
