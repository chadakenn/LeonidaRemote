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


if __name__ == "__main__":
    unittest.main()
