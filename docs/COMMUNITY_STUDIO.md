# Community Studio

Mods → Community Studio manages a private offline XML library. Import one file or up to 40 files through Android's document picker. An Android share or view of `text/xml` or `application/xml`, or a shared file whose name ends in `.xml`, opens Community Studio. ELF payload shares stay on the payload queue. Preview type, author, entry count, and selected hashes. Search by name, author, folder, or category. Sort by name, author, newest, or entry count, with favorites first. Assign a local folder, category, and favorite, then export or share the original XML. Duplicate content reuses the saved record and keeps its organization. One rejected file in a batch does not remove files that already imported. Sharing grants temporary read access to one cache file through FileProvider.

A folder is one segment with no slash. Where the imported file already has a verified `name` and `author` on its recognized tag, those two attributes can be edited and saved as a new library file. The original file stays. Missing attributes are not invented. Backup writes `index.json` plus each saved XML file. Restore merges into the library and does not delete local files that are absent from the zip. Path traversal in a backup is rejected. The zip limit is 8 MiB, the index limit is 512 KiB, and each XML file stays within the existing per-file limit.

Support follows the original v0.6 `XML_COMMUNITY.md`, inspected from the user's exact original ZIP. No original binary, example collection or XML assets are bundled. Game compatibility is checked by the original menu when it loads a file; local XML validation cannot prove that a model exists in the game.

| File root | Kind | Original destination below `/data/leonida/xml/` |
| --- | --- | --- |
| `Outfit` | Outfit with model hash, optional base, items and variants | `outfits/` |
| `Vehicle` with model attribute | Saved garage car and parts, including opaque saved handling tags | `garage/` |
| `Favorites` | Model hash list | `favorites/` |
| `SpoonerPlacements` | Object Spooner map | `spooner/maps/` |
| `Vehicle` with ModelHash element | Spooner vehicle build and attachments | `spooner/vehicles/` |
| `Teleports` version `2` | Location name/author metadata; other content preserved opaquely | `teleports/` |

Export/share a file, copy it to its original folder with your trusted FTP setup, then choose Reload folder in the original XML Community Menu. The app does not spawn, dress, teleport or upload XML automatically. It does not invent a replacement XML format or rewrite opaque tag blocks. Original bytes are preserved for export.

UTF-8 decoding is strict. DTDs, custom/external entities, CDATA, namespaces and unsupported roots/versions are refused. XML depth, node count, text/attribute lengths and input bytes are bounded before storage. Known hashes, per-type counts, finite coordinates, attachment references/cycles and Spooner capacity are checked. Imports are stricter than the original: a malformed known entry rejects the entire file instead of silently skipping an entry. Unknown ordinary elements/attributes follow the original's forward-compatible behavior and are preserved without execution. The parser never fetches a URL or executes XML content.

The original limits are preserved: 64 KiB for outfit/garage/model lists; at most 255 outfit items, 250 parts per car and 255 model entries. Spooner uses 384 KiB, up to 72 entities (32 objects, 32 peds, 8 vehicles), and 2048 parts per file. The library limits each kind to 200 files, matching the original's folder listing limit. Names/authors must fit the documented 31 UTF-8 bytes.

Teleport files have limited metadata support based on Grok commit `8d507ac` and an independently checked original writer template: `Teleports` version 2, with `Location` names and authors. The ZIP references `XML_TELEPORTS.md` but does not supply that document. No coordinate schema is invented; remaining records are preserved opaquely and their game semantics are explicitly unverified. This view uses a conservative app limit of 64 KiB and 200 metadata entries per file. It can organize/export/share files without interpreting a teleport command. Existing verified teleport catalogs remain available separately.

Editing is limited to an existing verified name and author, saved as a new file. Full structured XML editing, cloud collections, automatic console transfer, and visual 3D previews are not implemented. Spooner previews summarize records; they do not render or prove game effects. Android's parser does not expose JAXP's optional secure-processing flag; input/depth/node/text limits, lexical DTD/entity rejection, mandatory disabled external-entity flags and a rejecting resolver provide protection independently. Valid input and a DTD/entity attack were tested on Android after this provider difference was found.
