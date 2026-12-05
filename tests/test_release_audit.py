import unittest
from tools.audit_release import inspect


class ReleaseAuditTests(unittest.TestCase):
    def test_rejects_originals_private_keys_credentials_and_private_paths(self):
        for path in ("original.zip", "loader.elf", "release.p12", "private-analysis/report.json", "capture.log"):
            self.assertTrue(inspect(path, b"data"))
        self.assertTrue(inspect("innocent.txt", b"\x7fELFdata"))
        self.assertTrue(inspect("cached.original", b"PK\x03\x04data"))
        self.assertTrue(inspect("innocent.txt", b"-----BEGIN " + b"PRIVATE KEY-----\ndata"))
        self.assertTrue(inspect("settings.txt", b"ghp_" + b"x" * 40))
        self.assertTrue(inspect("notes.txt", b"C:/Users/" + b"privateperson/project"))
        self.assertTrue(inspect("key.der", b"key"))

    def test_public_metadata_and_credential_references_are_allowed(self):
        self.assertEqual([], inspect("profile.json", b'{"loaderSha256":"' + b"a" * 64 + b'"}'))
        self.assertEqual([], inspect("release.yml", b"${{ secrets.ANDROID_RELEASE_PASSWORD }}"))
        self.assertEqual([], inspect("README.md", b"Keep the private signing key outside this repository."))


if __name__ == "__main__":
    unittest.main()
