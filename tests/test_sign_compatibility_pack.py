import base64
import copy
import json
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

from tools import sign_compatibility_pack as signer


def profile():
    return dict(schemaVersion=1, id="synthetic-test", release="test", loaderSha256="a" * 64,
                loaderSize=64, loaderVersion="1.8", archiveSha256="b" * 64,
                languageSha256="c" * 64, reviewed=True, commandAdapter="none", resources=[], capabilities=[])


class ProfileSigningInputTests(unittest.TestCase):
    def test_rejects_candidates_unknown_fields_and_unverified_commands(self):
        valid = profile()
        self.assertEqual([valid], signer.validate_profiles([valid]))
        for change in (dict(reviewed=False), dict(schemaVersion=2), dict(schemaVersion=True), dict(revision=0), dict(revision=True),
                       dict(script="run()"), dict(loaderSize=True), dict(loaderSha256="wrong"),
                       dict(commandAdapter="v04b1"), dict(commandAdapter="downloaded-code"),
                       dict(capabilities=[dict(id="command.direct", status="verified")])):
            with self.subTest(change=change), self.assertRaises(ValueError):
                signer.validate_profiles([{**valid, **change}])

    def test_rejects_duplicate_identifiers_and_conflicting_resource_bounds(self):
        with self.assertRaises(ValueError):
            signer.validate_profiles([profile(), profile()])
        resource = dict(id="objects", format="LSP1", offset=0, size=32, sha256="d" * 64)
        for resources in ([resource, resource], [{**resource, "offset": 63}], [{**resource, "format": "LAN1"}],
                          [resource, dict(id="data", format="LDT1", offset=16, size=32, sha256="e" * 64)]):
            with self.subTest(resources=resources), self.assertRaises(ValueError):
                signer.validate_profiles([{**profile(), "resources": resources}])

    def test_json_input_bounds_duplicates_invalid_utf8_and_types(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "profiles.json"
            for raw in (b"[{\"reviewed\":false,\"reviewed\":true}]", b"\xff", b"{}", b"[NaN]",
                        b" " * (signer.MAX_PROFILES_BYTES + 1), b"[null]", b"[true]"):
                path.write_bytes(raw)
                with self.subTest(raw=raw[:30]), self.assertRaises(ValueError):
                    signer.read_profiles(path)


OPENSSL = shutil.which("openssl") or str(Path("C:/Program Files/Git/usr/bin/openssl.exe"))


@unittest.skipUnless(Path(OPENSSL).is_file(), "OpenSSL is not installed")
class PackSigningTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.workspace = tempfile.TemporaryDirectory(prefix="leonida-sign-test-")
        cls.root = Path(cls.workspace.name)
        cls.private = cls.root / "synthetic-private.pem"
        cls.public = cls.root / "synthetic-public.der"
        # Test-only ephemeral credentials never leave the temporary directory.
        subprocess.run([OPENSSL, "genpkey", "-algorithm", "RSA", "-pkeyopt", "rsa_keygen_bits:2048", "-out", str(cls.private)],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        subprocess.run([OPENSSL, "pkey", "-in", str(cls.private), "-pubout", "-outform", "DER", "-out", str(cls.public)],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

    @classmethod
    def tearDownClass(cls):
        cls.workspace.cleanup()

    def setUp(self):
        self.case = tempfile.TemporaryDirectory(dir=self.root)
        self.folder = Path(self.case.name)
        self.profiles = self.folder / "profiles.json"
        self.profiles.write_text(json.dumps([profile()]), encoding="utf-8")
        self.output = self.folder / "pack.json"

    def tearDown(self):
        self.case.cleanup()

    def sign(self, **overrides):
        arguments = dict(openssl=Path(OPENSSL), private_key=self.private, public_key=self.public,
                         profiles_path=self.profiles, pack_version=1, key_id="synthetic-test", output=self.output)
        arguments.update(overrides)
        return signer.sign_pack(**arguments)

    def test_signed_envelope_verifies_exact_payload_and_pinned_public_key(self):
        metadata = self.sign()
        envelope = json.loads(self.output.read_text())
        payload = base64.b64decode(envelope["payload"], validate=True)
        signature = base64.b64decode(envelope["signature"], validate=True)
        self.assertEqual(1, metadata["packVersion"])
        self.assertEqual(1, metadata["profiles"])
        self.assertEqual([profile()], json.loads(payload)["profiles"])
        raw = self.folder / "payload.json"; raw.write_bytes(payload)
        signed = self.folder / "signature.bin"; signed.write_bytes(signature)
        result = subprocess.run([OPENSSL, "dgst", "-sha256", "-verify", str(self.public), "-keyform", "DER",
                                 "-signature", str(signed), str(raw)], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        self.assertEqual(0, result.returncode)
        raw.write_bytes(payload + b" ")
        result = subprocess.run([OPENSSL, "dgst", "-sha256", "-verify", str(self.public), "-keyform", "DER",
                                 "-signature", str(signed), str(raw)], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        self.assertNotEqual(0, result.returncode)

    def test_existing_output_profiles_and_key_are_preserved(self):
        self.output.write_bytes(b"preserve existing")
        for target in (self.output, self.profiles, self.private, self.public):
            original = target.read_bytes()
            with self.subTest(target=target.name), self.assertRaises(ValueError):
                self.sign(output=target)
            self.assertEqual(original, target.read_bytes())

    def test_mismatched_public_key_or_unreviewed_profile_never_produces_output(self):
        mismatch = self.folder / "wrong-public.der"; mismatch.write_bytes(b"invalid")
        with self.assertRaises(ValueError):
            self.sign(public_key=mismatch)
        self.assertFalse(self.output.exists())
        self.profiles.write_text(json.dumps([{**profile(), "reviewed": False}]))
        with self.assertRaises(ValueError):
            self.sign()
        self.assertFalse(self.output.exists())

    def test_rejects_invalid_version_and_key_identifier(self):
        for overrides in (dict(pack_version=0), dict(pack_version=True), dict(pack_version=2147483648),
                          dict(key_id="../../key")):
            with self.subTest(overrides=overrides), self.assertRaises(ValueError):
                self.sign(**overrides)
        self.assertFalse(self.output.exists())


if __name__ == "__main__":
    unittest.main()
