"""Audit tracked and pending release files without printing credential contents."""
from pathlib import Path
import hashlib
import re
import subprocess
import sys

BANNED = {".elf", ".pkg", ".zip", ".apk", ".bin", ".p12", ".pfx", ".jks", ".keystore", ".pem", ".key", ".log"}
PUBLIC_KEY = "android/protocol/src/main/resources/compatibility/maintainer-2026-public.der"
PUBLIC_SHA = "44e3db2a42e18386f7150755b8f191010253f357f950151e2c19988bf6935c57"
PATTERNS = {
    "private key": re.compile(rb"(?m)^-----BEGIN (?:RSA |EC |OPENSSH |ENCRYPTED )?PRIVATE KEY-----"),
    "GitHub credential": re.compile(rb"(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{50,})"),
    "personal Windows path": re.compile(rb"C:[/\\]+Users[/\\]+(?!<|user|USER|example|YOUR)[A-Za-z][A-Za-z0-9_-]+[/\\]"),
}


def inspect(path: str, data: bytes) -> list[str]:
    reasons = []
    parts = Path(path).parts
    if Path(path).suffix.lower() in BANNED or any(p.lower() in {"private-analysis", "signing-credentials"} for p in parts):
        reasons.append("private or binary artifact path")
    if path.endswith(".der") and (path != PUBLIC_KEY or hashlib.sha256(data).hexdigest() != PUBLIC_SHA):
        reasons.append("unrecognized key material")
    if data.startswith(b"PK\x03\x04") and path != "android/gradle/wrapper/gradle-wrapper.jar":
        reasons.append("archive under an unexpected filename")
    if data.startswith(b"\x7fELF"):
        reasons.append("native original binary")
    for label, pattern in PATTERNS.items():
        if pattern.search(data):
            reasons.append(label)
    return reasons


def main() -> int:
    root = Path(__file__).resolve().parents[1]
    names = subprocess.check_output(["git", "ls-files", "--cached", "--others", "--exclude-standard", "-z"], cwd=root)
    findings = []
    count = 0
    for raw in sorted(set(names.split(b"\0")) - {b""}):
        name = raw.decode("utf-8")
        path = root / name
        if not path.is_file():
            continue
        count += 1
        for reason in inspect(name, path.read_bytes()):
            findings.append(f"{name}: {reason}")
    if findings:
        print("Release file audit failed:\n" + "\n".join(findings))
        return 1
    print(f"Release file audit passed: {count} tracked/pending files; no prohibited artifacts or recognized credentials")
    return 0


if __name__ == "__main__":
    sys.exit(main())
