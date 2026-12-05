# Community XML parser

`CommunityXml` reads the shareable files described by the supplied v0.6 community document. It returns metadata. It does not write console files, spawn entities, or apply outfits.

The original loader is more permissive about a bad spooner entry: it skips that entry and loads the rest. This parser rejects the whole file instead. A file that fails here must not be presented as valid.

## Kinds

| Root | Kind | Size limit | Entry limit |
| --- | --- | --- | --- |
| `Outfit` | outfit | 64 KiB | 255 items |
| `Vehicle` with a `model` attribute | garage car | 64 KiB | 250 parts |
| `Favorites` | model list | 64 KiB | 255 models |
| `SpoonerPlacements` | map | 384 KiB | 72 placements, 32 objects, 32 peds, 8 vehicles, 2048 parts |
| `Vehicle` with a `ModelHash` child | spooner vehicle | 384 KiB | same placement budget, including the root car |
| `Teleports` version `2` | saved locations | 64 KiB | 200 locations |

`XML_TELEPORTS.md` is named by the loader and is not in the archive. Location support is the template that is present: `Teleports` version 2, `Location` `name` and `author`, and `X` / `Y` / `Z` children when those children exist. A location without coordinates is still metadata. Coordinates, when present, use the map bounds documented for spooner positions.

## Rejected input

- `DOCTYPE`, `ENTITY`, `ELEMENT`, `ATTLIST`, and `CDATA`.
- Any `&` other than `&amp;`, `&lt;`, `&gt;`, `&quot;`, and `&apos;`.
- Unclosed tags, truncated files, and documents larger than the limit for their kind.
- A zero hash, a hash wider than its field, and a non-numeric hash. A leading zero is decimal, as documented.
- `name` or `author` longer than 31 UTF-8 bytes.
- Attribute values that contain `..`, `\`, `/`, or `://`, and decoded attribute values that contain `<` or `>`.
- Spooner numbers that are not finite or that sit outside the documented ranges.
- An attachment cycle, or an attachment whose target is not `PLAYER`, `VEHICLE`, or an `InitialHandle` in the same file.
- More entries than the table above.

`0xFEEC0000` through `0xFEECFFFF` is reported as a handling tag. `0xF0F10000` through `0xF0F103FF` is reported as an outfit tag map. Both still count toward the entry limit. Attachment offsets are optional; when any of `X`, `Y`, or `Z` is present, all three are required and must sit between -500 and 500. A self-closing `<Attachment isAttached="false"/>` is valid.

`0xFEEC....` vehicle values are reported as handling tags, not as shop parts. They still count toward the part limit. Unknown extra elements are ignored only after the document has passed the checks above. Comments are ignored and are never used as paths.

Hashes and names in a parsed result are metadata for display and for a later reviewed import. Nothing in the parser selects a command address.
