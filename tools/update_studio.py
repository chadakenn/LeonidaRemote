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
from collections import Counter
from pathlib import Path

MAX_ARCHIVE = 64 * 1024 * 1024
MAX_MEMBER = 32 * 1024 * 1024
MAX_TOTAL = 128 * 1024 * 1024
MAX_ENTRIES = 64
FORMATS = {b"LAN1": "animations", b"LDT1": "data", b"LSP1": "objects"}
DATA_LAYOUTS = [(8, 1), (8, 1), (24, 2), (24, 2), (4, 1), (0, 1), (8, 1), (4, 1), (4, 1)]
# Metadata fingerprint only; the original table is never distributed.
V05_VEHICLE_PARTS_SHA256 = "b4a75a3463fbd37faa013c529ab79bee48efa156d78cc74e123dae532bb33171"
# Keyword evidence only. A match never selects an address or a command adapter.
FEATURE_KEYWORDS = (
    ("vehicle.customize", ("vehicle customize", "stance", "camber")),
    ("vehicle.traffic", ("traffic density", "crazy traffic")),
    ("weapon.editor", ("weapon editor", "hidden weapon")),
    ("weapon.aimbot", ("aimbot", "silent aim")),
    ("animation.paired", ("paired", "dance together", "fist bump")),
    ("wardrobe.worn_items", ("worn item",)),
    ("radio.player", ("mp3", "leonida player")),
    ("radio.auto_pause", ("auto pause", "airplay")),
    ("patches.vi", ("vi-patch",)),
    ("fun.ufo", ("ufo",)),
    ("command.phone_remote", ("phone remote",)),
    # Discovery counts only. None of these selects an address or an adapter.
    ("world.ipl", ("ipl menu", "all ipls")),
    ("session.viceonline", ("viceonline",)),
    ("vehicle.garage_xml", ("saved cars", "garage (saved")),
    ("vehicle.livery", ("livery", "wraps and liveries")),
    ("player.bodyguard", ("bodyguard",)),
    ("player.walk_style", ("walk style",)),
    ("world.mission_replay", ("mission replay",)),
    ("world.overlay", ("overlay menu",)),
    ("media.tv", ("tv menu", "m3u")),
    ("media.browser", ("web broweser", "web browser")),
)
# A phrase here means a changelog bullet names a command channel. It never selects an adapter.
COMMAND_REPLACEMENT_PHRASES = ("websocket", "http server", "command api", "command server", "web remote", "tcp server")
TRANSPORT_PHRASES = (
    ("transport.ftp_file_drop", ("ftp", "port 2121")),
    ("transport.airplay_audio", ("airplay",)),
    ("transport.local_settings", ("config.json",)),
)
DOC_NAMES = {"config.md", "translating.md", "changelog.txt", "language.json", "xml_community.md", "readme.txt"}
EXTENSION_FAMILY = re.compile(rb"L[A-Z][A-Z][0-9]")


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def require(condition: bool, message: str) -> None:
    if not condition:
        raise ValueError(message)


def _u32(data: bytes, offset: int, count: int = 1) -> tuple[int, ...]:
    require(0 <= offset <= len(data) - count * 4, "Truncated resource header")
    return struct.unpack_from("<" + "I" * count, data, offset)


def _publish(value):
    """Drop private measurement fields before a report can be written."""
    if isinstance(value, dict):
        return {key: _publish(item) for key, item in value.items() if not str(key).startswith("_")}
    if isinstance(value, list):
        return [_publish(item) for item in value]
    return value


def _feature_counts(texts) -> dict[str, int]:
    rows = list(texts)
    counts = {}
    for feature, needles in FEATURE_KEYWORDS:
        hits = sum(any(needle in text.lower() for needle in needles) for text in rows)
        if hits:
            counts[feature] = hits
    return counts


def _mentions(text: str, needle: str) -> int:
    return len(re.findall(r"(?<![a-z0-9])" + re.escape(needle) + r"(?![a-z0-9])", text.lower()))


def _command_interface(bullets: list[tuple[str, str]], changelog: str) -> dict:
    """Classify documented channels. FTP and AirPlay are not gameplay command replacements."""
    phone_sections = sorted({section or "UNSECTIONED" for section, text in bullets if _mentions(text, "phone remote")})
    replacement_sections = sorted({
        section or "UNSECTIONED" for section, text in bullets
        if (section or "").upper() in {"ADDED", "CHANGED", "NEW", "CHANGES"}
        and any(_mentions(text, phrase) for phrase in COMMAND_REPLACEMENT_PHRASES)
    })
    transports = {}
    for identity, needles in TRANSPORT_PHRASES:
        hits = sum(_mentions(changelog, needle) for needle in needles)
        if hits:
            transports[identity] = hits
    return dict(phone_remote_sections=phone_sections, replacement_documented=bool(replacement_sections),
                replacement_sections=replacement_sections, transport_counts=transports)


def _doc_key(path: str) -> str | None:
    parts = path.split("/")
    name = parts[-1].lower()
    if name not in DOC_NAMES:
        return None
    parent = parts[-2].lower() if len(parts) > 1 else ""
    if name == "readme.txt" and "webserver" in parent:
        return "webserver/readme.txt"
    return name


def _doc_status(before: dict, after: dict) -> list[dict]:
    def rows(report):
        found = {}
        for member in report.get("members", []):
            key = _doc_key(member["path"])
            if key is not None:
                require(key not in found, "Duplicate documentation member")
                found[key] = member["sha256"]
        return found

    old, new = rows(before), rows(after)
    result = []
    for name in sorted(old.keys() | new.keys()):
        left, right = old.get(name), new.get(name)
        status = "added" if left is None else "removed" if right is None else "unchanged" if left == right else "changed"
        result.append(dict(name=name, status=status))
    return result


def _integers(text: str) -> set[int]:
    found = set()
    for match in re.finditer(r"\d+(?: \d+)*", text):
        token = match.group().replace(" ", "")
        if token.isdigit() and len(token) <= 9:
            found.add(int(token))
    return found


def _jenkins_oaat(text: str) -> int:
    value = 0
    for byte in text.lower().encode("utf-8"):
        value = (value + byte) & 0xFFFFFFFF
        value = (value + ((value << 10) & 0xFFFFFFFF)) & 0xFFFFFFFF
        value ^= value >> 6
    value = (value + ((value << 3) & 0xFFFFFFFF)) & 0xFFFFFFFF
    value ^= value >> 11
    value = (value + ((value << 15) & 0xFFFFFFFF)) & 0xFFFFFFFF
    return value


def _page_layout(raw: bytes, prefix: int, fields: int):
    """Return reconstructed records when one fixed grammar consumes every page."""
    if prefix < 0 or fields < 0 or (prefix == 0 and fields == 0) or prefix > 32 or fields > 3:
        return None
    records = []
    for start in range(0, len(raw), 512):
        page = raw[start:start + 512]
        if len(page) != 512:
            return None
        count = struct.unpack_from("<H", page)[0]
        if count > 255:
            return None
        position = 2
        for _ in range(count):
            if position + prefix > 512:
                return None
            blob = page[position:position + prefix]
            position += prefix
            for _ in range(fields):
                end = page.find(b"\0", position, 512)
                if end < position:
                    return None
                try:
                    text = page[position:end].decode("utf-8")
                except UnicodeError:
                    return None
                if any(ord(char) < 32 or ord(char) == 127 for char in text):
                    return None
                blob += page[position:end + 1]
                position = end + 1
            records.append(blob)
        if any(page[position:]):
            return None
    return records


def classify_paged_table(raw: bytes) -> dict:
    """Find page grammars. Longer prefixes that only borrow label bytes are not new layouts."""
    found = []
    for prefix in range(0, 33):
        for fields in range(0, 4):
            records = _page_layout(raw, prefix, fields)
            if records is not None:
                found.append((prefix, fields, records))
    minimal = []
    for prefix, fields, records in found:
        degenerate = False
        for shorter, same_fields, earlier in found:
            if same_fields == fields and shorter < prefix and earlier == records:
                degenerate = True
                break
        if not degenerate:
            minimal.append((prefix, fields, len(records)))
    if len(minimal) == 1:
        prefix, fields, count = minimal[0]
        chosen = next(records for item_prefix, item_fields, records in found
                      if item_prefix == prefix and item_fields == fields)
        degenerate = [item_prefix for item_prefix, item_fields, records in found
                      if item_fields == fields and item_prefix > prefix and records == chosen]
        grammar = dict(status="unique_minimal", prefix_bytes=prefix, string_fields=fields,
                       candidate_records=count, degenerate_prefixes=degenerate, fully_decoded=False)
        if prefix >= 4 and prefix % 4 == 0:
            words = [struct.unpack_from("<I", record)[0] for record in chosen]
            grammar["leading_u32_distinct"] = len(set(words))
            if fields == 1:
                matched = 0
                for record in chosen:
                    end = record.find(b"\0", prefix)
                    label = record[prefix:end].decode("utf-8")
                    matched += _jenkins_oaat(label) == struct.unpack_from("<I", record)[0]
                grammar["leading_u32_equals_jenkins_oaat"] = matched
        return grammar
    if not minimal:
        return dict(status="undecoded", fully_decoded=False)
    return dict(status="ambiguous", fully_decoded=False,
                layouts=[dict(prefix_bytes=prefix, string_fields=fields, candidate_records=count)
                         for prefix, fields, count in minimal])


def _elf_image(loader: bytes, offset: int) -> dict | None:
    """Bounded ELF file image. NOBITS such as .bss is not part of the file."""
    if offset < 0 or offset + 64 > len(loader) or loader[offset:offset + 4] != b"\x7fELF":
        return None
    if loader[offset + 4] != 2 or loader[offset + 5] != 1 or loader[offset + 6] != 1:
        return None
    kind, machine = struct.unpack_from("<HH", loader, offset + 16)
    section_offset = struct.unpack_from("<Q", loader, offset + 40)[0]
    section_size, section_count, name_index = struct.unpack_from("<HHH", loader, offset + 58)
    if kind not in (2, 3) or machine != 62 or section_size != 64 or not 1 <= section_count <= 128:
        return None
    table = offset + section_offset
    if section_offset > len(loader) or table + section_count * 64 > len(loader):
        return None
    file_end = offset + 64
    names_blob = b""
    sections = []
    nobits = 0
    for index in range(section_count):
        name, section_type, _, _, file_offset, size, _, _, _, _ = struct.unpack_from(
            "<IIQQQQIIQQ", loader, table + index * 64)
        sections.append((name, section_type, file_offset, size))
        if section_type == 8:
            nobits += size
            continue
        if file_offset > len(loader) or offset + file_offset + size > len(loader):
            return None
        file_end = max(file_end, offset + file_offset + size)
    file_end = max(file_end, table + section_count * 64)
    if file_end > len(loader) or name_index >= len(sections):
        return None
    name_offset, name_size = sections[name_index][2], sections[name_index][3]
    names_blob = loader[offset + name_offset:offset + name_offset + name_size]
    names = []
    for name, _, _, _ in sections:
        if name >= len(names_blob):
            return None
        end = names_blob.find(b"\0", name)
        if end < name:
            return None
        try:
            names.append(names_blob[name:end].decode("utf-8"))
        except UnicodeError:
            return None
    image = loader[offset:file_end]
    window = loader[file_end:file_end + 16]
    adjacent = next((magic.decode() for magic in FORMATS if window.startswith(magic)), None)
    gap = None
    if adjacent is None:
        for magic in FORMATS:
            at = window.find(magic)
            if at >= 0:
                adjacent = magic.decode()
                gap = at
                break
    else:
        gap = 0
    return dict(offset=offset, size=len(image), sha256=sha256(image), elf_type=kind,
                section_names=names, nobits_bytes=nobits, adjacent_resource=adjacent,
                gap_to_adjacent_resource=gap)


def embedded_images(loader: bytes) -> list[dict]:
    """Nested ELF images only. The outer loader is reported separately."""
    found, start = [], 0
    while True:
        offset = loader.find(b"\x7fELF", start)
        if offset < 0:
            break
        start = offset + 1
        if offset == 0:
            continue
        image = _elf_image(loader, offset)
        if image is not None:
            found.append(image)
    require(len(found) <= 8, "Too many nested ELF images")
    return found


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
        record_hashes = []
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
                    record_hashes.append(sha256(page[record_start:position]))
                    if identities is not None:
                        identities[str(identity)] = sha256(page[record_start:position])
                        require(len(identities) <= 100_000, "Too many wardrobe identities")
                require(position <= 512 and not any(page[position:]), "Unexpected data page trailing bytes")
                count_total += count
            row["records"] = count_total
            row["_record_hashes"] = record_hashes
            if identities is not None:
                row["record_fingerprints"] = identities
        elif index == 9 and row["sha256"] == V05_VEHICLE_PARTS_SHA256:
            row.update(_vehicle_parts(raw))
            row["kind"] = "vehicle_part_names"
            row["grammar"] = classify_paged_table(raw)
        else:
            grammar = classify_paged_table(raw)
            row["grammar"] = grammar
            if (index == 9 and grammar.get("status") == "unique_minimal"
                    and grammar.get("prefix_bytes") == 4 and grammar.get("string_fields") == 1):
                row["grammar_family"] = "vehicle_part_names_unverified"
                row["review"] = ("Tenth table matches the reviewed vehicle-part record shape, "
                                 "but its fingerprint is not the verified table. Not activated.")
            else:
                row["review"] = ("Unique minimal page grammar is not activated"
                                 if grammar["status"] == "unique_minimal"
                                 else "No unique page grammar; range and fingerprint only")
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


def _ipl_catalog(data: bytes) -> dict:
    """Bounded LHM1 layout. Labels stay in the caller's buffer and are not returned.

    Duplicate detection compares whole 64-byte rows. It reports counts only.
    Link words are checked against row indexes and against the two identity
    words at the start of each row. A partial overlap does not decode the link.
    """
    require(len(data) >= 64 and data[:4] == b"LHM1", "Unsupported catalog header")
    version, size, _opaque, groups, group_offset, rows, row_offset, stride, links, link_offset, zero_a, zero_b = _u32(data, 4, 12)
    require(version == 1 and size == len(data) and data[44:64] == b"\0" * 20, "Unsupported catalog header")
    require(zero_a == 0 and zero_b == 0, "Unsupported catalog header")
    require(1 <= groups <= 32 and group_offset == 64 and 1 <= rows <= 10_000 and stride == 64,
            "Unsupported catalog table")
    require(0 <= links <= 100_000, "Unsupported catalog links")
    require(row_offset == group_offset + groups * 32 and link_offset == row_offset + rows * stride
            and link_offset + links * 8 == size, "Catalog ranges are inconsistent")
    group_counts = []
    cursor = 0
    for index in range(groups):
        first, count, label = struct.unpack_from("<II24s", data, group_offset + index * 32)
        require(first == cursor and count > 0 and first + count <= rows, "Invalid catalog group range")
        _label(label)
        group_counts.append(count)
        cursor += count
    require(cursor == rows, "Unconsumed catalog rows")
    stored = []
    zero_words_2_to_5 = 0
    for index in range(rows):
        row = data[row_offset + index * stride:row_offset + (index + 1) * stride]
        end = row.find(b"\0", 32)
        require(32 < end < stride, "Invalid catalog row label")
        row[32:end].decode("utf-8", errors="strict")
        if row[8:24] == b"\0" * 16:
            zero_words_2_to_5 += 1
        stored.append(row)
    copies = Counter(stored)
    owners = {}
    within_group_duplicates = 0
    start = 0
    for group_index, count in enumerate(group_counts):
        seen = set()
        for row in stored[start:start + count]:
            if row in seen:
                within_group_duplicates += 1
            seen.add(row)
            owners.setdefault(row, set()).add(group_index)
        start += count
    first_group_cross_listings = 0
    cross_listed_records = 0
    partner_groups = set()
    for row, count in copies.items():
        listed_in = owners[row]
        if len(listed_in) > 1:
            cross_listed_records += 1
            if 0 in listed_in:
                first_group_cross_listings += count - 1
                partner_groups.update(group for group in listed_in if group != 0)
    identity = set()
    for row in copies:
        identity.update(struct.unpack_from("<2I", row))
    link_identity_matches = [0, 0]
    links_are_row_indexes = links > 0
    links_are_group_indexes = links > 0
    for index in range(links):
        left, right = struct.unpack_from("<2I", data, link_offset + index * 8)
        for side, value in enumerate((left, right)):
            if value in identity:
                link_identity_matches[side] += 1
            if not 0 <= value < rows:
                links_are_row_indexes = False
            if not 0 <= value < groups:
                links_are_group_indexes = False
    return dict(size=size, version=version, groups=groups, rows=rows, links=links,
                group_counts=group_counts, distinct_records=len(copies),
                duplicate_records=sum(count - 1 for count in copies.values()),
                within_group_duplicates=within_group_duplicates,
                first_group_cross_listings=first_group_cross_listings,
                cross_listed_records=cross_listed_records,
                first_group_partner_groups=len(partner_groups),
                distinct_identity_words=len(identity), zero_words_2_to_5=zero_words_2_to_5,
                links_are_row_indexes=links_are_row_indexes,
                links_are_group_indexes=links_are_group_indexes,
                link_identity_matches=link_identity_matches,
                structural_valid=True, labels_omitted=True, coordinates_decoded=False,
                fully_decoded=False)


def _extension_record(fmt: str, identity: str, offset: int, blob: bytes, **extra) -> dict:
    return dict(id=identity, format=fmt, offset=offset, size=len(blob), sha256=sha256(blob),
                command_mapping="unsupported", **extra)


def discover_extensions(loader: bytes, resources: list[dict]) -> list[dict]:
    """Family magics outside the three reviewed formats. No command is inferred."""
    occupied = [(row["offset"], row["offset"] + row["size"]) for row in resources]
    found = []
    for match in EXTENSION_FAMILY.finditer(loader):
        offset = match.start()
        magic = match.group()
        if offset % 16 or offset < 64 or magic in FORMATS or offset + 64 > len(loader):
            continue
        version, claimed = struct.unpack_from("<2I", loader, offset + 4)
        if version != 1 or claimed < 64 or claimed % 16 or offset + claimed > len(loader):
            continue
        end = offset + claimed
        if any(not (end <= left or offset >= right) for left, right in occupied):
            continue
        blob = loader[offset:end]
        if magic == b"LHM1":
            try:
                detail = _ipl_catalog(blob)
            except (ValueError, UnicodeError, struct.error) as error:
                found.append(_extension_record("LHM1", "ipl", offset, blob, status="rejected",
                                               confidence="none", reason=str(error)))
                continue
            found.append(_extension_record("LHM1", "ipl", offset, blob, status="structural",
                                           confidence="partial", validation=detail))
        elif blob[52:64] == b"\0" * 12 and claimed <= 2 * 1024 * 1024:
            found.append(_extension_record(magic.decode(), "unparsed", offset, blob, status="unparsed",
                                           confidence="none"))
    require(len(found) <= 8, "Too many unrecognized resource structures")
    identities = [row["id"] for row in found if row["status"] != "rejected" and row["id"] != "unparsed"]
    require(len(identities) == len(set(identities)), "Ambiguous duplicate extension")
    return found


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
                loader_versions=loader_versions, resources=resources, rejected_resource_signatures=rejected,
                extensions=discover_extensions(data, resources), embedded_images=embedded_images(data))


def _language_delta(before, after) -> dict:
    if not isinstance(before, dict) or not isinstance(after, dict):
        return dict(available=False)
    old, new = set(before), set(after)
    changed = sum(before[key] != after[key] for key in old & new)

    def term_counts(term):
        hits_old = {key for key in old if _mentions(key, term)}
        hits_new = {key for key in new if _mentions(key, term)}
        return dict(added=len(hits_new - hits_old), removed=len(hits_old - hits_new), shared=len(hits_old & hits_new))

    return dict(available=True, added_keys=len(new - old), removed_keys=len(old - new), changed_values=changed,
                added_feature_counts=_feature_counts(new - old), removed_feature_counts=_feature_counts(old - new),
                interface_key_counts={term: term_counts(term) for term in ("phone", "remote")})


def _count_correspondences(report: dict) -> list[dict]:
    """Pair an unreviewed record count with a changelog bullet that states that integer."""
    bullets = report.get("_changelog_bullets") or []
    rows = []
    for resource in report.get("loader", {}).get("resources", []):
        for table in resource.get("validation", {}).get("tables", []):
            grammar = table.get("grammar") or {}
            if grammar.get("status") != "unique_minimal":
                continue
            count = grammar["candidate_records"]
            matches = []
            for section, text in bullets:
                if count not in _integers(text):
                    continue
                matches.extend(dict(feature=feature, section=section or "UNSECTIONED")
                               for feature, needles in FEATURE_KEYWORDS
                               if any(needle in text.lower() for needle in needles))
            if matches:
                rows.append(dict(table=table["index"], candidate_records=count, keyword_matches=matches))
    return rows


def _pair_mapping(report: dict, correspondences: list[dict]) -> dict:
    counts = {}
    for source in (report.get("language_feature_counts", {}), report.get("changelog", {}).get("feature_counts", {})):
        for feature, count in source.items():
            counts[feature] = counts.get(feature, 0) + count
    return dict(commands_verified=False, command_adapter="none", addresses_emitted=False,
                features=[dict(id=feature, status="unsupported", keyword_hits=count,
                               command_adapter="none", address_inferred=False)
                          for feature, count in sorted(counts.items())],
                count_correspondences=correspondences,
                unknowns=["A unique page grammar does not identify an algorithm or a command address",
                          "A changelog integer is not a schema field",
                          "Embedded ELF section names do not transfer menu descriptor offsets"])


def _mapping(report: dict) -> dict:
    return _pair_mapping(report, _count_correspondences(report))


def analyze(path: Path, *, _private: bool = False) -> dict:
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
        report["mapping"] = _mapping(report)
        return report if _private else _publish(report)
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
                report["language_feature_counts"] = _feature_counts(language)
                report["_language"] = language
            elif basename.lower() == "changelog.txt":
                require("changelog" not in report, "Multiple changelogs")
                changelog = data.decode("utf-8-sig")
                headings = [line.strip().strip("*") for line in changelog.splitlines()
                            if line.strip().strip("*").upper() in {"ADDED", "CHANGED", "FIXED", "REMOVED", "NEW", "CHANGES", "FIXES"}]
                bullets = []
                section = ""
                recognized = {"ADDED", "CHANGED", "FIXED", "REMOVED", "NEW", "CHANGES", "FIXES"}
                for line in changelog.splitlines():
                    heading = line.strip().strip("*").upper()
                    if heading in recognized:
                        section = heading
                    elif line.startswith("- "):
                        bullets.append((section, line[2:].strip()))
                # Do not copy changelog prose or resource labels into reports.
                report["changelog"] = dict(sha256=sha256(data), sections=headings,
                                            bullet_count=len(bullets),
                                            feature_counts=_feature_counts(text for _, text in bullets))
                report["command_interface"] = _command_interface(bullets, changelog)
                report["_changelog_bullets"] = bullets
    require(len(loaders) == 1, "Expected exactly one ELF loader")
    report["loader"] = loaders[0]
    report["mapping"] = _mapping(report)
    return report if _private else _publish(report)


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
    capabilities = [dict(id="catalog." + row["id"], status="review_required",
                         reason="Static structure validated; review identity and format before activation")
                    for row in resources]
    for resource in loader["resources"]:
        for table in resource.get("validation", {}).get("tables", []):
            grammar = table.get("grammar")
            if not grammar:
                continue
            if grammar["status"] == "unique_minimal":
                reason = ("Structural candidate only: %d-byte prefix, %d string field(s), %d records. "
                          "Not activated and no command address is inferred."
                          % (grammar["prefix_bytes"], grammar["string_fields"], grammar["candidate_records"]))
                if table.get("grammar_family") == "vehicle_part_names_unverified":
                    reason += " Shape matches vehicle-part records, but the fingerprint is not the verified table."
            else:
                reason = "No unique page grammar. The table is not activated and no command address is inferred."
            capabilities.append(dict(id="catalog.data.table%d" % table["index"], status="review_required", reason=reason))
    for feature, count in sorted(report.get("language_feature_counts", {}).items()):
        capabilities.append(dict(id=feature, status="unsupported",
                                 reason="Language-key keyword count %d. Not a command mapping." % count))
    for feature, count in sorted(report.get("changelog", {}).get("feature_counts", {}).items()):
        if any(row["id"] == feature for row in capabilities):
            continue
        if feature == "command.phone_remote" and not report.get("command_interface", {}).get("replacement_documented"):
            reason = "Listed as removed. No added or changed bullet documents a replacement command interface."
        else:
            reason = "Changelog keyword count %d. Not a command mapping." % count
        capabilities.append(dict(id=feature, status="unsupported", reason=reason))
    if report.get("command_interface", {}).get("replacement_documented"):
        capabilities.append(dict(id="command.replacement_interface", status="review_required",
                                 reason="A changelog phrase names a command channel. It is not activated and no address is inferred."))
    used = {row["id"] for row in capabilities}
    for index, extension in enumerate(loader.get("extensions", [])):
        detail = extension.get("validation") or {}
        if extension.get("status") == "rejected":
            identity = "catalog.rejected.%d" % index
            reason = "Extension signature failed structural validation. No parser and no command is inferred."
        elif extension["id"] == "unparsed":
            identity = "catalog.unparsed." + extension["format"].lower()
            reason = "Unrecognized resource family. Bytes are fingerprinted only. No command is inferred."
        else:
            identity = "catalog." + extension["id"]
            reason = ("Structural candidate only: %d groups, %d stored rows, %d distinct records, "
                      "%d exact duplicate rows, %d links. "
                      "Labels, coordinates, and link targets are omitted. Not a gameplay command."
                      % (detail.get("groups", 0), detail.get("rows", 0), detail.get("distinct_records", 0),
                         detail.get("duplicate_records", 0), detail.get("links", 0)))
        if identity in used:
            identity = "%s.%d" % (identity, index)
        used.add(identity)
        capabilities.append(dict(id=identity, status="review_required", reason=reason))
    capabilities.append(dict(id="command.direct", status="review_required",
                             reason="Commands are never inferred; independent mapping review required"))
    profile = dict(schemaVersion=1, id="leonida-" + release, release=release,
                   loaderSha256=loader["sha256"], loaderSize=loader["size"],
                   loaderVersion=loader["loader_versions"][0], reviewed=False, commandAdapter="none",
                   resources=resources, capabilities=capabilities)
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
            tables = []
            for index in sorted(old_tables.keys() | new_tables.keys()):
                old_table, new_table = old_tables.get(index), new_tables.get(index)
                if old_table is None:
                    status = "added"
                elif new_table is None:
                    status = "removed"
                elif old_table["sha256"] == new_table["sha256"]:
                    status = "unchanged"
                else:
                    status = "changed"
                item = dict(index=index, status=status)
                old_hashes = old_table.get("_record_hashes") if old_table else None
                new_hashes = new_table.get("_record_hashes") if new_table else None
                if old_hashes is not None and new_hashes is not None and status == "changed":
                    old_count, new_count = Counter(old_hashes), Counter(new_hashes)
                    shared = 0
                    for left_hash, right_hash in zip(old_hashes, new_hashes):
                        if left_hash != right_hash:
                            break
                        shared += 1
                    item["added_records"] = sum((new_count - old_count).values())
                    item["removed_records"] = sum((old_count - new_count).values())
                    item["shared_prefix_records"] = shared
                if old_table is not None and new_table is not None:
                    old_records = old_table.get("record_fingerprints")
                    new_records = new_table.get("record_fingerprints")
                    if old_records is not None and new_records is not None:
                        common = old_records.keys() & new_records.keys()
                        item["record_identity"] = dict(added=len(new_records.keys() - old_records.keys()),
                            removed=len(old_records.keys() - new_records.keys()),
                            changed=sum(old_records[key] != new_records[key] for key in common),
                            unchanged=sum(old_records[key] == new_records[key] for key in common))
                if new_table and new_table.get("grammar"):
                    item["grammar_status"] = new_table["grammar"]["status"]
                if new_table and new_table.get("grammar_family"):
                    item["grammar_family"] = new_table["grammar_family"]
                    item["support"] = "unsupported"
                tables.append(item)
            row["tables"] = tables
        resources.append(row)

    def extension_key(row: dict) -> tuple:
        return row["format"], row.get("sha256", ""), row.get("status", "")

    old_extensions = {extension_key(row): row for row in before["loader"].get("extensions", [])}
    new_extensions = {extension_key(row): row for row in after["loader"].get("extensions", [])}
    extensions = []
    for key in sorted(old_extensions.keys() | new_extensions.keys()):
        left, right = old_extensions.get(key), new_extensions.get(key)
        chosen = right or left
        extensions.append(dict(format=chosen["format"], status="added" if left is None else "removed" if right is None else "unchanged",
                               offset=chosen["offset"], size=chosen["size"], sha256=chosen.get("sha256", ""),
                               parse_status=chosen.get("status", ""), command_mapping="unsupported",
                               groups=(chosen.get("validation") or {}).get("groups"),
                               rows=(chosen.get("validation") or {}).get("rows"),
                               distinct_records=(chosen.get("validation") or {}).get("distinct_records"),
                               duplicate_records=(chosen.get("validation") or {}).get("duplicate_records"),
                               links=(chosen.get("validation") or {}).get("links")))
    old_images = {image["sha256"]: image for image in before["loader"].get("embedded_images", [])}
    new_images = {image["sha256"]: image for image in after["loader"].get("embedded_images", [])}
    images = []
    for digest in sorted(old_images.keys() | new_images.keys()):
        left, right = old_images.get(digest), new_images.get(digest)
        chosen = right or left
        images.append(dict(sha256=digest, status="added" if left is None else "removed" if right is None else "unchanged",
                           offset=chosen["offset"], size=chosen["size"], section_names=chosen["section_names"],
                           adjacent_resource=chosen["adjacent_resource"],
                           gap_to_adjacent_resource=chosen["gap_to_adjacent_resource"]))
    features = [dict(id="catalog." + row["id"], resource_status=row["status"],
                     compatibility="static_bytes_verified" if row["status"] == "unchanged" else "review_required")
                for row in resources]
    language = _language_delta(before.get("_language"), after.get("_language"))
    correspondences = _count_correspondences(after)
    return dict(reportVersion=1, before_sha256=before["loader"]["sha256"], after_sha256=after["loader"]["sha256"],
                before_versions=before["loader"]["release_versions"], after_versions=after["loader"]["release_versions"],
                features=features, embedded_images=images, language_delta=language,
                documentation=_doc_status(before, after),
                command_interface=after.get("command_interface", dict(replacement_documented=False, phone_remote_sections=[])),
                count_correspondences=correspondences,
                resources=resources, extensions=extensions, commands_verified=False, review_required=True,
                mapping=_pair_mapping(after, correspondences),
                limitations=["Identical resource bytes do not establish identical command mappings or gameplay behavior",
                             "A unique page grammar or a matching changelog count is not a command mapping",
                             "An FTP file drop or an AirPlay receiver is not a gameplay command interface",
                             "Commands are never inferred from labels, offsets, or changelog prose",
                             "An LHM1 stored-row count is a table measurement, not a changelog IPL count or a load command"])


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
            _write(args.output, compare(analyze(args.before, _private=True), analyze(args.after, _private=True)))
        return 0
    except (OSError, ValueError, zipfile.BadZipFile, NotImplementedError, RuntimeError) as error:
        print("Update Studio: " + str(error), file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
