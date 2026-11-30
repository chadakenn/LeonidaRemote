# Embedded resource inventory (v0.3 beta)

Verified against the supplied loader SHA-256 3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c.

LAN1: 108114 reachable tree nodes; 37995 branches; 70119 terminal entries with distinct stored keys. All 14 root counts match the menu. 2580 terminal labels end in a truncation marker (~). Separately, 118834 sorted unique index keys refer to contiguous NUL-terminated UTF-8 strings. Only 60 distinct terminal keys overlap the string index keys, so direct key matching is not a valid full-name resolver. Dictionary/clip execution semantics are unresolved.

LDT1: all 940 data pages following the header are parsed with the prefix widths and string counts from kDtTab. Nine tables have counts 7982, 1404, 1550, 566, 1664, 1609, 887, 377, 442 (16481 total). Descriptive table names are partly inferred from sampled labels, not proven command semantics. Numeric record fields are not exported.

LSP1: 103 contiguous categories and 13412 unique nonempty object labels; every fixed-size record accounted for. No claim that each model is spawnable in every game situation.

Generate a local display catalog from the user's own ELF:

    python3 tools/extract_resources.py /path/to/LeonidaLoader_v0.3_beta.elf --output resource-summary.json
    python3 tools/extract_resources.py /path/to/LeonidaLoader_v0.3_beta.elf --include-labels --output resource-labels.json

The full export is approximately 22.9 MB of JSON; keep it local and use a paginated or indexed UI. No third-party resources or full labels are committed. No live control parameters, memory addresses or console access. Unsupported fingerprints are rejected. Android may use the generated metadata for browsing; all live commands remain disabled pending verified integration.

Ten local resource assertions passed on the original ELF, plus all 20 Python tests and six native host tests. No physical-console or Android test was performed. This decodes display structures, not every binary field or all executable functions.
