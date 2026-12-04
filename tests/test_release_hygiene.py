"""Tracked-tree checks. These do not open private originals or print secret material."""
import subprocess
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
FORBIDDEN_SUFFIXES = {
    ".elf", ".keystore", ".jks", ".apk", ".pem", ".p12", ".key", ".bin",
}
SECRET_MARKERS = (
    b"BEGIN PRIVATE KEY",
    b"BEGIN RSA PRIVATE KEY",
    b"BEGIN OPENSSH PRIVATE KEY",
    b"AKIA",
)
SKIP_SUFFIXES = {".png", ".jpg", ".jpeg", ".ttf", ".jar", ".webp", ".gif", ".ico"}


class ReleaseHygieneTests(unittest.TestCase):
    def test_tracked_files_exclude_originals_and_signing_material(self):
        tracked = subprocess.check_output(["git", "ls-files"], cwd=ROOT, text=True).splitlines()
        self.assertGreater(len(tracked), 0)
        blocked = []
        for name in tracked:
            path = Path(name)
            if path.name == "id_rsa" or path.suffix.lower() in FORBIDDEN_SUFFIXES:
                blocked.append(name)
        self.assertEqual([], blocked)

    def test_tracked_text_does_not_contain_private_key_markers(self):
        tracked = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT)
        hits = []
        for raw in tracked.split(b"\0"):
            if not raw:
                continue
            path = ROOT / raw.decode("utf-8", "surrogateescape")
            if path.suffix.lower() in SKIP_SUFFIXES or not path.is_file():
                continue
            if path.stat().st_size > 2 * 1024 * 1024:
                continue
            data = path.read_bytes()
            if b"\0" in data:
                continue
            for marker in SECRET_MARKERS:
                if marker in data:
                    hits.append(f"{path.relative_to(ROOT)}:{marker.decode()}")
                    break
        self.assertEqual([], hits)


if __name__ == "__main__":
    unittest.main()
