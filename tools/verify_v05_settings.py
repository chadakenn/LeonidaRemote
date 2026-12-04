"""Recheck reviewed setting metadata against both local originals; emit no original bytes."""
from __future__ import annotations

import argparse
import hashlib
import io
import json
from pathlib import Path
import struct
import sys

try:
    from . import compare_commands as commands
except ImportError:
    import compare_commands as commands

OPERATIONS = {
    "command.player.infinite_health": 0x6c554a0,
    "command.player.no_ragdoll": 0x6c3ed40,
    "command.player.infinite_breath": 0x6c534c0,
    "command.player.never_wanted": 0x6bbbb20,
    "command.vehicle.god_mode": 0x6b63a70,
    "command.vehicle.no_visual_damage": 0x6b50df0,
    "command.vehicle.infinite_fuel": 0x6d9a840,
}


def verify(before: Path, after: Path, report: dict) -> dict:
    from capstone.x86 import X86_OP_IMM, X86_OP_MEM, X86_REG_RIP
    from elftools.elf.elffile import ELFFile
    require = commands.require
    old, new = commands._menu(before), commands._menu(after)
    require(old["loaderSha256"] == next(iter(commands.ORIGINALS)), "Expected v0.4b1 baseline")
    require(new["loaderSha256"] == report["loaderSha256"], "Unexpected v0.5b fingerprint")
    require(new["menuSha256"] == report["embeddedMenuSha256"], "Embedded menu changed")
    loader, _ = commands._loader(after)
    elf = ELFFile(io.BytesIO(loader[commands.ORIGINALS[new["loaderSha256"]]:]))
    relocations, cursor = set(), 0
    for value, in struct.iter_unpack("<Q", elf.get_section_by_name(".relr.dyn").data()):
        if not value & 1:
            relocations.add(value)
            cursor = value + 8
        else:
            relocations.update(cursor + i * 8 for i in range(63) if value >> (i + 1) & 1)
            cursor += 63 * 8

    def instructions(menu, first, size):
        require(first in menu["positions"] and first + size in menu["positions"], "Unaligned code window")
        return [i for i in menu["instructions"] if first <= i.address < first + size]

    def references(rows, target):
        return [(i, op) for i in rows if i.id for op in i.operands
                if op.type == X86_OP_MEM and op.mem.base == X86_REG_RIP and i.address + i.size + op.mem.disp == target]

    def window(first, size, digest):
        raw = new["window"](first, size)
        require(hashlib.sha256(raw).hexdigest() == digest, "Changed code window")
        require(not any(first < address + 8 and address < first + size for address in relocations), "Relocated runtime code window")
        return instructions(new, first, size)

    guard = report["guard"]
    root = window(guard["rootRva"], guard["size"], guard["sha256"])
    for key in ("tick", "blocked", "menuOpen", "blockedFlags"):
        require(bool(references(root, guard[key])), "Guard field not referenced by pinned script entry")
    require(guard["tick"] == 0x9fcf8 and [guard[k] for k in ("blocked", "menuOpen", "blockedFlags")] ==
            [0xa2080, 0xa2084, 0xa20c0], "Unreviewed guard layout")
    require({row["feature"] for row in report["settings"]} == OPERATIONS.keys() and len(report["settings"]) == 7,
            "Unexpected setting coverage")
    for row in report["settings"]:
        consumer = row["consumer"]
        decoded = window(consumer["rva"], consumer["size"], consumer["sha256"])
        refs = references(decoded, row["newField"])
        require(any(op.size == 4 and op.access & 1 for _, op in refs), "No four-byte setting consumer")
        prior = instructions(old, row["oldConsumer"], old["instructions"][old["positions"][row["oldConsumer"]]].size)
        require(any(op.size == 4 and op.access & 1 for _, op in references(prior, row["oldField"])), "Baseline consumer mismatch")
        descriptor = struct.unpack("<QQQII", new["window"](row["descriptor"], 32))
        require(descriptor == (2, row["labelRva"], row["newField"], 0, 0), "Changed boolean descriptor")
        require({row["descriptor"] + 8, row["descriptor"] + 16} <= relocations, "Missing relocated descriptor pointers")
        operation = OPERATIONS[row["feature"]]
        for rows in (decoded, [i for i in old["instructions"] if row["oldConsumer"] - 16 <= i.address < row["oldConsumer"] + 500]):
            require(any(op.type == X86_OP_IMM and op.imm == operation for i in rows if i.id for op in i.operands),
                    "Native operation literal no longer matches reviewed baseline")
    return dict(settings=7, exactOriginals=True, descriptors=True, consumers=True, guardReferences=True,
                runtimeWindowsUnrelocated=True, physicalGameplayValidated=False)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    parser.add_argument("--report", type=Path, default=Path("compatibility/v05-basic-settings-review.json"))
    parser.add_argument("--analysis-python", type=Path)
    args = parser.parse_args()
    if args.analysis_python:
        sys.path.insert(0, str(args.analysis_python.resolve()))
    print(json.dumps(verify(args.before, args.after, json.loads(args.report.read_text()))))


if __name__ == "__main__":
    main()
