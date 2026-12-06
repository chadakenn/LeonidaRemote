"""Reproduce the first v0.6 operation review offline; never connect to a console."""
from __future__ import annotations

import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import struct
import sys
import zipfile

LOADER_HASH = "c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0"
MENU_HASH = "3c08933dc6c2945386f8c0bc01f639c0fb9bea43d670e6ebad1486fc06fb1e76"
MENU_OFFSET, MENU_SIZE = 0x4FE5D0, 0x11B718
FIELD, ROW, LABEL = 0x14E9E4, 0xCD830, 0xE2052


def require(condition, message):
    if not condition:
        raise ValueError(message)


def verify(archive: Path, source: Path) -> dict:
    from capstone import Cs, CS_ARCH_X86, CS_MODE_64, CS_AC_READ, CS_AC_WRITE
    from capstone.x86 import X86_OP_MEM, X86_OP_IMM, X86_REG_RIP
    from elftools.elf.elffile import ELFFile

    with zipfile.ZipFile(archive) as z:
        entries = [e for e in z.infolist() if e.filename.endswith(".elf")]
        require(len(entries) == 1 and entries[0].file_size == 15808504, "Expected exact bounded v0.6 loader")
        with z.open(entries[0]) as stream:
            loader = stream.read(15808505)
    digest = lambda data: hashlib.sha256(data).hexdigest()
    require(digest(loader) == LOADER_HASH, "Original v0.6 loader fingerprint mismatch")
    menu = loader[MENU_OFFSET:MENU_OFFSET + MENU_SIZE]
    require(digest(menu) == MENU_HASH, "Embedded menu fingerprint mismatch")
    elf = ELFFile(io.BytesIO(menu))
    require(elf.elfclass == 64 and elf.little_endian and elf.header["e_machine"] == "EM_X86_64", "Unexpected architecture")

    def raw(rva, size, executable=False):
        segments = [s for s in elf.iter_segments() if s["p_type"] == "PT_LOAD" and
                    s["p_vaddr"] <= rva and rva + size <= s["p_vaddr"] + s["p_filesz"] and
                    (not executable or s["p_flags"] & 5 == 5)]
        require(len(segments) == 1, "Window outside expected file-backed segment")
        segment = segments[0]
        start = segment["p_offset"] + rva - segment["p_vaddr"]
        return menu[start:start + size]

    relocations, cursor = set(), 0
    for value, in struct.iter_unpack("<Q", elf.get_section_by_name(".relr.dyn").data()):
        if not value & 1:
            relocations.add(value)
            cursor = value + 8
        else:
            relocations.update(cursor + i * 8 for i in range(63) if value >> (i + 1) & 1)
            cursor += 63 * 8
    require(re.search(r'TRACKED = 0x14e9cc', source.read_text()), "Compiled tracked state changed")
    require(re.search(r'TICK = 0x11a388', source.read_text()), "Compiled script tick changed")
    require('listOf(0x128730, 0x128734, 0x11a360)' in source.read_text(), "Compiled guards changed")
    decoder = Cs(CS_ARCH_X86, CS_MODE_64)
    decoder.detail = True
    windows = []
    source_text = source.read_text(encoding="utf-8")
    require(re.search(r'"Player",\s*0x14e9e4,\s*0xcd830,\s*0xe2052', source_text), "Compiled setting changed")
    for address, size, expected in re.findall(r'CodeWindow\((0x[0-9a-f]+),\s*(\d+),\s*"([0-9a-f]{64})"\)', source_text):
        rva, size = int(address, 16), int(size)
        data = raw(rva, size, executable=True)
        require(digest(data) == expected, "Compiled code fingerprint mismatch")
        require(not any(rva < at + 8 and at < rva + size for at in relocations), "Runtime code window intersects relocation")
        instructions = list(decoder.disasm(data, rva))
        require(sum(i.size for i in instructions) == size, "Incomplete instruction window")
        windows.append(dict(rva=rva, size=size, sha256=expected))
    require({w["rva"] for w in windows} == {0x50, 0x97D4, 0x9A16D, 0x9A0DF, 0x5C160, 0x5B9CF, 0x95B0, 0x5C54F}, "Missing reviewed consumers or wrappers")
    require(struct.unpack("<QQQII", raw(ROW, 32)) == (2, LABEL, FIELD, 0, 0), "Boolean descriptor mismatch")
    require({ROW + 8, ROW + 16} <= relocations, "Descriptor pointer relocation missing")
    text = elf.get_section_by_name(".text")
    decoder.skipdata = True
    references = []
    native_constant_found = False
    decoded = {}
    for instruction in decoder.disasm(text.data(), text["sh_addr"]):
        if not instruction.id:
            continue
        decoded[instruction.address] = instruction
        if 0x97D4 <= instruction.address < 0x9A00:
            native_constant_found |= any(op.type == X86_OP_IMM and op.imm == 0x6C3ED40 for op in instruction.operands)
        for op in instruction.operands:
            if op.type == X86_OP_MEM and op.mem.base == X86_REG_RIP and instruction.address + instruction.size + op.mem.disp == FIELD:
                require(op.size == 4 and op.access == CS_AC_READ, "Unexpected direct field access")
                references.append(instruction.address)
    require(references == [0x97D4, 0x3E798, 0x9A176] and native_constant_found, "Consumer dataflow changed")

    def mem(address):
        instruction = decoded[address]
        operand = next(op for op in instruction.operands if op.type == X86_OP_MEM and op.mem.base == X86_REG_RIP)
        return instruction.address + instruction.size + operand.mem.disp, operand

    def immediate(address, expected):
        instruction = decoded[address]
        require(any(op.type == X86_OP_IMM and (op.imm & 0xFFFFFFFF) == (expected & 0xFFFFFFFF) for op in instruction.operands),
                "Contract immediate changed at %#x" % address)

    def reads(address, target):
        got, operand = mem(address)
        require(got == target and operand.size == 4 and operand.access & CS_AC_READ, "Contract read changed at %#x" % address)

    def writes(address, target, value=None):
        got, operand = mem(address)
        require(got == target and operand.size == 4 and operand.access & CS_AC_WRITE, "Contract write changed at %#x" % address)
        if value is not None:
            immediate(address, value)

    reads(0x5800, 0x118FE0)
    immediate(0x581D, 0x146)
    require(mem(0x5829)[0] == 0xF1E30, "Vehicle table base changed")
    require(decoded[0x5830].mnemonic == "shl", "Vehicle row stride changed")
    writes(0x5857, 0x118FE0, 0xFFFFFFFF)
    reads(0x27C0D, 0x128978)
    reads(0x27C14, 0x1288E8)
    writes(0x27CE2, 0x128978, 0)
    immediate(0x27EA9, 0x67F)
    require(mem(0x27EB7)[0] == 0xEA750 and decoded[0x27EBE].mnemonic == "imul", "Character table contract changed")
    immediate(0x27EBE, 0xC)
    reads(0x1D8EB, 0x128760)
    immediate(0x1D8F1, 0x47)
    reads(0x1D8FA, 0x118A08)
    immediate(0x1D8FA, 1)
    require(mem(0x1D94C)[0] == 0x118A2C, "Animation hash buffer changed")
    writes(0x1DA53, 0x1189F8)
    writes(0x1DA60, 0x118A08, 2)
    reads(0x1CC27, 0x15B5E8)
    writes(0x1CC37, 0x15B5E8, 0)
    immediate(0x1CD24, 0x1000)
    reads(0x1CD40, 0x118A08)
    immediate(0x1CD40, 2)
    require(mem(0x1CD56)[0] + 0x154 == 0x118A2C, "Playback hash slot changed")
    reads(0x26202, 0x1289C8)
    writes(0x262F8, 0x1289C8, 0)
    require(decoded[0x2641E].mnemonic == "mov" and "esi, ebx" in decoded[0x2641E].op_str, "Outfit hash handoff changed")
    reads(0x2651D, 0x128D60)
    writes(0x2656D, 0x128D60)
    require(decoded[0x26560].mnemonic == "xor", "Garment clear changed")
    require(decoded[0x26945].mnemonic == "mov" and "esi, r15d" in decoded[0x26945].op_str, "Garment hash handoff changed")
    reads(0x6AD0, 0x146B90)
    writes(0x6AE8, 0x146B90)
    require(decoded[0x6AE6].mnemonic == "xor", "Object request clear changed")
    reads(0x6B40, 0x128760)
    immediate(0x6B46, 0x48)
    immediate(0x70D8, 0x49)
    reads(0x7101, 0x1188D4)
    immediate(0xA0FAC, 0x100000)
    writes(0xAB95B, 0x146B90)

    research = Path(__file__).resolve().parents[1] / "android/protocol/src/main/kotlin/dev/leonidaremote/research"
    entities = (research / "V06Entities.kt").read_text(encoding="utf-8")
    wardrobe = (research / "V06WardrobeAnimation.kt").read_text(encoding="utf-8")
    commands = (research / "V06ModCommands.kt").read_text(encoding="utf-8")
    require("const val HASHES = 0x118a2c" in wardrobe, "Compiled clip-hash buffer changed")
    require("internal fun v06TeleportWordAllowed(offset: Int, value: Int): Boolean = false" in commands,
            "Teleport writes must stay rejected")
    require(all(token in entities for token in ("value in 0..1663", "value in 0..326", "value in 0x100000..0x100322")),
            "Compiled entity bounds changed")
    catalog_windows = []
    for extra in (entities, wardrobe):
        for address, size, expected in re.findall(r'CodeWindow\((0x[0-9a-f]+),\s*(\d+),\s*"([0-9a-f]{64})"\)', extra):
            rva, size = int(address, 16), int(size)
            executable = any(s["p_type"] == "PT_LOAD" and s["p_flags"] & 5 == 5 and
                              s["p_vaddr"] <= rva and rva + size <= s["p_vaddr"] + s["p_filesz"]
                              for s in elf.iter_segments())
            data = raw(rva, size, executable=executable)
            require(digest(data) == expected, "Catalog fingerprint mismatch at %#x" % rva)
            if executable:
                require(not any(rva < at + 8 and at < rva + size for at in relocations),
                        "Catalog code window intersects relocation at %#x" % rva)
            catalog_windows.append(dict(rva=rva, size=size, sha256=expected))
    require({0x27C0D, 0x57F4, 0x6AB2, 0x2617F, 0x2651D, 0x1CC27, 0x1D8EB} <= {row["rva"] for row in catalog_windows},
            "Required catalog consumer window missing")
    return dict(schemaVersion=1, loaderSha256=LOADER_HASH, embeddedMenuSha256=MENU_HASH,
                feature="command.player.no_ragdoll", evidence="offline original binary and compiled adapter validation",
                codeWindows=windows, descriptorRelocationsVerified=True, directReadReferences=references,
                runtimeChecks=dict(desiredField=FIELD, trackedByte=0x14E9CC, scriptTick=0x11A388,
                                   zeroGuards=[0x128730, 0x128734, 0x11A360],
                                   singleWrite=True, automaticRetries=False),
                catalogContracts=dict(codeWindows=len(catalog_windows), hashBuffer=0x118A2C,
                                      modelTrigger=2, modelOrdinals="0..1663", vehicleOrdinals="0..326",
                                      vehicleIdle=-1, objectRequestBase=0x100000, animationPage=71,
                                      animationPlayBase=0x1000, teleportWrites=False),
                physicalGameplayValidated=False,
                limitations=["No console connection or execution", "Indirect menu/config writes require stale-state checks",
                             "Native effects still require physical PS5 testing",
                             "Original online guard does not establish absence of a ViceOnline private session; explicit user declaration required"],
                enabledExperimental=["command.player.no_ragdoll", "command.model", "command.wardrobe",
                                     "command.vehicle_spawn", "command.object", "command.animation"],
                blocked={
                    "teleports": "Saved-place and waypoint fields were not closed into one bounded apply contract",
                    "weaponCustomization": "Weapon rows are menu actions; v0.5 descriptors are not a v0.6 mailbox",
                    "vehicleCustomization": "Part catalogs are browsable and have no verified install mailbox",
                    "otherSettings": "Health, breath, wanted, vehicle god, visual damage, and fuel consumers lack an isolated tracked-byte acknowledgement"
                })


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--source", type=Path, default=Path(__file__).resolve().parents[1] /
                        "android/protocol/src/main/kotlin/dev/leonidaremote/research/V06Settings.kt")
    parser.add_argument("--analysis-python", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.analysis_python:
        sys.path.insert(0, str(args.analysis_python.resolve()))
    report = verify(args.archive, args.source)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print("Verified original v0.6 no-ragdoll metadata and code windows; physical gameplay remains untested.")


if __name__ == "__main__":
    main()
