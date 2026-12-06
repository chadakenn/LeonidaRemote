"""Sign reviewed data-only profiles with an existing external RSA key; never publish or create keys."""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
import re
import subprocess
import sys
import tempfile
from pathlib import Path

MAX_PROFILES_BYTES = 1024 * 1024
MAX_PAYLOAD_BYTES = 1024 * 1024
MAX_PACK_BYTES = 2 * 1024 * 1024
REPOSITORY = Path(__file__).resolve().parent.parent
B1_HASH = "dd965f19b3da7ae409fa0b73bcfbbe11d144b419355d14400f0da5efde3a88f7"
IDENTIFIER = re.compile(r"[a-z][a-z0-9_.-]{0,95}\Z")
HASH = re.compile(r"[0-9a-f]{64}\Z")
RESOURCE_FORMATS = {"animations": "LAN1", "data": "LDT1", "objects": "LSP1"}
PROFILE_REQUIRED = {"schemaVersion", "id", "release", "loaderSha256", "loaderSize", "loaderVersion", "archiveSha256", "languageSha256"}
PROFILE_FIELDS = PROFILE_REQUIRED | {"reviewed", "commandAdapter", "resources", "capabilities", "revision"}


def require(ok: bool, message: str) -> None:
    if not ok:
        raise ValueError(message)


def _object(pairs: list[tuple[str, object]]) -> dict:
    result = {}
    for key, value in pairs:
        require(key not in result, "Duplicate JSON member")
        result[key] = value
    return result


def _integer(value: object, minimum: int, maximum: int) -> bool:
    return type(value) is int and minimum <= value <= maximum


def _string(value: object, pattern: re.Pattern) -> bool:
    return isinstance(value, str) and pattern.fullmatch(value) is not None


def _fields(value: object, required: set, allowed: set) -> None:
    require(isinstance(value, dict) and required <= value.keys() and value.keys() <= allowed,
            "Missing or unknown profile field")


def validate_profiles(profiles: object) -> list[dict]:
    """Mirror schema-v1 bounds and activation rules before signing; Android verifies again."""
    require(isinstance(profiles, list) and 1 <= len(profiles) <= 64, "Expected one to 64 profiles")
    ids, hashes = set(), set()
    for p in profiles:
        _fields(p, PROFILE_REQUIRED, PROFILE_FIELDS)
        require(len(json.dumps(p, ensure_ascii=False)) <= 128 * 1024, "Profile exceeds size limit")
        require(type(p["schemaVersion"]) is int and p["schemaVersion"] == 1, "Unsupported profile schema")
        require(_integer(p.get("revision", 1), 1, 2147483647), "Invalid profile revision")
        require(_string(p["id"], IDENTIFIER), "Invalid profile identifier")
        release = p["release"]
        require(isinstance(release, str) and 1 <= len(release) <= 40 and
                not any(ord(c) <= 31 or 127 <= ord(c) <= 159 for c in release), "Invalid release name")
        require(_integer(p["loaderSize"], 4, 16 * 1024 * 1024), "Invalid loader size")
        require(_string(p["loaderVersion"], re.compile(r"[0-9]+\.[0-9]+\Z")), "Invalid loader version")
        require(all(_string(p[name], HASH) for name in ("loaderSha256", "archiveSha256", "languageSha256")), "Invalid SHA-256 fingerprint")
        require(p.get("reviewed") is True, "Unreviewed candidates cannot be signed")
        adapter = p.get("commandAdapter", "none")
        require(adapter in ("none", "v04b1", "v05-basic", "v06-settings") and (adapter != "v04b1" or p["loaderSha256"] == B1_HASH) and (adapter != "v05-basic" or p["loaderSha256"] == "7e9e78eef279ffd912852583ba4f0bc6176b4fad316f711b807663427a871338") and (adapter != "v06-settings" or p["loaderSha256"] == "c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0"),
                "Unknown or unverified command adapter")
        v05_commands = {"command.player.infinite_health", "command.player.no_ragdoll", "command.player.infinite_breath",
                        "command.player.never_wanted", "command.vehicle.god_mode", "command.vehicle.no_visual_damage",
                        "command.vehicle.infinite_fuel"}
        v06_commands = {"command.player.no_ragdoll", "command.model", "command.wardrobe",
                        "command.vehicle_spawn", "command.object", "command.animation"}
        resources = p.get("resources", [])
        require(isinstance(resources, list) and len(resources) <= 16, "Invalid resource count")
        resource_ids, intervals = set(), []
        for row in resources:
            _fields(row, {"id", "format", "offset", "size", "sha256"}, {"id", "format", "offset", "size", "sha256"})
            require(isinstance(row["id"], str) and row["id"] in RESOURCE_FORMATS and
                    row["format"] == RESOURCE_FORMATS[row["id"]] and row["id"] not in resource_ids,
                    "Invalid or duplicate resource format")
            require(_integer(row["offset"], 0, p["loaderSize"]) and _integer(row["size"], 32, p["loaderSize"]) and
                    row["offset"] + row["size"] <= p["loaderSize"] and _string(row["sha256"], HASH), "Invalid resource bounds or integrity")
            resource_ids.add(row["id"])
            intervals.append((row["offset"], row["offset"] + row["size"]))
        intervals.sort()
        require(all(a[1] <= b[0] for a, b in zip(intervals, intervals[1:])), "Overlapping resources")
        capabilities = p.get("capabilities", [])
        require(isinstance(capabilities, list) and len(capabilities) <= 128, "Invalid capability count")
        capability_ids = set()
        for cap in capabilities:
            _fields(cap, {"id", "status"}, {"id", "status", "reason"})
            require(_string(cap["id"], IDENTIFIER) and cap["id"] not in capability_ids, "Invalid or duplicate capability")
            require(cap["status"] in ("verified", "experimental", "unsupported", "review_required"), "Invalid capability status")
            require(isinstance(cap.get("reason", ""), str) and len(cap.get("reason", "")) <= 512, "Invalid capability reason")
            require(not cap["id"].startswith("command.") or adapter != "none" or
                    cap["status"] in ("unsupported", "review_required"), "Unverified command capability")
            require(adapter != "v05-basic" or not cap["id"].startswith("command.") or
                    cap["status"] in ("unsupported", "review_required") or cap["id"] in v05_commands,
                    "Unreviewed v0.5b command")
            require(adapter != "v06-settings" or not cap["id"].startswith("command.") or
                    cap["status"] in ("unsupported", "review_required") or cap["id"] in v06_commands,
                    "Unreviewed v0.6 command")
            capability_ids.add(cap["id"])
        require(p["id"] not in ids and p["loaderSha256"] not in hashes, "Duplicate profile identity or release fingerprint")
        ids.add(p["id"]); hashes.add(p["loaderSha256"])
    return profiles


def read_profiles(path: Path) -> list[dict]:
    with path.open("rb") as stream:
        raw = stream.read(MAX_PROFILES_BYTES + 1)
    require(1 <= len(raw) <= MAX_PROFILES_BYTES, "Profiles file exceeds size limit")
    try:
        profiles = json.loads(raw.decode("utf-8"), object_pairs_hook=_object,
                              parse_constant=lambda _: (_ for _ in ()).throw(ValueError("Invalid JSON constant")))
    except (RecursionError, UnicodeError, json.JSONDecodeError) as error:
        raise ValueError("Invalid profiles JSON") from error
    return validate_profiles(profiles)


def _openssl(executable: Path, arguments: list[str]) -> bytes:
    try:
        result = subprocess.run([str(executable), *arguments], stdin=subprocess.DEVNULL,
                                stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=30, check=False)
    except (OSError, subprocess.TimeoutExpired) as error:
        raise ValueError("Could not run OpenSSL") from error
    require(result.returncode == 0, "OpenSSL operation failed; check key type, access and passphrase requirements")
    return result.stdout


def sign_pack(*, openssl: Path, private_key: Path, profiles_path: Path, pack_version: int,
              key_id: str, output: Path, public_key: Path | None = None) -> dict:
    require(_integer(pack_version, 1, 2147483647), "Pack version must be a positive 32-bit integer")
    require(isinstance(key_id, str) and re.fullmatch(r"[A-Za-z0-9._-]{1,64}", key_id) is not None, "Invalid signing key identifier")
    key_path = private_key.resolve(strict=True)
    require(key_path.is_file() and not key_path.is_relative_to(REPOSITORY), "Private key must be an external file outside the repository")
    require(not output.exists() and not output.is_symlink(), "Output already exists; choose a new file")
    protected = {key_path, profiles_path.resolve()}
    if public_key:
        protected.add(public_key.resolve(strict=True))
    require(output.resolve() not in protected, "Output cannot replace an input or key")
    profiles = read_profiles(profiles_path)
    payload = json.dumps({"schemaVersion": 1, "packVersion": pack_version, "profiles": profiles},
                         separators=(",", ":"), ensure_ascii=False, allow_nan=False).encode("utf-8")
    require(len(payload) <= MAX_PAYLOAD_BYTES, "Compatibility payload exceeds size limit")
    with tempfile.TemporaryDirectory(prefix="leonida-pack-sign-") as folder:
        temporary = Path(folder)
        public = temporary / "public.pem"
        derived_der = temporary / "public.der"
        _openssl(openssl, ["pkey", "-in", str(key_path), "-passin", "pass:", "-pubout", "-out", str(public)])
        modulus = _openssl(openssl, ["rsa", "-pubin", "-in", str(public), "-noout", "-modulus"]).decode("ascii").strip()
        require(modulus.startswith("Modulus="), "Expected RSA signing key")
        require(2048 <= int(modulus.removeprefix("Modulus="), 16).bit_length() <= 8192, "RSA signing key must be 2048 to 8192 bits")
        _openssl(openssl, ["pkey", "-pubin", "-in", str(public), "-outform", "DER", "-out", str(derived_der)])
        if public_key:
            require(derived_der.read_bytes() == public_key.read_bytes(), "Private key does not match the pinned DER public key")
        public_key_sha256 = hashlib.sha256(derived_der.read_bytes()).hexdigest()
        raw_payload = temporary / "payload.json"
        signature_file = temporary / "signature.bin"
        raw_payload.write_bytes(payload)
        _openssl(openssl, ["dgst", "-sha256", "-sign", str(key_path), "-passin", "pass:", "-out", str(signature_file), str(raw_payload)])
        _openssl(openssl, ["dgst", "-sha256", "-verify", str(public), "-signature", str(signature_file), str(raw_payload)])
        signature = signature_file.read_bytes()
    envelope = dict(schemaVersion=1, keyId=key_id, payload=base64.b64encode(payload).decode("ascii"),
                    signature=base64.b64encode(signature).decode("ascii"))
    encoded = (json.dumps(envelope, indent=2) + "\n").encode("utf-8")
    require(len(encoded) <= MAX_PACK_BYTES, "Compatibility pack exceeds size limit")
    output.parent.mkdir(parents=True, exist_ok=True)
    # Exclusive creation preserves existing files even if another process creates one during signing.
    with output.open("xb") as stream:
        stream.write(encoded)
    return dict(packVersion=pack_version, profiles=len(profiles), keyId=key_id,
                sha256=hashlib.sha256(encoded).hexdigest(), publicKeySha256=public_key_sha256)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--openssl", type=Path, required=True)
    parser.add_argument("--private-key", type=Path, required=True)
    parser.add_argument("--public-key", type=Path, help="Optional pinned SubjectPublicKeyInfo DER public key to match")
    parser.add_argument("--profiles", type=Path, required=True)
    parser.add_argument("--pack-version", type=int, required=True)
    parser.add_argument("--key-id", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args(argv)
    try:
        result = sign_pack(openssl=args.openssl, private_key=args.private_key, public_key=args.public_key,
                           profiles_path=args.profiles, pack_version=args.pack_version, key_id=args.key_id, output=args.output)
        print(json.dumps(result, sort_keys=True))
        return 0
    except (OSError, ValueError, TypeError) as error:
        print("Pack signing failed: " + str(error), file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
