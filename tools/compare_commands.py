"""Compare static command code windows locally; never infer executable command mappings."""
from __future__ import annotations

import argparse
from collections import defaultdict
import hashlib
import io
import json
from pathlib import Path
import re
import sys
import zipfile

ORIGINALS = {
    "dd965f19b3da7ae409fa0b73bcfbbe11d144b419355d14400f0da5efde3a88f7": 0x40ee0,
    "7e9e78eef279ffd912852583ba4f0bc6176b4fad316f711b807663427a871338": 0x8ebe0,
}
WINDOW = re.compile(r'CodeWindow\(\s*(0x[0-9a-fA-F]+|\d+)\s*,\s*(\d+)\s*,\s*"([0-9a-f]{64})"')


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def instruction_matches(tokens, needle, index=None):
    """Whole-instruction matching; never match an interior byte as an opcode."""
    if not needle:
        return []
    if index is None:
        index = defaultdict(list)
        for at, token in enumerate(tokens):
            index[token].append(at)
    return [at for at in index.get(needle[0], []) if tokens[at:at+len(needle)] == needle]


def _loader(path):
    with path.open("rb") as stream:
        raw = stream.read(64*1024*1024+1)
    require(len(raw) <= 64*1024*1024, "Original archive exceeds limit")
    if raw.startswith(b"PK\x03\x04"):
        with zipfile.ZipFile(io.BytesIO(raw)) as archive:
            members = [row for row in archive.infolist() if row.filename.lower().endswith(".elf")]
            require(len(members) == 1 and members[0].file_size <= 16*1024*1024, "Expected one bounded loader")
            with archive.open(members[0]) as stream:
                raw = stream.read(16*1024*1024+1)
    require(len(raw) <= 16*1024*1024 and raw.startswith(b"\x7fELF"), "Expected original ELF")
    digest = sha256(raw)
    require(digest in ORIGINALS, "No verified embedded-menu layout for this original fingerprint")
    return raw, digest


def _menu(path):
    from elftools.elf.elffile import ELFFile
    from capstone import Cs, CS_ARCH_X86, CS_MODE_64, CS_GRP_JUMP, CS_GRP_CALL
    from capstone.x86 import X86_OP_MEM, X86_OP_IMM, X86_REG_RIP
    raw, digest = _loader(path)
    start = ORIGINALS[digest]
    elf = ELFFile(io.BytesIO(raw[start:]))
    require(elf.elfclass == 64 and elf.little_endian and elf.header["e_machine"] == "EM_X86_64", "Unsupported menu architecture")
    end = elf.header["e_shoff"] + elf.header["e_shentsize"]*elf.header["e_shnum"]
    require(64 <= end <= len(raw)-start, "Invalid embedded menu size")
    data = raw[start:start+end]
    section = elf.get_section_by_name(".text")
    require(section is not None and 0 < section["sh_size"] <= len(data), "Missing menu text section")
    decoder = Cs(CS_ARCH_X86, CS_MODE_64)
    decoder.detail = True
    decoder.skipdata = True
    instructions = list(decoder.disasm(section.data(), section["sh_addr"]))
    tokens = []
    for instruction in instructions:
        token = bytearray(instruction.bytes)
        if instruction.id:
            if instruction.disp_size and any(op.type == X86_OP_MEM and op.mem.base == X86_REG_RIP for op in instruction.operands):
                token[instruction.disp_offset:instruction.disp_offset+instruction.disp_size] = bytes(instruction.disp_size)
            if instruction.imm_size and (instruction.group(CS_GRP_JUMP) or instruction.group(CS_GRP_CALL)):
                token[instruction.imm_offset:instruction.imm_offset+instruction.imm_size] = bytes(instruction.imm_size)
        tokens.append(bytes(token))
    positions = {instruction.address: index for index, instruction in enumerate(instructions)}
    token_index = defaultdict(list)
    for at, token in enumerate(tokens):
        token_index[token].append(at)

    def window(rva, size):
        for segment in elf.iter_segments():
            if segment["p_type"] == "PT_LOAD" and segment["p_vaddr"] <= rva and rva+size <= segment["p_vaddr"]+segment["p_filesz"]:
                offset = segment["p_offset"]+rva-segment["p_vaddr"]
                return data[offset:offset+size]
        raise ValueError("Code window is outside file-backed PT_LOAD")
    return dict(loaderSha256=digest, menuSha256=sha256(data), instructions=instructions, tokens=tokens,
                positions=positions, index=token_index, window=window)


def compare(before, after, source):
    old, new = _menu(before), _menu(after)
    windows = {}
    for path in source.rglob("*.kt"):
        for address, size, digest in WINDOW.findall(path.read_text(encoding="utf-8-sig")):
            address, size = int(address, 0), int(size)
            try:
                valid = sha256(old["window"](address, size)) == digest
            except ValueError:
                valid = False
            if valid:
                row = windows.setdefault((address,size),dict(beforeRva=address,size=size,beforeSha256=digest,sources=[]))
                row["sources"].append(path.relative_to(source).as_posix())
    for (address,size), row in windows.items():
        at = old["positions"].get(address)
        row.update(commandsVerified=False,status="unaligned_window",completeInstructions=False,candidates=[])
        if at is None:
            continue
        stop = at
        while stop < len(old["instructions"]) and old["instructions"][stop].address < address+size:
            stop += 1
        complete = old["instructions"][stop-1].address+old["instructions"][stop-1].size == address+size
        matches = instruction_matches(new["tokens"], old["tokens"][at:stop], new["index"])
        row.update(completeInstructions=complete,matchCount=len(matches),status="changed" if not matches else "ambiguous" if len(matches)>1 else "review_required")
        if len(matches) == 1:
            p = matches[0]
            first = new["instructions"][p].address
            last = new["instructions"][p+stop-at-1]
            length = last.address+last.size-first
            row["candidates"] = [dict(rva=first,size=length,sha256=sha256(new["window"](first,length)))]
    rows = sorted(windows.values(), key=lambda row: row["beforeRva"])
    counts = {status:sum(row["status"] == status for row in rows) for status in ("changed","ambiguous","review_required","unaligned_window")}
    direct = [row for row in rows if any(name.endswith("B1DirectCommands.kt") for name in row["sources"])]
    return dict(schemaVersion=1,beforeLoaderSha256=old["loaderSha256"],afterLoaderSha256=new["loaderSha256"],
                beforeMenuSha256=old["menuSha256"],afterMenuSha256=new["menuSha256"],windows=len(rows),counts=counts,
                directConsumerWindows=len(direct),directUniqueShapeCandidates=sum(row["status"]=="review_required" for row in direct),
                commandsVerified=False,limitations=["Normalized matches are review candidates, never verified command mappings",
                    "Calls, state layouts, guards, values and all consumers require independent dataflow review",
                    "A changed window does not establish that an original gameplay feature was removed",
                    "No original code, disassembly, resource labels or executable payloads are included"],review=rows)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before",type=Path)
    parser.add_argument("after",type=Path)
    parser.add_argument("--source",type=Path,default=Path("android/protocol/src/main/kotlin"))
    parser.add_argument("--analysis-python",type=Path,help="Optional isolated Capstone/pyelftools module directory")
    parser.add_argument("--output",type=Path,required=True)
    args = parser.parse_args(argv)
    if args.analysis_python:
        sys.path.insert(0,str(args.analysis_python.resolve()))
    try:
        require(args.output.suffix.lower()==".json" and args.output.resolve() not in {args.before.resolve(),args.after.resolve()}, "Use a separate JSON report path")
        report = compare(args.before,args.after,args.source)
        args.output.write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
        print(json.dumps({key:report[key] for key in ("windows","counts","directConsumerWindows","directUniqueShapeCandidates","commandsVerified")}))
        return 0
    except (OSError,ValueError,ImportError,zipfile.BadZipFile) as error:
        print("Command comparison: "+str(error),file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
