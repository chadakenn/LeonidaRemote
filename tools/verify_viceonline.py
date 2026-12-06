"""Offline reproduction of the exact v0.6 ONL1 mailbox identity.

No console I/O, original bytes, session endpoints or credentials are emitted.
Static evidence proves this artifact's contract, not physical PS5 execution.
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
from pathlib import Path
import struct
import zipfile

LOADER_SHA256 = "c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0"
MENU_SHA256 = "3c08933dc6c2945386f8c0bc01f639c0fb9bea43d670e6ebad1486fc06fb1e76"
MENU_OFFSET, MENU_SIZE = 0x4FE5D0, 0x11B718
WINDOWS = {
    "loader": (
        (0xD877, 32, "4d1c373df1bc30f3a3af1ace0dd09da523bfd98bb833ec806ee184000cc2ac25"),
        (0x11698, 77, "ee09724978685934666116451acdf7a4506a71b4e72c9b69a41e2a430c4559f6"),
        (0x1178E, 45, "4c96f96b282704af6e08ba79740453ba3fa0f499a65bd7e1d224a2d91271ea03"),
        (0x11843, 40, "2440b8f76edccfee8d855bf60c567bdacc189dbd5069f261092ac464e4be2873"),
        (0x118EA, 111, "6bf54668c5f5647e256a9c5e42475bd008b8cb9be29694c24edab032da44c488"),
        (0x31633, 80, "96bce789c1050794b87d93da96eb20f7c2481b919da6b447b9ee4034a573f1ca"),
    ),
    "menu": (
        (0x841DE, 37, "87c42086e4a12c11ebde12e7af86c066a49769c3e8827b51bf9e30489463525f"),
        (0x847A0, 247, "61d4cf3f0e849de3114157b3af09c774eb17ba3b038797d46e08d1f7d5b734b4"),
        (0x845CB, 158, "e36077351f6f0012f847dcd21943d28f2c342cdc41c560cd36bf83bc180e0962"),
    ),
}


def _require(value, message):
    if not value:
        raise ValueError(message)


def elf_window(data, address, size):
    _require(data[:6] == b"\x7fELF\x02\x01" and struct.unpack_from("<H", data, 18)[0] == 62,
             "Expected little-endian x86-64 ELF")
    phoff, = struct.unpack_from("<Q", data, 32)
    entsize, count = struct.unpack_from("<HH", data, 54)
    _require(entsize == 56 and 0 < count < 128 and phoff + count * entsize <= len(data),
             "Invalid ELF program headers")
    matches = []
    for index in range(count):
        kind, flags, offset, vaddr, _, filesz, _, _ = struct.unpack_from("<IIQQQQQQ", data, phoff + index * entsize)
        if kind == 1 and flags & 5 == 5 and vaddr <= address and address + size <= vaddr + filesz:
            start = offset + address - vaddr
            _require(start + size <= len(data), "Window outside file")
            matches.append(data[start:start + size])
    _require(len(matches) == 1, "Window outside unique executable mapping")
    return matches[0]


def relocation_ranges(data):
    """Conservative byte ranges changed by x86-64 RELA, REL and RELR tables.

    Unsupported relocation kinds fail closed. No relocation values or original
    bytes are emitted. RELR bitmap entries inherit their preceding base address.
    """
    _require(len(data) >= 64 and data[:6] == b"\x7fELF\x02\x01" and
             struct.unpack_from("<H", data, 18)[0] == 62, "Expected x86-64 ELF")
    shoff, = struct.unpack_from("<Q", data, 40)
    entry_size, count = struct.unpack_from("<HH", data, 58)
    _require(entry_size == 64 and 0 < count < 65536 and shoff + count * 64 <= len(data),
             "Invalid ELF section headers")
    ranges = []
    widths = {0: 0, 1: 8, 2: 4, 4: 4, 6: 8, 7: 8, 8: 8, 9: 4,
              10: 4, 11: 4, 12: 2, 13: 2, 14: 1, 15: 1, 16: 8, 17: 8, 18: 8,
              24: 8, 25: 8, 26: 4, 27: 8, 28: 8, 29: 8, 30: 8, 31: 8,
              32: 4, 33: 8, 34: 4, 36: 16, 37: 8, 38: 8, 41: 4, 42: 4}
    for index in range(count):
        section = struct.unpack_from("<IIQQQQIIQQ", data, shoff + index * 64)
        kind, offset, size, entsize = section[1], section[4], section[5], section[9]
        if kind not in (4, 9, 19):  # SHT_RELA, SHT_REL, SHT_RELR
            continue
        expected_size = {4: 24, 9: 16, 19: 8}[kind]
        _require(entsize == expected_size and size % entsize == 0 and offset + size <= len(data),
                 "Invalid ELF relocation table")
        cursor = None
        for at in range(offset, offset + size, entsize):
            target, = struct.unpack_from("<Q", data, at)
            if kind == 19:
                if target & 1:
                    _require(cursor is not None, "RELR bitmap has no base")
                    ranges.extend((cursor + bit * 8, cursor + bit * 8 + 8)
                                  for bit in range(63) if target >> (bit + 1) & 1)
                    cursor += 63 * 8
                else:
                    _require(target % 8 == 0, "Unaligned RELR relocation")
                    ranges.append((target, target + 8))
                    cursor = target + 8
            else:
                info, = struct.unpack_from("<Q", data, at + 8)
                relocation_type = info & 0xFFFFFFFF
                _require(relocation_type in widths, "Unsupported x86-64 relocation kind")
                width = widths[relocation_type]
                if width:
                    ranges.append((target, target + width))
    _require(all(0 <= start < end <= 2**64 for start, end in ranges), "Invalid relocation range")
    return ranges


def verify(archive):
    with zipfile.ZipFile(archive) as source:
        entries = [entry for entry in source.infolist() if entry.filename.endswith(".elf")]
        _require(len(entries) == 1 and entries[0].file_size == 15808504, "Unexpected original archive")
        loader = source.read(entries[0])
    _require(hashlib.sha256(loader).hexdigest() == LOADER_SHA256, "Original loader identity mismatch")
    menu = loader[MENU_OFFSET:MENU_OFFSET + MENU_SIZE]
    _require(hashlib.sha256(menu).hexdigest() == MENU_SHA256, "Embedded menu identity mismatch")
    checked = []
    for artifact, ranges in WINDOWS.items():
        data = loader if artifact == "loader" else menu
        relocations = relocation_ranges(data)
        for address, size, digest in ranges:
            _require(hashlib.sha256(elf_window(data, address, size)).hexdigest() == digest,
                     "Mailbox code window mismatch")
            _require(not any(start < address + size and address < end for start, end in relocations),
                     "Mailbox code fingerprint intersects a runtime relocation")
            checked.append(dict(artifact=artifact, rva=address, size=size, sha256=digest,
                                relocationFree=True))
    # Exact artifact-bound jump table: op1 name, op2 list, op3 create,
    # op4 authenticated join, op5 leave, op6 offline handling.
    from elftools.elf.elffile import ELFFile
    elf = ELFFile(io.BytesIO(loader))
    segment = next(s for s in elf.iter_segments() if s["p_type"] == "PT_LOAD" and
                   s["p_vaddr"] <= 0x4E4DD8 < s["p_vaddr"] + s["p_filesz"])
    start = segment["p_offset"] + 0x4E4DD8 - segment["p_vaddr"]
    jumps = [0x4E4DD8 + x for x in struct.unpack_from("<6i", loader, start)]
    _require(jumps == [0x11960, 0x1186D, 0x1186D, 0x1186D, 0x119C0, 0x119B0],
             "Original operation dispatch changed")
    return dict(schema=1, release="leonida-v0.6", loaderSha256=LOADER_SHA256,
                menuSha256=MENU_SHA256, windows=checked, operationDispatch=jumps,
                mailboxMagic="ONL1", mailboxVersion=1, maxPlayers=2,
                passwordBytes=16, nameBytes=23, requestPublish="odd staging then even publication",
                acknowledgement="matching even sequence and completed original result",
                physicalValidated=False, runtimeConsumerFingerprintRequired=True,
                limitations=["Static artifact evidence only", "No console or session service was contacted",
                             "Runtime loader consumer identity is separate from game menu identity",
                             "Console-side original menu actions can race an external writer"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--analysis-python", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.analysis_python:
        import sys
        sys.path.insert(0, str(args.analysis_python.resolve()))
    result = verify(args.archive)
    args.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print("Verified exact original ONL1 mailbox contract; physical execution remains unverified.")


if __name__ == "__main__":
    main()
