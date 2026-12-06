import copy
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest

from tools import verify_v06_remote as review
from tools.sign_compatibility_pack import validate_profiles

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "android/protocol/src/main/kotlin/dev/leonidaremote/research/V06Settings.kt"


class V06RemoteReviewTests(unittest.TestCase):
    def test_profile_validator_allows_only_first_operation_on_exact_loader(self):
        profiles = json.loads((ROOT / "android/protocol/src/main/resources/compatibility/profiles.json").read_text())
        validate_profiles(profiles)
        profile = next(p for p in profiles if p["release"] == "v0.6")
        for changed in (dict(loaderSha256="a" * 64), dict(commandAdapter="v05-basic")):
            with self.assertRaises(ValueError):
                validate_profiles([{**profile, **changed}])
        for feature in ("command.direct", "command.player.infinite_health", "command.vehicle.god_mode",
                        "command.teleport", "command.weapon", "command.vehicle_customize"):
            forged = copy.deepcopy(profile)
            forged["capabilities"] = [dict(id=feature, status="experimental")]
            with self.assertRaises(ValueError):
                validate_profiles([forged])

    def original(self):
        originals = os.environ.get("LEONIDA_RESOURCES")
        if not originals:
            self.skipTest("Set LEONIDA_RESOURCES for original binary verification")
        modules = os.environ.get("LEONIDA_ANALYSIS_PYTHON")
        if modules:
            sys.path.insert(0, modules)
        try:
            import capstone
            import elftools
        except ImportError:
            self.skipTest("Optional pinned analysis dependencies required")
        return Path(originals) / "LeonidaMenu_v0.6.zip"

    def test_private_original_reproduces_committed_review(self):
        result = review.verify(self.original(), SOURCE)
        expected = json.loads((ROOT / "compatibility/v06-remote-review.json").read_text())
        self.assertEqual(expected, result)
        self.assertFalse(result["physicalGameplayValidated"])

    def test_private_original_refuses_old_field_changed_guard_and_changed_code(self):
        original = self.original()
        source = SOURCE.read_text()
        changes = [("0x14e9e4", "0xc7ba4"), ("0x128730", "0xa2080"),
                   ("cc850d2209371b4336b5976eda802fca6f38bdc5c4ff05954707a924a9d5229e", "0" * 64)]
        with tempfile.TemporaryDirectory() as folder:
            candidate = Path(folder) / "adapter.kt"
            for old, new in changes:
                candidate.write_text(source.replace(old, new))
                with self.assertRaises(ValueError):
                    review.verify(original, candidate)


if __name__ == "__main__":
    unittest.main()
