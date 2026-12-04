"""Offline Leonida release inventory, resource validation and compatibility review.

Only metadata is written. Original files are never extracted, executed or copied.
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import re
import struct
import sys
import zipfile
from pathlib import Path

MAX_ARCHIVE = 64 * 1024 * 1024
MAX_MEMBER = 32 * 1024 * 1024
MAX_TOTAL = 128 * 1024 * 1024
MAX_ENTRIES = 64
FORMATS = {b"LAN1": "animations", b"LDT1": "data", b"LSP1": "objects"}
DATA_LAYOUTS = [(8, 1), (8, 1), (24, 2), (24, 2), (4, 1), (0, 1), (8, 1), (4, 1), (4, 1)]
# Metadata fingerprint only; the original table is never distributed.
V05_VEHICLE_PARTS_SHA256 = "b4a75a3463fbd37faa013c529ab79bee48efa156d78cc74e123dae532bb33171"


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def require(condition: bool, message: str) -> None:
    if not condition:
        raise ValueError(message)


def _u32(data: bytes, offset: int, count: int = 1) -> tuple[int, ...]:
    require(0 <= offset <= len(data) - count * 4, "Truncated resource header")
    return struct.unpack_from("<" + "I" * count, data, offset)


def _label(data: bytes) -> None:
    end = data.find(b"\0")
    if end == -1:
        end = len(data)
    require(end > 0, "Missing or empty resource label")
    data[:end].decode("utf-8", errors="strict")


def _animation(data: bytes) -> dict:
    version, nodes, node_offset, strings, index_offset, pool_offset, size = _u32(data, 4, 7)
    require(version == 1 and node_offset == 64 and 0 < nodes <= 500_000,
            "Unsupported animation header")
    require(node_offset + nodes * 32 == index_offset and index_offset + strings * 8 == pool_offset
            and pool_offset < size <= len(data), "Animation ranges are inconsistent")
    resource = data[:size]
    records = list(struct.iter_unpack("<II24s", resource[node_offset:index_offset]))
    # The format does not store a root count. Roots occupy the prefix before
    # the first child range; this is independently checked by complete traversal.
    root_count = min((first for first, count, _ in records if count), default=nodes)
    require(0 < root_count <= nodes, "Invalid animation roots")
    visited, terminal_keys = set(), set()

    def walk(index: int, depth: int = 0) -> None:
        require(depth < 64 and 0 <= index < nodes and index not in visited, "Invalid animation tree")
        visited.add(index)
        first, count, label = records[index]
        _label(label)
        if count:
            require(first > index and first + count <= nodes, "Invalid animation child range")
            for child in range(first, first + count):
                walk(child, depth + 1)
        else:
            require(first not in terminal_keys, "Duplicate animation terminal key")
            terminal_keys.add(first)

    for root in range(root_count):
        walk(root)
    require(len(visited) == nodes, "Unreachable animation nodes")
    pool = resource[pool_offset:]
    cursor, previous = 0, -1
    for key, offset in struct.iter_unpack("<II", resource[index_offset:pool_offset]):
        require(key > previous and offset == cursor, "Invalid animation string index")
        end = pool.find(b"\0", offset)
        require(end > offset, "Missing animation string")
        pool[offset:end].decode("utf-8", errors="strict")
        previous, cursor = key, end + 1
    require(cursor == len(pool), "Unconsumed animation string pool")
    return dict(size=size, version=version, nodes=nodes, strings=strings,
                roots=root_count, terminal_entries=len(terminal_keys), fully_decoded=True)


def _vehicle_parts(raw: bytes) -> dict:
    require(raw and len(raw) % 512 == 0, "Invalid vehicle-part page range")
    previous, total = -1, 0
    for start in range(0, len(raw), 512):
        page = raw[start:start + 512]
        count = struct.unpack_from("<H", page)[0]
        require(1 <= count <= 102, "Invalid vehicle-part page count")
        position = 2
        for _ in range(count):
            require(position + 4 < 512, "Truncated vehicle-part record")
            identity = struct.unpack_from("<I", page, position)[0]
            require(identity > previous and identity != 0, "Duplicate or unsorted vehicle-part identity")
            previous = identity
            position += 4
            end = page.find(b"\0", position)
            require(end > position, "Invalid vehicle-part label")
            text = page[position:end].decode("utf-8", errors="strict")
            require(text.strip() and not any(ord(c) < 32 or 127 <= ord(c) <= 159 for c in text), "Invalid vehicle-part label")
            position = end + 1
            total += 1
        require(position <= 512 and not any(page[position:]), "Unexpected vehicle-part page trailing bytes")
    return dict(records=total, record_format="uint32-utf8-label-v1", fully_decoded=True)


def _data(data: bytes) -> dict:
    size, _, page_size, table_count = _u32(data, 4, 4)
    require(page_size == 512 and 0 < table_count <= 32 and size <= len(data)
            and size % 512 == 0 and 20 + table_count * 8 <= 512, "Unsupported data header")
    cursor, tables = 1, []
    for index in range(table_count):
        first, pages = _u32(data, 20 + index * 8, 2)
        require(first == cursor and pages > 0 and (first + pages) * 512 <= size,
                "Invalid data page range")
        raw = data[first * 512:(first + pages) * 512]
        row = dict(index=index, first_page=first, pages=pages, sha256=sha256(raw),
                   fully_decoded=index < len(DATA_LAYOUTS))
        count_total = 0
        if index < len(DATA_LAYOUTS):
            prefix, fields = DATA_LAYOUTS[index]
            identities = {} if index in (0, 1, 8) else None
            for start in range(0, len(raw), 512):
                page = raw[start:start + 512]
                count = struct.unpack_from("<H", page)[0]
                position = 2
                require(count <= 255, "Invalid data record count")
                for _ in range(count):
                    record_start = position
                    if identities is not None:
                        require(position + prefix < 512, "Truncated wardrobe record")
                        identity = struct.unpack_from("<I", page, position)[0]
                        require(identity != 0 and str(identity) not in identities, "Duplicate wardrobe identity")
                    position += prefix
                    for _ in range(fields):
                        end = page.find(b"\0", position)
                        require(end >= position, "Invalid data string")
                        page[position:end].decode("utf-8", errors="strict")
                        position = end + 1
                    if identities is not None:
                        identities[str(identity)] = sha256(page[record_start:position])
                        require(len(identities) <= 100_000, "Too many wardrobe identities")
                require(position <= 512 and not any(page[position:]), "Unexpected data page trailing bytes")
                count_total += count
            row["records"] = count_total
            if identities is not None:
                row["record_fingerprints"] = identities
        elif index == 9 and row["sha256"] == V05_VEHICLE_PARTS_SHA256:
            row.update(_vehicle_parts(raw))
            row["kind"] = "vehicle_part_names"
        else:
            row["review"] = "Unknown table record layout; range and fingerprint only"
        tables.append(row)
        cursor += pages
    require(cursor * 512 == size, "Unconsumed data pages")
    return dict(size=size, page_size=page_size, tables=tables,
                fully_decoded=all(table["fully_decoded"] for table in tables))


def _objects(data: bytes) -> dict:
    version, size, _, classes, class_offset, records, record_offset, stride = _u32(data, 4, 8)
    require(version == 1 and class_offset == 64 and 0 < classes <= 10_000 and stride == 48,
            "Unsupported object header")
    require(class_offset + classes * 32 == record_offset and record_offset + records * stride == size
            and size <= len(data), "Invalid object ranges")
    cursor = 0
    names = set()
    for index in range(classes):
        first, count, label = struct.unpack_from("<II24s", data, class_offset + index * 32)
        require(first == cursor and first + count <= records, "Invalid object class range")
        _label(label)
        for ordinal in range(first, first + count):
            raw = data[record_offset + ordinal * stride + 8:record_offset + (ordinal + 1) * stride]
            _label(raw)
            name = raw.split(b"\0", 1)[0]
            require(name not in names, "Duplicate object label")
            names.add(name)
        cursor += count
    require(cursor == records, "Unconsumed object records")
    return dict(size=size, version=version, classes=classes, records=records, fully_decoded=True)


def discover_resources(loader: bytes) -> tuple[list[dict], list[dict]]:
    """Find format magic, but accept only structurally validated bounded regions."""
    found, rejected = [], []
    parsers = {b"LAN1": _animation, b"LDT1": _data, b"LSP1": _objects}
    for magic, resource_id in FORMATS.items():
        offsets = [match.start() for match in re.finditer(re.escape(magic), loader)]
        require(len(offsets) <= 64, "Too many resource signatures")
        for offset in offsets:
            try:
                detail = parsers[magic](loader[offset:])
                size = detail["size"]
                found.append(dict(id=resource_id, format=magic.decode(), offset=offset, size=size,
                                  sha256=sha256(loader[offset:offset + size]), validation=detail,
                                  confidence="high" if detail["fully_decoded"] else "partial"))
            except (ValueError, UnicodeError, struct.error) as error:
                rejected.append(dict(format=magic.decode(), offset=offset, reason=str(error)))
    require(len({row["id"] for row in found}) == len(found), "Ambiguous duplicate resource regions")
    ranges = sorted((row["offset"], row["offset"] + row["size"]) for row in found)
    require(all(left[1] <= right[0] for left, right in zip(ranges, ranges[1:])), "Overlapping resources")
    return found, rejected


def _member_name(name: str) -> str:
    clean = name.rstrip("/")
    require(0 < len(clean) <= 240 and not name.startswith("/") and "\\" not in name and ":" not in name
            and not any(ord(char) < 32 or ord(char) == 127 for char in name)
            and all(part not in ("", ".", "..") for part in clean.split("/")), "Unsafe ZIP member name")
    return clean


def _loader_report(data: bytes) -> dict:
    require(len(data) >= 64 and data[:4] == b"\x7fELF", "Not an ELF loader")
    require(data[4] in (1, 2) and data[5] == 1 and data[6] == 1,
            "Unsupported ELF class, byte order or format version")
    versions = sorted(set(match.decode() for match in re.findall(rb"LEONIDA_VERSION=(v[0-9][A-Za-z0-9.]*)", data)))
    loader_versions = sorted(set(match.decode() for match in re.findall(rb"LeonidaLoader ([0-9]+\.[0-9]+)", data)))
    resources, rejected = discover_resources(data)
    return dict(sha256=sha256(data), size=len(data), elf_class=32 if data[4] == 1 else 64,
                elf_byte_order="little", release_versions=versions,
                loader_versions=loader_versions, resources=resources, rejected_resource_signatures=rejected)


def analyze(path: Path) -> dict:
    require(path.is_file() and path.stat().st_size <= MAX_ARCHIVE, "Input missing or exceeds size limit")
    with path.open("rb") as stream:
        raw = stream.read(MAX_ARCHIVE + 1)
    require(len(raw) <= MAX_ARCHIVE, "Input exceeds size limit")
    report = dict(reportVersion=1, input_name=path.name, input_sha256=sha256(raw),
                  evidence="offline static inspection; no commands or gameplay tested", members=[],
                  validation={"valid": True, "review_required": True, "commands_verified": False})
    if raw.startswith(b"\x7fELF"):
        require(len(raw) <= MAX_MEMBER, "Loader exceeds size limit")
        report["kind"] = "elf"
        report["loader"] = _loader_report(raw)
        return report
    report["kind"] = "zip"
    names, total, loaders = set(), 0, []
    # Parse the exact snapshot whose archive fingerprint is reported.
    with zipfile.ZipFile(io.BytesIO(raw)) as archive:
        require(len(archive.infolist()) <= MAX_ENTRIES, "Too many ZIP members")
        for info in archive.infolist():
            # ZipInfo normalizes backslashes on Windows and truncates at NUL.
            # Validate the original header name before using its normalized form.
            clean = _member_name(info.orig_filename)
            require(clean.casefold() not in names, "Duplicate ZIP member")
            names.add(clean.casefold())
            require(not info.flag_bits & 1, "Encrypted ZIP members are unsupported")
            require(info.compress_type in (zipfile.ZIP_STORED, zipfile.ZIP_DEFLATED), "Unsupported ZIP compression")
            require((info.external_attr >> 16) & 0o170000 != 0o120000, "ZIP symlinks are unsupported")
            require(info.file_size <= MAX_MEMBER, "ZIP member exceeds size limit")
            if info.is_dir():
                continue
            with archive.open(info) as stream:
                data = stream.read(MAX_MEMBER + 1)
            require(len(data) == info.file_size and len(data) <= MAX_MEMBER, "Invalid ZIP member size")
            total += len(data)
            require(total <= MAX_TOTAL, "ZIP unpacked size exceeds limit")
            basename = clean.rsplit("/", 1)[-1]
            row = dict(path=clean, size=len(data), sha256=sha256(data))
            report["members"].append(row)
            if basename.lower().endswith(".elf"):
                loaders.append(_loader_report(data))
            elif basename == "language.json":
                require("language_sha256" not in report, "Multiple language files")
                language = json.loads(data.decode("utf-8-sig"))
                require(isinstance(language, dict), "Unsupported language JSON")
                report["language_sha256"] = sha256(data)
                report["language_keys"] = len(language)
            elif basename.lower() == "changelog.txt":
                require("changelog" not in report, "Multiple changelogs")
                changelog = data.decode("utf-8-sig")
                headings = [line.strip().strip("*") for line in changelog.splitlines()
                            if line.strip().strip("*").upper() in {"ADDED", "CHANGED", "FIXED", "REMOVED", "NEW", "CHANGES", "FIXES"}]
                # Do not copy changelog prose or resource labels into reports.
                report["changelog"] = dict(sha256=sha256(data), sections=headings,
                                            bullet_count=sum(line.startswith("- ") for line in changelog.splitlines()))
    require(len(loaders) == 1, "Expected exactly one ELF loader")
    report["loader"] = loaders[0]
    return report


def candidate_profile(report: dict) -> dict:
    require(report["kind"] == "zip" and "language_sha256" in report,
            "A profile candidate requires the original ZIP and language file fingerprints")
    loader = report["loader"]
    require(len(loader["release_versions"]) == 1 and len(loader["loader_versions"]) == 1,
            "Ambiguous or absent release/loader version; manual profile creation required")
    release = loader["release_versions"][0]
    require(re.fullmatch(r"v[0-9][a-z0-9.]{0,37}", release) is not None,
            "Release identifier is not supported by profile schema")
    require(loader["size"] <= 16 * 1024 * 1024,
            "Loader exceeds Android compatibility schema size limit")
    resources = [{key: resource[key] for key in ("id", "format", "offset", "size", "sha256")}
                 for resource in loader["resources"]]
    profile = dict(schemaVersion=1, id="leonida-" + release, release=release,
                   loaderSha256=loader["sha256"], loaderSize=loader["size"],
                   loaderVersion=loader["loader_versions"][0], reviewed=False, commandAdapter="none",
                   resources=resources,
                   capabilities=[dict(id="catalog." + row["id"], status="review_required",
                                      reason="Static structure validated; review identity and format before activation")
                                 for row in resources] + [dict(id="command.direct", status="review_required",
                                      reason="Commands are never inferred; independent mapping review required")])
    profile["archiveSha256"] = report["input_sha256"]
    profile["languageSha256"] = report["language_sha256"]
    return profile


def compare(before: dict, after: dict) -> dict:
    old = {row["id"]: row for row in before["loader"]["resources"]}
    new = {row["id"]: row for row in after["loader"]["resources"]}
    resources = []
    for identity in sorted(old.keys() | new.keys()):
        left, right = old.get(identity), new.get(identity)
        status = "added" if left is None else "removed" if right is None else "unchanged" if left["sha256"] == right["sha256"] else "changed"
        row = dict(id=identity, status=status,
                   command_mapping="review_required", cross_release_identity="verified_bytes" if status == "unchanged" else "unverified")
        if left and right and identity == "data":
            old_tables = {table["index"]: table for table in left["validation"]["tables"]}
            new_tables = {table["index"]: table for table in right["validation"]["tables"]}
            row["tables"] = []
            for index in sorted(old_tables.keys() | new_tables.keys()):
                table = dict(index=index, status="added" if index not in old_tables else "removed" if index not in new_tables else
                             "unchanged" if old_tables[index]["sha256"] == new_tables[index]["sha256"] else "changed")
                if index in old_tables and index in new_tables:
                    old_records = old_tables[index].get("record_fingerprints")
                    new_records = new_tables[index].get("record_fingerprints")
                    if old_records is not None and new_records is not None:
                        common = old_records.keys() & new_records.keys()
                        table["record_identity"] = dict(added=len(new_records.keys() - old_records.keys()),
                            removed=len(old_records.keys() - new_records.keys()),
                            changed=sum(old_records[key] != new_records[key] for key in common),
                            unchanged=sum(old_records[key] == new_records[key] for key in common))
                row["tables"].append(table)
        resources.append(row)
    features = [dict(id="catalog." + row["id"], resource_status=row["status"],
                     compatibility="static_bytes_verified" if row["status"] == "unchanged" else "review_required")
                for row in resources]
    return dict(reportVersion=1, before_sha256=before["loader"]["sha256"], after_sha256=after["loader"]["sha256"],
                before_versions=before["loader"]["release_versions"], after_versions=after["loader"]["release_versions"],
                features=features,
                resources=resources, commands_verified=False, review_required=True,
                limitations=["Identical resource bytes do not establish identical command mappings or gameplay behavior",
                             "Changed or unknown tables need format review; commands are never inferred from labels or changelogs"])


def _write(path: Path | None, value: dict) -> None:
    text = json.dumps(value, indent=2, ensure_ascii=True) + "\n"
    if path:
        require(path.suffix.lower() == ".json", "Reports and profiles must use .json output paths")
        path.write_text(text, encoding="utf-8")
    else:
        print(text, end="")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    inspect = commands.add_parser("analyze", help="Inventory one ZIP or ELF without extracting files")
    inspect.add_argument("release", type=Path)
    inspect.add_argument("--output", type=Path)
    inspect.add_argument("--candidate", type=Path, help="Write an unsigned, unreviewed profile candidate")
    diff = commands.add_parser("compare", help="Compare two local original releases")
    diff.add_argument("before", type=Path)
    diff.add_argument("after", type=Path)
    diff.add_argument("--output", type=Path)
    args = parser.parse_args(argv)
    try:
        inputs = [args.release] if args.command == "analyze" else [args.before, args.after]
        outputs = [value for value in (args.output, getattr(args, "candidate", None)) if value]
        require(len({path.resolve() for path in outputs}) == len(outputs), "Output paths must be distinct")
        require(not any(output.resolve() == source.resolve() for source in inputs for output in outputs),
                "Refusing to overwrite an original input")
        if args.command == "analyze":
            report = analyze(args.release)
            profile = candidate_profile(report) if args.candidate else None
            if profile:
                _write(args.candidate, profile)
            _write(args.output, report)
        else:
            _write(args.output, compare(analyze(args.before), analyze(args.after)))
        return 0
    except (OSError, ValueError, zipfile.BadZipFile, NotImplementedError, RuntimeError) as error:
        print("Update Studio: " + str(error), file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
