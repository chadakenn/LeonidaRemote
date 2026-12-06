import os
from pathlib import Path
import struct
import sys
import unittest

from tools.verify_viceonline import elf_window, relocation_ranges, verify


class ViceStaticReviewTests(unittest.TestCase):
    def relocation_elf(self, kind, entries, entry_size):
        data = bytearray(256 + len(entries))
        data[:6] = b"\x7fELF\x02\x01"
        struct.pack_into("<H", data, 18, 62)
        struct.pack_into("<Q", data, 40, 64)
        struct.pack_into("<HH", data, 58, 64, 1)
        struct.pack_into("<IIQQQQIIQQ", data, 64, 0, kind, 0, 0, 256, len(entries), 0, 0, 8, entry_size)
        data[256:] = entries
        return data

    def test_rela_and_rel_cover_full_changed_word(self):
        for kind, size, entries in ((4, 24, struct.pack("<QQq", 0x1000, 8, 0)),
                                    (9, 16, struct.pack("<QQ", 0x1000, 6))):
            self.assertEqual(relocation_ranges(self.relocation_elf(kind, entries, size)), [(0x1000, 0x1008)])

    def test_relr_expands_base_and_successive_bitmaps(self):
        entries = struct.pack("<QQQ", 0x1000, 1 | 2 | 8, 3)
        self.assertEqual(relocation_ranges(self.relocation_elf(19, entries, 8)),
                         [(0x1000, 0x1008), (0x1008, 0x1010), (0x1018, 0x1020), (0x1200, 0x1208)])

    def test_unknown_relocation_and_unanchored_bitmap_fail_closed(self):
        for kind, size, entries in ((4, 24, struct.pack("<QQq", 0x1000, 0xFFFFFFFF, 0)),
                                    (19, 8, struct.pack("<Q", 3))):
            with self.assertRaises(ValueError):
                relocation_ranges(self.relocation_elf(kind, entries, size))

    def test_elf_window_requires_bounded_executable_unique_mapping(self):
        data = bytearray(256)
        data[:6] = b"\x7fELF\x02\x01"
        struct.pack_into("<H", data, 18, 62)
        struct.pack_into("<Q", data, 32, 64)
        struct.pack_into("<HH", data, 54, 56, 1)
        struct.pack_into("<IIQQQQQQ", data, 64, 1, 5, 192, 0x1000, 0, 64, 64, 4096)
        self.assertEqual(elf_window(data, 0x1000, 16), bytes(16))
        for address, size in ((0xFFF, 16), (0x1040, 1), (0x1030, 17)):
            with self.assertRaises(ValueError):
                elf_window(data, address, size)
        struct.pack_into("<I", data, 68, 4)
        with self.assertRaises(ValueError):
            elf_window(data, 0x1000, 16)

    def test_exact_private_original_reproduces_contract(self):
        resources = os.environ.get("LEONIDA_RESOURCES")
        if not resources:
            self.skipTest("Set LEONIDA_RESOURCES for private original verification")
        modules = os.environ.get("LEONIDA_ANALYSIS_PYTHON")
        if modules:
            sys.path.insert(0, modules)
        report = verify(Path(resources) / "LeonidaMenu_v0.6.zip")
        self.assertEqual(len(report["windows"]), 9)
        self.assertTrue(all(window["relocationFree"] for window in report["windows"]))
        self.assertEqual(report["maxPlayers"], 2)
        self.assertFalse(report["physicalValidated"])
        self.assertTrue(report["runtimeConsumerFingerprintRequired"])


if __name__ == "__main__":
    unittest.main()
