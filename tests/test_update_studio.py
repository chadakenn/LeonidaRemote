import contextlib
import copy
import io
import json
import struct
import tempfile
import unittest
import zipfile
from pathlib import Path

from tools import update_studio as studio

ROOT = Path(__file__).resolve().parents[1]


def animation():
    pool = b"clip\0"
    size = 64 + 2 * 32 + 8 + len(pool)
    header = b"LAN1" + struct.pack("<7I", 1, 2, 64, 1, 128, 136, size)
    return header.ljust(64, b"\0") + struct.pack("<II24s", 1, 1, b"root") + \
        struct.pack("<II24s", 123, 0, b"clip") + struct.pack("<II", 123, 0) + pool


def objects():
    header = b"LSP1" + struct.pack("<8I", 1, 144, 0, 1, 64, 1, 96, 48)
    return header.ljust(64, b"\0") + struct.pack("<II24s", 0, 1, b"group") + \
        struct.pack("<II40s", 42, 0, b"prop")


def data_tables(count=1):
    header = b"LDT1" + struct.pack("<4I", (count + 1) * 512, 0, 512, count)
    header += b"".join(struct.pack("<II", index + 1, 1) for index in range(count))
    pages = []
    for index in range(count):
        if index < len(studio.DATA_LAYOUTS):
            prefix, fields = studio.DATA_LAYOUTS[index]
            metadata = struct.pack("<I", 42).ljust(prefix, b"\0") if index in (0, 1, 8) else bytes(prefix)
            page = struct.pack("<H", 1) + metadata + b"entry\0" * fields
        else:
            page = b"future format"
        pages.append(page.ljust(512, b"\0"))
    return header.ljust(512, b"\0") + b"".join(pages)


def elf(resources=True):
    header = b"\x7fELF\x02\x01\x01".ljust(64, b"\0")
    markers = b"LEONIDA_VERSION=v9.9b\0LeonidaLoader 2.1\0"
    return header + markers + (animation() + data_tables() + objects() if resources else b"")


class UpdateStudioTests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)

    def archive(self, members=None, name="release.zip"):
        path = self.root / name
        with zipfile.ZipFile(path, "w") as archive:
            for key, value in (members or {"original/loader.elf": elf(), "original/language.json": b"{}"}).items():
                archive.writestr(key, value)
        return path

    def test_synthetic_zip_inventory_fingerprints_and_versions(self):
        path = self.archive()
        report = studio.analyze(path)
        self.assertEqual(studio.sha256(path.read_bytes()), report["input_sha256"])
        self.assertEqual(studio.sha256(elf()), report["loader"]["sha256"])
        self.assertEqual(["v9.9b"], report["loader"]["release_versions"])
        self.assertEqual(["2.1"], report["loader"]["loader_versions"])
        self.assertEqual({"animations", "data", "objects"}, {row["id"] for row in report["loader"]["resources"]})
        self.assertEqual([path], list(self.root.iterdir()))
        self.assertFalse(report["validation"]["commands_verified"])

    def test_unknown_release_candidate_never_enables_commands(self):
        profile = studio.candidate_profile(studio.analyze(self.archive()))
        self.assertFalse(profile["reviewed"])
        self.assertEqual("none", profile["commandAdapter"])
        self.assertTrue(all(row["status"] == "review_required" for row in profile["capabilities"]))

    def test_elf_analysis_without_zip_is_read_only_and_no_candidate(self):
        path = self.root / "loader.elf"
        path.write_bytes(elf())
        report = studio.analyze(path)
        self.assertEqual("elf", report["kind"])
        with self.assertRaisesRegex(ValueError, "original ZIP"):
            studio.candidate_profile(report)

    def test_malformed_zip_rejected(self):
        path = self.root / "bad.zip"
        path.write_bytes(b"PK\x03\x04broken")
        with self.assertRaises(zipfile.BadZipFile):
            studio.analyze(path)

    def test_unsafe_archive_paths_rejected(self):
        for name in ("../loader.elf", "/loader.elf", "C:/loader.elf", "dir\\loader.elf", "./loader.elf", "dir//loader.elf"):
            # ZipInfo normalizes Windows separators while creating a fixture.
            # Replace both filename headers to exercise a genuinely unsafe ZIP.
            path = self.archive({name.replace("\\", "/"): elf()})
            if "\\" in name:
                path.write_bytes(path.read_bytes().replace(name.replace("\\", "/").encode(), name.encode()))
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, "Unsafe"):
                studio.analyze(path)

    def test_case_insensitive_duplicate_member_rejected(self):
        path = self.archive({"loader.elf": elf(), "LOADER.ELF": elf()})
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            studio.analyze(path)

    def test_multiple_loaders_rejected(self):
        with self.assertRaisesRegex(ValueError, "exactly one"):
            studio.analyze(self.archive({"one.elf": elf(), "two.elf": elf()}))

    def test_archive_symlink_rejected(self):
        path = self.root / "symlink.zip"
        info = zipfile.ZipInfo("loader.elf")
        info.create_system = 3
        info.external_attr = 0o120777 << 16
        with zipfile.ZipFile(path, "w") as archive:
            archive.writestr(info, b"elsewhere")
        with self.assertRaisesRegex(ValueError, "symlinks"):
            studio.analyze(path)

    def test_corrupt_crc_rejected(self):
        path = self.archive()
        with zipfile.ZipFile(path) as archive:
            member = archive.infolist()[0]
            offset = member.header_offset + 30 + len(member.filename.encode()) + len(member.extra)
        raw = bytearray(path.read_bytes())
        raw[offset + 20] ^= 1
        path.write_bytes(raw)
        with self.assertRaises(zipfile.BadZipFile):
            studio.analyze(path)

    def test_member_limit_checked_before_reading(self):
        path = self.archive({str(index): b"" for index in range(studio.MAX_ENTRIES + 1)})
        with self.assertRaisesRegex(ValueError, "Too many"):
            studio.analyze(path)

    def test_resource_magic_false_positive_is_not_discovery(self):
        found, rejected = studio.discover_resources(b"instructions LAN1\0\0\0")
        self.assertEqual([], found)
        self.assertEqual(1, len(rejected))

    def test_animation_cycle_and_string_index_rejected(self):
        cycle = bytearray(animation())
        struct.pack_into("<II", cycle, 64, 0, 1)
        self.assertEqual([], studio.discover_resources(bytes(cycle))[0])
        index = bytearray(animation())
        struct.pack_into("<I", index, 132, 2)
        self.assertEqual([], studio.discover_resources(bytes(index))[0])

    def test_duplicate_valid_resource_regions_are_ambiguous(self):
        with self.assertRaisesRegex(ValueError, "Ambiguous"):
            studio.discover_resources(objects() * 2)

    def test_data_page_trailing_bytes_are_rejected(self):
        raw = bytearray(data_tables())
        raw[-1] = 1
        self.assertEqual([], studio.discover_resources(bytes(raw))[0])

    def test_future_data_table_is_partial_and_not_decoded(self):
        found, _ = studio.discover_resources(data_tables(10))
        self.assertEqual("partial", found[0]["confidence"])
        self.assertFalse(found[0]["validation"]["tables"][9]["fully_decoded"])
        self.assertNotIn("records", found[0]["validation"]["tables"][9])

    def test_changed_bytes_never_imply_favorite_identity_or_commands(self):
        before = studio.analyze(self.archive())
        after = copy.deepcopy(before)
        after["loader"]["resources"][0]["sha256"] = "0" * 64
        report = studio.compare(before, after)
        animation_row = next(row for row in report["resources"] if row["id"] == "animations")
        self.assertEqual("unverified", animation_row["cross_release_identity"])
        self.assertTrue(report["review_required"])
        self.assertFalse(report["commands_verified"])

    def test_report_does_not_copy_resource_labels(self):
        report = studio.analyze(self.archive())
        text = json.dumps(report)
        self.assertNotIn('"prop"', text)
        self.assertNotIn('"clip"', text)
        self.assertNotIn('"entry"', text)

    def test_cli_protects_original_inputs(self):
        path = self.archive(name="original.json")
        before = path.read_bytes()
        with contextlib.redirect_stderr(io.StringIO()):
            result = studio.main(["analyze", str(path), "--output", str(path)])
        self.assertEqual(2, result)
        self.assertEqual(before, path.read_bytes())

    def test_cli_writes_separate_candidate_and_report(self):
        path = self.archive()
        report, candidate = self.root / "report.json", self.root / "candidate.json"
        self.assertEqual(0, studio.main(["analyze", str(path), "--output", str(report), "--candidate", str(candidate)]))
        self.assertTrue(json.loads(report.read_text())["validation"]["review_required"])
        self.assertFalse(json.loads(candidate.read_text())["reviewed"])

    def test_invalid_language_structure_rejected(self):
        with self.assertRaisesRegex(ValueError, "language JSON"):
            studio.analyze(self.archive({"loader.elf": elf(), "language.json": b"[]"}))

    def test_unsupported_elf_endianness_rejected(self):
        raw = bytearray(elf())
        raw[5] = 2
        with self.assertRaisesRegex(ValueError, "byte order"):
            studio.analyze(self.archive({"loader.elf": bytes(raw)}))

    def test_vehicle_part_page_format_is_unsigned_sorted_and_bounded(self):
        raw = (struct.pack("<H", 3) + struct.pack("<I", 1) + b"A\0" +
               struct.pack("<I", 0x80000000) + b"B\0" + struct.pack("<I", 0xffffffff) + b"C\0").ljust(512, b"\0")
        self.assertEqual(3, studio._vehicle_parts(raw)["records"])
        corruptions = [raw[:2] + bytes(4) + raw[6:], raw[:8] + struct.pack("<I", 1) + raw[12:],
                       raw[:-1] + b"x", raw[:6] + b"\xff" + raw[7:], struct.pack("<H", 103) + raw[2:], raw[:-1]]
        for corrupt in corruptions:
            with self.subTest(raw=corrupt[:20]), self.assertRaises((ValueError, UnicodeError)):
                studio._vehicle_parts(corrupt)

    def test_unrecognized_tenth_table_does_not_inherit_vehicle_part_schema(self):
        detail = studio._data(data_tables(10))
        self.assertFalse(detail["fully_decoded"])
        self.assertFalse(detail["tables"][9]["fully_decoded"])
        self.assertNotIn("records", detail["tables"][9])

    def test_wardrobe_comparison_reports_exact_record_identity_without_labels(self):
        before = studio.analyze(self.archive())
        after = copy.deepcopy(before)
        resource = next(r for r in after["loader"]["resources"] if r["id"] == "data")
        fingerprints = resource["validation"]["tables"][0]["record_fingerprints"]
        fingerprints["43"] = "b" * 64
        report = studio.compare(before, after)
        table = next(r for r in report["resources"] if r["id"] == "data")["tables"][0]
        self.assertEqual(dict(added=1, removed=0, changed=0, unchanged=1), table["record_identity"])
        fingerprints["42"] = "c" * 64
        report = studio.compare(before, after)
        table = next(r for r in report["resources"] if r["id"] == "data")["tables"][0]
        self.assertEqual(1, table["record_identity"]["changed"])

    def _candidate_tables(self) -> bytes:
        pages = []
        for index in range(9):
            prefix, fields = studio.DATA_LAYOUTS[index]
            pages.append((struct.pack("<H", 1) + (struct.pack("<I", 42) + bytes(prefix - 4) if index in (0, 1, 8) else bytes(prefix)) + b"entry\0" * fields).ljust(512, b"\0"))
        # Opaque prefixes use bytes below 32 so a string cannot start inside them.
        # Every label is longer than the 32-byte search prefix, and each page holds
        # more bytes than count * 32, so a fixed stride cannot absorb the trailing zeros.
        def record(ordinal: int, text: bytes) -> bytes:
            label = text + b"x" * (30 - len(text))
            return struct.pack("<I", 0x04030201 + ordinal * 0x04040404) + label + b"\0"

        first = struct.pack("<H", 2) + record(0, b"alpha-secret-label") + record(1, b"quartz-label")
        second = struct.pack("<H", 2) + record(2, b"beta-secret-label") + record(3, b"zeta-label")
        pages.extend((first.ljust(512, b"\0"), second.ljust(512, b"\0")))
        header = b"LDT1" + struct.pack("<4I", 12 * 512, 0, 512, 10)
        header += b"".join(struct.pack("<II", index + 1, 1) for index in range(9))
        header += struct.pack("<II", 10, 2)
        return header.ljust(512, b"\0") + b"".join(pages)

    def test_unique_page_grammar_hides_labels_and_does_not_enable_commands(self):
        discovered, _ = studio.discover_resources(animation() + self._candidate_tables() + objects())
        data = next(row for row in discovered if row["id"] == "data")
        grammar = next(table for table in data["validation"]["tables"] if table["index"] == 9)["grammar"]
        self.assertEqual("unique_minimal", grammar["status"])
        self.assertEqual(4, grammar["prefix_bytes"])
        self.assertEqual(1, grammar["string_fields"])
        self.assertEqual(4, grammar["candidate_records"])
        self.assertIn(5, grammar["degenerate_prefixes"])
        self.assertNotIn("layouts", grammar)
        language = json.dumps({"Aimbot": "hidden aimbot sentence", "Stance & wheels": "hidden stance sentence"}).encode()
        changelog = b"ADDED\n- Vehicle Customize: 4 parts stay hidden\nREMOVED\n- Phone remote\n"
        report = studio.analyze(self.archive({
            "loader.elf": elf(resources=False) + animation() + self._candidate_tables() + objects(),
            "language.json": language,
            "changelog.txt": changelog,
        }))
        text = json.dumps(report)
        self.assertNotIn("alpha-secret-label", text)
        self.assertNotIn("hidden aimbot sentence", text)
        self.assertNotIn("4 parts stay hidden", text)
        self.assertNotIn("_record_hashes", text)
        self.assertEqual("unsupported", next(row["status"] for row in report["mapping"]["features"] if row["id"] == "weapon.aimbot"))
        self.assertFalse(report["mapping"]["addresses_emitted"])
        self.assertEqual("none", report["mapping"]["command_adapter"])
        self.assertEqual([{"feature": "vehicle.customize", "section": "ADDED"}],
                         report["mapping"]["count_correspondences"][0]["keyword_matches"])
        profile = studio.candidate_profile(report)
        self.assertFalse(profile["reviewed"])
        self.assertEqual("none", profile["commandAdapter"])
        self.assertTrue(all(row["status"] in {"review_required", "unsupported"} for row in profile["capabilities"]))
        self.assertTrue(all("address" not in row for row in profile["capabilities"]))
        phone = next(row for row in profile["capabilities"] if row["id"] == "command.phone_remote")
        self.assertEqual("unsupported", phone["status"])
        self.assertFalse(report["command_interface"]["replacement_documented"])
        self.assertEqual(["REMOVED"], report["command_interface"]["phone_remote_sections"])
        self.assertNotIn("command.replacement_interface", {row["id"] for row in profile["capabilities"]})
        table = next(row for row in profile["capabilities"] if row["id"] == "catalog.data.table9")
        self.assertEqual("review_required", table["status"])
        self.assertIn("4-byte prefix", table["reason"])
        self.assertIn("not the verified table", table["reason"])
        tenth = next(item for item in data["validation"]["tables"] if item["index"] == 9)
        self.assertEqual("vehicle_part_names_unverified", tenth["grammar_family"])
        self.assertFalse(tenth["fully_decoded"])
        published = next(item for item in next(
            row for row in report["loader"]["resources"] if row["id"] == "data")["validation"]["tables"]
            if item["index"] == 9)
        self.assertEqual("vehicle_part_names_unverified", published["grammar_family"])
        before = studio.analyze(self.archive({"loader.elf": elf(), "language.json": b"{}"}), _private=True)
        after = studio.analyze(self.archive({
            "loader.elf": elf(resources=False) + animation() + self._candidate_tables() + objects(),
            "language.json": b"{}",
        }, name="future.zip"), _private=True)
        compared = studio.compare(before, after)
        compared_tenth = next(item for item in next(
            row for row in compared["resources"] if row["id"] == "data")["tables"] if item["index"] == 9)
        self.assertEqual("added", compared_tenth["status"])
        self.assertEqual("vehicle_part_names_unverified", compared_tenth["grammar_family"])
        self.assertEqual("unsupported", compared_tenth["support"])
        self.assertFalse(compared["commands_verified"])
        self.assertNotIn("alpha-secret-label", json.dumps(compared))

    def test_file_drop_and_audio_receiver_are_not_command_replacements(self):
        changelog = b"\n".join([
            b"ADDED",
            b"- AirPlay station stays available",
            b"- Copy songs over FTP on port 2121",
            b"REMOVED",
            b"- Phone remote",
            b"",
        ])
        report = studio.analyze(self.archive({
            "loader.elf": elf(),
            "language.json": b"{}",
            "changelog.txt": changelog,
            "CONFIG.md": b"# local settings\nconfig.json\n",
        }))
        interface = report["command_interface"]
        self.assertEqual(["REMOVED"], interface["phone_remote_sections"])
        self.assertFalse(interface["replacement_documented"])
        self.assertEqual([], interface["replacement_sections"])
        self.assertGreater(interface["transport_counts"]["transport.ftp_file_drop"], 0)
        self.assertGreater(interface["transport_counts"]["transport.airplay_audio"], 0)
        self.assertNotIn("port 2121", json.dumps(interface["transport_counts"]))
        profile = studio.candidate_profile(report)
        self.assertEqual("none", profile["commandAdapter"])
        self.assertFalse(profile["reviewed"])
        phone = next(row for row in profile["capabilities"] if row["id"] == "command.phone_remote")
        self.assertEqual("unsupported", phone["status"])
        self.assertNotIn("command.replacement_interface", {row["id"] for row in profile["capabilities"]})

    def test_named_command_channel_stays_unverified(self):
        changelog = b"ADDED\n- A WebSocket command server is described here\n"
        report = studio.analyze(self.archive({"loader.elf": elf(), "language.json": b"{}", "changelog.txt": changelog}))
        interface = report["command_interface"]
        self.assertTrue(interface["replacement_documented"])
        self.assertEqual(["ADDED"], interface["replacement_sections"])
        self.assertNotIn("WebSocket", json.dumps(interface))
        profile = studio.candidate_profile(report)
        self.assertEqual("none", profile["commandAdapter"])
        self.assertFalse(profile["reviewed"])
        row = next(item for item in profile["capabilities"] if item["id"] == "command.replacement_interface")
        self.assertEqual("review_required", row["status"])
        self.assertTrue(all("address" not in item for item in profile["capabilities"]))
        self.assertTrue(all(item["status"] in {"review_required", "unsupported"} for item in profile["capabilities"]))

    def test_ambiguous_page_grammar_is_not_selected(self):
        page = struct.pack("<H", 1) + b"AB\0CD\0"
        grammar = studio.classify_paged_table(page.ljust(512, b"\0"))
        self.assertEqual("ambiguous", grammar["status"])
        self.assertNotIn("candidate_records", grammar)
        self.assertGreaterEqual(len(grammar["layouts"]), 2)

    def test_changed_records_report_counts_without_labels(self):
        first = self.archive({"loader.elf": elf(), "language.json": b"{}"}, name="before.zip")
        prefix, _fields = studio.DATA_LAYOUTS[0]
        page = struct.pack("<H", 2) + (struct.pack("<I", 42) + bytes(prefix - 4) + b"entry\0") + (struct.pack("<I", 43) + bytes(prefix - 4) + b"other\0")
        blob = bytearray(data_tables())
        blob[512:1024] = page.ljust(512, b"\0")
        second = self.archive({"loader.elf": elf(resources=False) + animation() + bytes(blob) + objects(),
                               "language.json": b"{}"}, name="after.zip")
        report = studio.compare(studio.analyze(first, _private=True), studio.analyze(second, _private=True))
        table = next(row for row in next(item for item in report["resources"] if item["id"] == "data")["tables"]
                     if row["index"] == 0)
        self.assertEqual("changed", table["status"])
        self.assertEqual(1, table["added_records"])
        self.assertEqual(0, table["removed_records"])
        self.assertNotIn("other", json.dumps(report))
        self.assertNotIn("entry", json.dumps(report))

    def test_nested_elf_image_excludes_nobits(self):
        names = b"\0.text\0.shstrtab\0.bss\0"
        header = bytearray(64)
        header[0:4] = b"\x7fELF"
        header[4:7] = bytes((2, 1, 1))
        struct.pack_into("<HHI", header, 16, 3, 62, 1)
        struct.pack_into("<QQQIHHHHHH", header, 24, 0, 0, 64, 0, 64, 0, 0, 64, 4, 2)
        sections = bytearray(64 * 4)
        text_offset = 64 + len(sections)
        name_offset = text_offset + 4
        struct.pack_into("<IIQQQQIIQQ", sections, 64, 1, 1, 0, 0, text_offset, 4, 0, 0, 1, 0)
        struct.pack_into("<IIQQQQIIQQ", sections, 128, 7, 1, 0, 0, name_offset, len(names), 0, 0, 1, 0)
        struct.pack_into("<IIQQQQIIQQ", sections, 192, 17, 8, 0, 0, 0, 5000, 0, 0, 1, 0)
        image = bytes(header) + bytes(sections) + b"CODE" + names
        outer = b"\x7fELF" + b"\0" * 60 + image
        found = studio.embedded_images(outer)
        self.assertEqual([(len(image), studio.sha256(image), 5000)],
                         [(row["size"], row["sha256"], row["nobits_bytes"]) for row in found])
        self.assertNotIn("CODE", json.dumps(found))

    def _loader_bytes(self, archive: Path) -> bytes:
        with zipfile.ZipFile(archive) as bundle:
            return next(bundle.read(info) for info in bundle.infolist() if info.filename.lower().endswith(".elf"))

    def _private_sample_label(self, archive: Path) -> str:
        """Read one original label in memory so the report can be checked without storing it."""
        with zipfile.ZipFile(archive) as bundle:
            loader = next(bundle.read(info) for info in bundle.infolist() if info.filename.lower().endswith(".elf"))
        data = next(row for row in studio.discover_resources(loader)[0] if row["id"] == "data")
        table = next(row for row in data["validation"]["tables"] if row["index"] == 0)
        raw = loader[data["offset"] + table["first_page"] * 512:data["offset"] + (table["first_page"] + table["pages"]) * 512]
        prefix, _fields = studio.DATA_LAYOUTS[0]
        for page_start in range(0, len(raw), 512):
            page = raw[page_start:page_start + 512]
            count = struct.unpack_from("<H", page)[0]
            position = 2
            for _ in range(count):
                position += prefix
                end = page.find(b"\0", position)
                label = page[position:end].decode("utf-8")
                position = end + 1
                if len(label) >= 3:
                    return label
        self.fail("Original garment table had no sample label")

    def test_optional_original_releases_match_reviewed_measurements(self):
        import os
        directory = os.environ.get("LEONIDA_RESOURCES")
        if not directory:
            self.skipTest("Set LEONIDA_RESOURCES for private original-file checks")
        root = Path(directory)
        before = root / "LeonidaMenu_v0.4b1.zip"
        after = root / "LeonidaMenu_v0.5b.zip"
        report = studio.compare(studio.analyze(before, _private=True), studio.analyze(after, _private=True))
        text = json.dumps(report)
        self.assertNotIn("Phone remote", text)
        label = self._private_sample_label(after)
        self.assertGreaterEqual(len(label), 3)
        self.assertNotIn(label, text)
        data = next(row for row in report["resources"] if row["id"] == "data")
        self.assertEqual(["unchanged"] * 8, [row["status"] for row in data["tables"] if 1 <= row["index"] <= 8])
        garments = next(row for row in data["tables"] if row["index"] == 0)
        tenth = next(row for row in data["tables"] if row["index"] == 9)
        self.assertEqual(15, garments["added_records"])
        self.assertEqual(0, garments["removed_records"])
        self.assertEqual(1648, garments["shared_prefix_records"])
        self.assertEqual("unique_minimal", tenth["grammar_status"])
        fresh = studio.analyze(after)
        grammar = next(table["grammar"] for table in next(
            row for row in fresh["loader"]["resources"] if row["id"] == "data")["validation"]["tables"]
            if table["index"] == 9)
        self.assertEqual(dict(status="unique_minimal", prefix_bytes=4, string_fields=1, candidate_records=3568),
                         {key: grammar[key] for key in ("status", "prefix_bytes", "string_fields", "candidate_records")})
        self.assertEqual(3568, grammar["leading_u32_distinct"])
        self.assertEqual(0, grammar["leading_u32_equals_jenkins_oaat"])
        self.assertEqual([{"feature": "vehicle.customize", "section": "ADDED"}],
                         [row for row in fresh["mapping"]["count_correspondences"][0]["keyword_matches"]
                          if row["feature"] == "vehicle.customize"])
        self.assertEqual(dict(available=True, added_keys=263, removed_keys=25, changed_values=0),
                         {key: report["language_delta"][key] for key in ("available", "added_keys", "removed_keys", "changed_values")})
        images = {row["status"]: row for row in report["embedded_images"]}
        self.assertEqual(647376, images["removed"]["size"])
        self.assertEqual(265952, images["removed"]["offset"])
        self.assertEqual("5963f76f3ba827e67877d6a43947f7e660a4f43c954c2bc165109688d64f18f2", images["removed"]["sha256"])
        self.assertEqual(659608, images["added"]["size"])
        self.assertEqual(584672, images["added"]["offset"])
        self.assertEqual("58a19ce879a3f4a60e15bc3d8f99819fff2a084d9edabe04c61c7b1a63b179f7", images["added"]["sha256"])
        self.assertEqual(0, images["removed"]["gap_to_adjacent_resource"])
        self.assertEqual(8, images["added"]["gap_to_adjacent_resource"])
        self.assertEqual("LAN1", images["removed"]["adjacent_resource"])
        self.assertEqual("LAN1", images["added"]["adjacent_resource"])
        self.assertEqual(images["removed"]["section_names"], images["added"]["section_names"])
        self.assertIn(".dynsym", images["added"]["section_names"])
        self.assertNotIn(".symtab", images["added"]["section_names"])
        self.assertFalse(report["commands_verified"])
        self.assertEqual(["REMOVED"], report["command_interface"]["phone_remote_sections"])
        self.assertFalse(report["command_interface"]["replacement_documented"])
        self.assertEqual([], report["command_interface"]["replacement_sections"])
        self.assertGreater(report["command_interface"]["transport_counts"]["transport.ftp_file_drop"], 0)
        self.assertGreater(report["command_interface"]["transport_counts"]["transport.airplay_audio"], 0)
        self.assertNotIn("transport.local_settings", report["command_interface"]["transport_counts"])
        docs = {row["name"]: row["status"] for row in report["documentation"]}
        self.assertEqual("unchanged", docs["config.md"])
        self.assertEqual("unchanged", docs["translating.md"])
        self.assertEqual("changed", docs["changelog.txt"])
        self.assertEqual(dict(added=0, removed=0, shared=0), report["language_delta"]["interface_key_counts"]["remote"])
        self.assertEqual(dict(added=0, removed=0, shared=4), report["language_delta"]["interface_key_counts"]["phone"])
        old_loader = self._loader_bytes(before)
        new_loader = self._loader_bytes(after)
        for token in (b"Active-Remote", b"RTSP", b"HTTP/1.1", b"Content-Type"):
            self.assertGreater(old_loader.count(token), 0)
            self.assertEqual(old_loader.count(token), new_loader.count(token))
        for token in (b"phone remote", b"Phone remote", b"2121", b"FTP"):
            self.assertEqual(0, old_loader.count(token))
            self.assertEqual(0, new_loader.count(token))
        self.assertNotIn("command.replacement_interface", {row["id"] for row in studio.candidate_profile(fresh)["capabilities"]})
        profile = studio.candidate_profile(fresh)
        self.assertEqual("none", profile["commandAdapter"])
        self.assertFalse(profile["reviewed"])
        self.assertTrue(all(row["status"] in {"review_required", "unsupported"} for row in profile["capabilities"]))

    def _ipl(self, label=b"Group", place=b"Place"):
        groups, rows, links = 1, 1, 0
        group_offset, row_offset, link_offset = 64, 96, 160
        size = link_offset
        header = b"LHM1" + struct.pack("<12I", 1, size, 0, groups, group_offset, rows, row_offset, 64, links, link_offset, 0, 0)
        header = header.ljust(64, b"\0")
        group = struct.pack("<II24s", 0, 1, label)
        row = b"\0" * 32 + place + b"\0"
        row = row.ljust(64, b"\0")
        return header + group + row

    def test_ipl_extension_is_structural_and_omits_labels(self):
        payload = elf()
        payload += b"\0" * ((16 - len(payload) % 16) % 16) + self._ipl()
        report = studio._loader_report(payload)
        extension = report["extensions"]
        self.assertEqual(["ipl"], [row["id"] for row in extension])
        self.assertEqual("structural", extension[0]["status"])
        self.assertEqual("unsupported", extension[0]["command_mapping"])
        validation = extension[0]["validation"]
        self.assertEqual(dict(groups=1, rows=1, links=0, distinct_records=1, duplicate_records=0,
                              within_group_duplicates=0, first_group_cross_listings=0, cross_listed_records=0,
                              first_group_partner_groups=0, zero_words_2_to_5=1),
                         {key: validation[key] for key in ("groups", "rows", "links", "distinct_records",
                                                           "duplicate_records", "within_group_duplicates",
                                                           "first_group_cross_listings", "cross_listed_records",
                                                           "first_group_partner_groups", "zero_words_2_to_5")})
        self.assertEqual([1], validation["group_counts"])
        self.assertFalse(validation["links_are_row_indexes"])
        self.assertFalse(validation["semantic_fields_decoded"])
        self.assertEqual([2, 3, 4, 5, 6, 7], validation["undecoded_prefix_words"])
        self.assertNotIn("coordinate", json.dumps(validation).lower())
        self.assertNotIn("Place", json.dumps(report))
        self.assertFalse(validation["fully_decoded"])
        profile = studio.candidate_profile(dict(kind="zip", language_sha256="ab" * 32, input_sha256="cd" * 32,
                                                language_feature_counts={}, changelog={}, loader=report))
        self.assertNotIn("ipl", {row["id"] for row in profile["resources"]})
        self.assertEqual("review_required", next(row["status"] for row in profile["capabilities"] if row["id"] == "catalog.ipl"))
        self.assertEqual("none", profile["commandAdapter"])
        ipl = next(row for row in profile["capabilities"] if row["id"] == "catalog.ipl")
        self.assertIn("1 distinct records", ipl["reason"])
        self.assertIn("0 exact duplicate rows", ipl["reason"])

    def _catalog(self, group_rows, links=()):
        groups = len(group_rows)
        row_count = sum(len(chunk) for _label, chunk in group_rows)
        group_offset = 64
        row_offset = group_offset + groups * 32
        link_offset = row_offset + row_count * 64
        size = link_offset + len(links) * 8
        header = b"LHM1" + struct.pack("<12I", 1, size, 0, groups, group_offset, row_count, row_offset, 64,
                                       len(links), link_offset, 0, 0)
        body = bytearray(header.ljust(64, b"\0"))
        cursor = 0
        for label, chunk in group_rows:
            body += struct.pack("<II24s", cursor, len(chunk), label)
            cursor += len(chunk)
        for _label, chunk in group_rows:
            for place in chunk:
                row = bytearray(64)
                row[32:32 + len(place)] = place
                body += row
        for left, right in links:
            body += struct.pack("<II", left, right)
        return bytes(body)

    def test_ipl_counts_cross_listings_without_decoding_links(self):
        shared = self._catalog([(b"First", [b"Same", b"Only"]), (b"Second", [b"Same"])])
        validation = studio._ipl_catalog(shared)
        self.assertEqual([2, 1], validation["group_counts"])
        self.assertEqual(dict(rows=3, distinct_records=2, duplicate_records=1, within_group_duplicates=0,
                              first_group_cross_listings=1, cross_listed_records=1, first_group_partner_groups=1),
                         {key: validation[key] for key in ("rows", "distinct_records", "duplicate_records",
                                                           "within_group_duplicates", "first_group_cross_listings",
                                                           "cross_listed_records", "first_group_partner_groups")})
        self.assertNotIn("Same", json.dumps(validation))
        repeated = studio._ipl_catalog(self._catalog([(b"First", [b"Twin", b"Twin"])]))
        self.assertEqual(1, repeated["within_group_duplicates"])
        self.assertEqual(0, repeated["first_group_cross_listings"])
        later = studio._ipl_catalog(self._catalog([
            (b"First", [b"Lone"]), (b"Second", [b"Copy"]), (b"Third", [b"Copy"])]))
        self.assertEqual(0, later["first_group_cross_listings"])
        self.assertEqual(0, later["first_group_partner_groups"])
        self.assertEqual(1, later["cross_listed_records"])
        indexed = studio._ipl_catalog(self._catalog([(b"First", [b"Only"])], links=[(0, 0)]))
        self.assertTrue(indexed["links_are_row_indexes"])
        self.assertTrue(indexed["links_are_group_indexes"])
        self.assertEqual([1, 1], indexed["link_identity_matches"])
        opaque = studio._ipl_catalog(self._catalog([(b"First", [b"Only"])], links=[(5, 6)]))
        self.assertFalse(opaque["links_are_row_indexes"])
        self.assertFalse(opaque["links_are_group_indexes"])
        self.assertEqual([0, 0], opaque["link_identity_matches"])
        self.assertFalse(opaque["fully_decoded"])

    def test_malformed_ipl_and_unknown_family_do_not_become_commands(self):
        broken = bytearray(self._ipl())
        struct.pack_into("<I", broken, 64, 9)
        padded = elf()
        padded += b"\0" * ((16 - len(padded) % 16) % 16)
        rejected = studio.discover_extensions(padded + bytes(broken), studio.discover_resources(padded)[0])
        self.assertEqual("rejected", rejected[0]["status"])
        self.assertNotIn("Place", json.dumps(rejected))
        unknown = padded + b"LNX1" + struct.pack("<2I", 1, 64) + b"\0" * 52
        found = studio.discover_extensions(unknown, studio.discover_resources(padded)[0])
        self.assertEqual([("LNX1", "unparsed", "unsupported")],
                         [(row["format"], row["status"], row["command_mapping"]) for row in found])

    def test_committed_v06_candidate_is_inactive_and_reuses_v05_bytes(self):
        profile = json.loads((ROOT / "compatibility/candidates/leonida-v0.6.unreviewed.json").read_text(encoding="utf-8"))
        bundled = json.loads((ROOT / "android/protocol/src/main/resources/compatibility/profiles.json").read_text(encoding="utf-8"))
        previous = next(row for row in bundled if row["release"] == "v0.5b")
        self.assertFalse(profile["reviewed"])
        self.assertEqual("none", profile["commandAdapter"])
        self.assertEqual("v0.6", profile["release"])
        self.assertEqual("1.9", profile["loaderVersion"])
        self.assertEqual(15808504, profile["loaderSize"])
        self.assertLess(profile["loaderSize"], 16 * 1024 * 1024)
        self.assertNotEqual(previous["loaderSha256"], profile["loaderSha256"])
        self.assertEqual({"animations", "data", "objects"}, {row["id"] for row in profile["resources"]})
        for resource in profile["resources"]:
            known = next(row for row in previous["resources"] if row["id"] == resource["id"])
            self.assertEqual(known["sha256"], resource["sha256"])
            self.assertEqual(known["size"], resource["size"])
            self.assertNotEqual(known["offset"], resource["offset"])
        self.assertTrue(all(row["status"] in {"review_required", "unsupported"} for row in profile["capabilities"]))
        self.assertTrue(all(row["status"] in {"unsupported", "review_required"}
                            for row in profile["capabilities"] if row["id"].startswith("command.")))
        self.assertNotIn(profile["loaderSha256"], {row["loaderSha256"] for row in bundled})
        ipl = next(row for row in profile["capabilities"] if row["id"] == "catalog.ipl")
        self.assertIn("1729", ipl["reason"])
        self.assertIn("1689", ipl["reason"])
        self.assertIn("40 exact duplicate rows", ipl["reason"])
        self.assertNotIn("Street", json.dumps(profile))

    def test_future_loader_over_schema_limit_has_no_candidate(self):
        report = studio.analyze(self.archive())
        report["loader"]["size"] = 16 * 1024 * 1024 + 1
        with self.assertRaisesRegex(ValueError, "schema size"):
            studio.candidate_profile(report)

    def test_optional_v06_matches_v05_catalogs_without_commands(self):
        import os
        directory = os.environ.get("LEONIDA_RESOURCES")
        if not directory:
            self.skipTest("Set LEONIDA_RESOURCES for private original-file checks")
        root = Path(directory)
        fresh = studio.analyze(root / "LeonidaMenu_v0.6.zip")
        compared = studio.compare(studio.analyze(root / "LeonidaMenu_v0.5b.zip", _private=True),
                                  studio.analyze(root / "LeonidaMenu_v0.6.zip", _private=True))
        text = json.dumps(compared) + json.dumps(fresh)
        self.assertNotIn("Street Trash", text)
        self.assertNotIn("Showcase", text)
        self.assertFalse(fresh["validation"]["commands_verified"])
        self.assertFalse(fresh["command_interface"]["replacement_documented"])
        self.assertEqual(["v0.6"], fresh["loader"]["release_versions"])
        self.assertEqual(["1.9"], fresh["loader"]["loader_versions"])
        self.assertEqual(15808504, fresh["loader"]["size"])
        self.assertLessEqual(fresh["loader"]["size"], 16 * 1024 * 1024)
        profiles = json.loads((ROOT / "android/protocol/src/main/resources/compatibility/profiles.json").read_text())
        older = next(row for row in profiles if row["release"] == "v0.5b")
        for resource in fresh["loader"]["resources"]:
            known = next(row for row in older["resources"] if row["id"] == resource["id"])
            self.assertEqual(known["sha256"], resource["sha256"])
            self.assertNotEqual(known["offset"], resource["offset"])
        self.assertTrue(all(row["status"] == "unchanged" for row in compared["resources"]))
        extension = fresh["loader"]["extensions"]
        self.assertEqual([("LHM1", "structural", "unsupported")],
                         [(row["format"], row["status"], row["command_mapping"]) for row in extension])
        validation = extension[0]["validation"]
        self.assertEqual(dict(groups=11, rows=1729, links=2526, distinct_records=1689, duplicate_records=40,
                              within_group_duplicates=0, first_group_cross_listings=40, cross_listed_records=40,
                              first_group_partner_groups=6, distinct_identity_words=3378, zero_words_2_to_5=120),
                         {key: validation[key] for key in ("groups", "rows", "links", "distinct_records",
                                                           "duplicate_records", "within_group_duplicates",
                                                           "first_group_cross_listings", "cross_listed_records",
                                                           "first_group_partner_groups", "distinct_identity_words",
                                                           "zero_words_2_to_5")})
        self.assertEqual([40, 51, 13, 274, 110, 19, 53, 407, 428, 261, 73], validation["group_counts"])
        self.assertFalse(validation["links_are_row_indexes"])
        self.assertFalse(validation["links_are_group_indexes"])
        self.assertEqual([1793, 1793], validation["link_identity_matches"])
        self.assertFalse(validation["semantic_fields_decoded"])
        self.assertEqual([2, 3, 4, 5, 6, 7], validation["undecoded_prefix_words"])
        self.assertEqual(validation["distinct_records"], validation["prefix_word_unique_counts"][0])
        self.assertEqual(validation["distinct_records"], validation["prefix_word_unique_counts"][1])
        self.assertGreaterEqual(min(validation["prefix_word_zero_counts"][2:6]), validation["zero_words_2_to_5"])
        self.assertGreaterEqual(validation["label_length_min"], 1)
        self.assertLessEqual(validation["label_length_max"], 31)
        self.assertNotIn("coordinate", json.dumps(validation).lower())
        self.assertFalse(validation["fully_decoded"])
        from itertools import combinations
        counts = validation["group_counts"]
        self.assertFalse(any(sum(combo) == 1692
                             for width in range(1, len(counts) + 1)
                             for combo in combinations(counts, width)))
        self.assertNotEqual(1692, validation["distinct_records"])
        profile = studio.candidate_profile(fresh)
        generated = next(row for row in profile["capabilities"] if row["id"] == "catalog.ipl")
        self.assertEqual("review_required", generated["status"])
        self.assertIn("1689 distinct records", generated["reason"])
        self.assertIn("40 exact duplicate rows", generated["reason"])
        self.assertFalse(profile["reviewed"])
        self.assertEqual("none", profile["commandAdapter"])
        self.assertEqual({"animations", "data", "objects"}, {row["id"] for row in profile["resources"]})
        self.assertTrue(all(not row["id"].startswith("command.") or row["status"] in {"unsupported", "review_required"}
                            for row in profile["capabilities"]))
        docs = {row["name"]: row["status"] for row in compared["documentation"]}
        self.assertEqual("added", docs["xml_community.md"])
        self.assertEqual("added", docs["webserver/readme.txt"])

    def test_repeated_parses_reuse_archives_resources_and_tables(self):
        studio.analysis_cache_clear()
        raw = data_tables(2)
        studio._data(raw)
        studio._data(raw)
        self.assertEqual(dict(table_parses=2, table_hits=2),
                         {key: studio.analysis_stats()[key] for key in ("table_parses", "table_hits")})
        studio.discover_resources(elf())
        studio.discover_resources(elf())
        self.assertEqual(3, studio.analysis_stats()["resource_parses"])
        self.assertEqual(3, studio.analysis_stats()["resource_hits"])
        path = self.archive()
        studio.analyze(path)
        studio.analyze(path)
        self.assertEqual(1, studio.analysis_stats()["archive_parses"])
        self.assertEqual(1, studio.analysis_stats()["archive_hits"])

    def test_pipeline_reports_reusable_catalogs_changed_paths_and_blocked_commands(self):
        studio.analysis_cache_clear()
        loader = elf() + b"\0/data/leonida/config/config.json\0"
        subject = self.archive({"loader.elf": loader, "language.json": b"{}",
                                "CONFIG.md": b"Keep /data/leonida/xml/outfits\n"}, name="subject.zip")
        baseline = self.archive({"loader.elf": loader, "language.json": b"{}",
                                 "CONFIG.md": b"Keep /data/leonida/player\n"}, name="LeonidaMenu_v9.9b.zip")
        private = studio.analyze(subject, _private=True)
        profile = dict(schemaVersion=1, id="leonida-v9.9b", release="v9.9b", reviewed=True, commandAdapter="none",
                       loaderSha256=private["loader"]["sha256"], loaderSize=private["loader"]["size"],
                       loaderVersion="2.1", archiveSha256=studio.sha256(baseline.read_bytes()),
                       resources=[{key: row[key] for key in ("id", "format", "offset", "size", "sha256")}
                                  for row in private["loader"]["resources"]])
        changed = copy.deepcopy(profile)
        changed.update(id="leonida-v8.0", release="v8.0", loaderSha256="ab" * 32, archiveSha256="cd" * 32)
        changed["resources"] = [dict(row, sha256="ef" * 32) if row["id"] == "objects" else dict(row)
                                for row in changed["resources"]]
        profiles = self.root / "profiles.json"
        profiles.write_text(json.dumps([profile, changed]), encoding="utf-8")
        report = studio.release_pipeline(subject, originals=self.root, profiles=profiles)
        text = json.dumps(report)
        self.assertNotIn("clip", text)
        self.assertNotIn("prop", text)
        self.assertFalse(report["commands_verified"])
        self.assertFalse(report["candidate"]["reviewed"])
        self.assertEqual("none", report["candidate"]["commandAdapter"])
        self.assertTrue(all(row["status"] in {"review_required", "unsupported"} for row in report["candidate"]["capabilities"]))
        current = next(row for row in report["baselines"] if row["release"] == "v9.9b")
        previous = next(row for row in report["baselines"] if row["release"] == "v8.0")
        self.assertEqual("original_archive", current["evidence"])
        self.assertEqual({"animations", "data", "objects"}, {row["id"] for row in current["reusable_catalogs"]})
        self.assertTrue(all(row["command_reuse"] == "forbidden" for row in current["reusable_catalogs"]))
        self.assertEqual({"objects"}, {row["id"] for row in previous["changed_catalogs"]})
        self.assertEqual("reviewed_profile", previous["evidence"])
        paths = {row["path"]: row["status"] for row in current["configuration_paths"]}
        self.assertEqual("added", paths["/data/leonida/xml/outfits"])
        self.assertEqual("removed", paths["/data/leonida/player"])
        self.assertEqual("unchanged", paths["/data/leonida/config/config.json"])
        blocked = next(row for row in report["regression_tests"] if row["id"] == "command.direct")
        self.assertEqual("blocked", blocked["status"])
        self.assertTrue(any(row["id"] == "config.v9.9b" and row["status"] == "review" for row in report["regression_tests"]))
        self.assertTrue(any(row["status"] == "ready" and row["id"].startswith("reuse.v9.9b.") for row in report["regression_tests"]))
        parses = studio.analysis_stats()["archive_parses"]
        again = studio.release_pipeline(subject, originals=self.root, profiles=profiles)
        self.assertEqual(parses, studio.analysis_stats()["archive_parses"])
        self.assertGreater(studio.analysis_stats()["archive_hits"], 0)
        self.assertEqual(again["candidate"]["loaderSha256"], report["candidate"]["loaderSha256"])
        output, candidate = self.root / "pipeline.json", self.root / "candidate.json"
        self.assertEqual(0, studio.main(["pipeline", str(subject), "--profiles", str(profiles),
                                         "--output", str(output), "--candidate", str(candidate)]))
        self.assertFalse(json.loads(candidate.read_text(encoding="utf-8"))["reviewed"])
        self.assertEqual("release_analysis", json.loads(output.read_text(encoding="utf-8"))["kind"])

    def test_optional_pipeline_reuses_real_catalogs_once(self):
        import os
        directory = os.environ.get("LEONIDA_RESOURCES")
        if not directory:
            self.skipTest("Set LEONIDA_RESOURCES for private original-file checks")
        studio.analysis_cache_clear()
        subject = Path(directory) / "LeonidaMenu_v0.6.zip"
        report = studio.release_pipeline(subject, originals=Path(directory))
        stats = studio.analysis_stats()
        self.assertLessEqual(stats["archive_parses"], 3)
        self.assertGreater(stats["resource_hits"], 0)
        current = next(row for row in report["baselines"] if row["release"] == "v0.5b")
        self.assertEqual("original_archive", current["evidence"])
        self.assertEqual({"animations", "data", "objects"}, {row["id"] for row in current["reusable_catalogs"]})
        self.assertEqual([], current["changed_catalogs"])
        self.assertTrue(all(row["command_reuse"] == "forbidden" for row in current["reusable_catalogs"]))
        older = next(row for row in report["baselines"] if row["release"] == "v0.4b1")
        self.assertEqual({"animations", "objects"}, {row["id"] for row in older["reusable_catalogs"]})
        self.assertEqual({"data"}, {row["id"] for row in older["changed_catalogs"]})
        self.assertTrue(any(row["format"] == "LHM1" and row["command_mapping"] == "unsupported"
                            and row["semantic_fields_decoded"] is False for row in report["new_structures"]))
        self.assertFalse(report["candidate"]["reviewed"])
        self.assertEqual("none", report["candidate"]["commandAdapter"])
        self.assertTrue(all(row["path"].startswith("/data/leonida") and ".." not in row["path"]
                            for row in current["configuration_paths"]))
        text = json.dumps(report)
        self.assertNotIn("Showcase", text)
        self.assertNotIn("Street", text)
        parses = stats["archive_parses"]
        studio.release_pipeline(subject, originals=Path(directory))
        self.assertEqual(parses, studio.analysis_stats()["archive_parses"])


if __name__ == "__main__":
    unittest.main()
