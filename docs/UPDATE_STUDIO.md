# Leonida Update Studio

Update Studio checks original Leonida files on your computer. It inventories ZIP members, calculates SHA-256 fingerprints, identifies embedded release and loader version markers, and validates supported static resource formats. It does not extract or run the original loader, contact a console, or enable commands.

Python 3.10 or newer is required. No third-party Python packages are needed. Run these commands from the repository folder:

```powershell
New-Item -ItemType Directory -Force private-analysis
python tools/update_studio.py analyze "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.5b.zip" --output private-analysis/report.json --candidate private-analysis/candidate.json
python tools/update_studio.py compare "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.4b1.zip" "$HOME/Documents/Leonida-Resources/LeonidaMenu_v0.5b.zip" --output private-analysis/comparison.json
```

An extracted original ELF can also be analyzed, but candidate generation requires the original ZIP to establish the archive and language-file fingerprints. Original files stay in place. Reports contain metadata, counts and hashes; they omit resource labels and changelog prose. Keep original archives and private reports outside commits and shared release assets. The `private-analysis` folder is ignored by Git.

## Reading the results

- `loader` identifies exact bytes and the version markers found in those bytes. A version marker alone is not a compatibility decision.
- `resources` lists validated `LAN1` animation, `LDT1` paged data and `LSP1` object regions, with ranges, fingerprints and record counts. Resource magic inside machine instructions is rejected when its header or structure fails validation.
- `confidence` is `high` when the supported resource was fully decoded, or `partial` when known table layouts were validated alongside an unknown table. This describes static parsing confidence, not gameplay support.
- `rejected_resource_signatures` records failed discoveries. A failed magic match is not accepted as a resource.
- Comparison reports show added, removed, changed and byte-identical resources. LDT1 tables are compared separately so one changed table does not hide unchanged neighbors.
- Candidate profiles always have `reviewed: false`, `commandAdapter: "none"`, and capabilities requiring review. The Android app must reject unreviewed candidates.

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
