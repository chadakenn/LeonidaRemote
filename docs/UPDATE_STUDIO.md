# Leonida Update Studio

Update Studio checks original Leonida files on your computer. It inventories ZIP members, calculates SHA-256 fingerprints, identifies embedded release and loader version markers, and validates supported static resource formats. It does not extract or run the original loader, contact a console, or enable commands.

Python 3.10 or newer is required. No third-party Python packages are needed. Run these commands from the repository folder:

```powershell
New-Item -ItemType Directory -Force private-analysis
python tools/update_studio.py analyze "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.5b.zip" --output private-analysis/report.json --candidate private-analysis/candidate.json
python tools/update_studio.py compare "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.4b1.zip" "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.5b.zip" --output private-analysis/comparison.json
python tools/update_studio.py pipeline "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.6.zip" --originals "$HOME/Documents/Leonida-Resources" --output private-analysis/pipeline.json --candidate private-analysis/candidate.json
```

An extracted original ELF can also be analyzed, but candidate generation requires the original ZIP to establish the archive and language-file fingerprints. Original files stay in place. Reports contain metadata, counts and hashes; they omit resource labels and changelog prose. Keep original archives and private reports outside commits and shared release assets. The `private-analysis` folder is ignored by Git.

## Reading the results

- `loader` identifies exact bytes and the version markers found in those bytes. A version marker alone is not a compatibility decision.
- `resources` lists validated `LAN1` animation, `LDT1` paged data and `LSP1` object regions, with ranges, fingerprints and record counts. Resource magic inside machine instructions is rejected when its header or structure fails validation.
- `confidence` is `high` when the supported resource was fully decoded, or `partial` when known table layouts were validated alongside an unknown table. This describes static parsing confidence, not gameplay support.
- `rejected_resource_signatures` records failed discoveries. A failed magic match is not accepted as a resource.
- `extensions` records a structurally checked `LHM1` catalog, or a 16-byte-aligned unrecognized `L[A-Z][A-Z][0-9]` family whose header claims a bounded size. The catalog report keeps group sizes, stored rows, distinct records, exact duplicate rows, link counts, and per-word prefix counts. Prefix words 2 through 7 stay undecoded. Labels are omitted. A stored-row count is not treated as a changelog IPL count. Neither result is a command, and neither result is copied into the profile's resource list. Documentation status also covers `xml_community.md`, `readme.txt` and `webserver/readme.txt` without copying their text.
- `pipeline` compares one new ZIP with every reviewed profile. Matching `LeonidaMenu_<release>.zip` files in `--originals` are parsed once and reused from memory. The report names byte-identical catalogs, changed `/data/leonida` paths, resource structures that are absent from every reviewed baseline, an unreviewed candidate, and regression actions. An extension that already belongs to a reviewed baseline is reported on that comparison, including `command_mapping: unsupported` and `semantic_fields_decoded: false` for LHM1, and is not treated as a new structure. Identical catalog bytes do not enable commands. Reviewed profiles are read and are never replaced by the candidate.
- Comparison reports show added, removed, changed and byte-identical resources. LDT1 tables are compared separately so one changed table does not hide unchanged neighbors. For a changed table whose compiled grammar already decoded both sides, the report adds inserted, removed and shared-prefix record counts. It does not add the labels.
- Tables without a compiled grammar get a page-grammar search. A longer prefix that only borrows bytes from the same records is discarded. One remaining fit is reported as a structural candidate with its prefix width, string-field count and record count. Several remaining fits stay ambiguous. A tenth table with the reviewed four-byte identity and one label, but a different fingerprint, is marked `vehicle_part_names_unverified`. Neither result is marked fully decoded, and neither result creates a command.
- Nested ELF images are measured with section bytes only. `.bss` and other NOBITS sections are not hashed as file content. Comparison reports include the section names, the adjacent resource magic, and the byte gap before that magic. Descriptor offsets are not copied from another release.
- Language files contribute key counts and keyword counts. Changelogs contribute section names, bullet counts and keyword counts. A bullet that contains both a feature keyword and the record count of a structural candidate is recorded as a count correspondence. The sentence itself is not stored.
- Candidate profiles always have `reviewed: false` and `commandAdapter: "none"`. Catalog and structural-candidate capabilities require review. Keyword features are `unsupported`. The Android app must reject unreviewed candidates. A verified display capability is still not a command: commands require an applicable compiled adapter, its pinned loader fingerprint and a permitted feature identifier.

ZIP path traversal, duplicate member names, symlinks, encryption, unsupported compression, corrupt CRCs and excessive input sizes are rejected. Bounds checks also reject malformed resource trees, invalid page ranges and inconsistent object tables. An unsupported resource can be reported without receiving a parser or command mapping.

## Reviewing an update

Review a candidate against its exact original loader, resource validation results and [profile schema](../compatibility/profile.schema.json). Confirm changed record layouts independently. An identical resource fingerprint can preserve the identity of its catalog entries; a label or an unchanged ordinal by itself cannot.

Command mappings need a separate review of the original implementation and the existing transport's validation requirements. Update Studio never derives a command address from a label, version number, changelog claim or neighboring release. New executable behavior requires reviewed app code. A reviewed data-only profile can be distributed through a [signed compatibility pack](COMPATIBILITY_PACKS.md) after validation; an unsigned candidate cannot activate itself.

See [Leonida compatibility](COMPATIBILITY.md) for the supplied v0.4b1 and v0.5b comparison and current limits.

## Static command comparison

For native code-window comparison, install the optional pinned dependencies from `tools/requirements-analysis.txt` into a separate Python environment, then run:

```powershell
python tools/compare_commands.py "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.4b1.zip" "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.5b.zip" --output private-analysis/command-review.json
```

An isolated module folder can be supplied with `--analysis-python`. The tool verifies the original fingerprints and embedded ELF architecture, checks existing source window hashes, and compares complete instruction tokens. It normalizes relative code references for candidate discovery while preserving other instruction data. Output contains hashes, ranges, source references, ambiguity counts and review status; it omits original code bytes, disassembly and proprietary labels. It never generates or enables an executable mapping. Unaligned windows, ambiguous matches and changed code require independent investigation.

The seven reviewed v0.5b player and vehicle settings can be rechecked separately:

```powershell
python tools/verify_v05_settings.py "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.4b1.zip" "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.5b.zip" --analysis-python <isolated-module-folder>
```

This verifies static mapping evidence without sending commands. It does not establish physical PS5 effects or authorize additional mappings.
