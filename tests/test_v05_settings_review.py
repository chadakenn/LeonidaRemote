import copy
import json
import os
from pathlib import Path
import sys
import unittest

from tools import verify_v05_settings as review


ROOT = Path(__file__).resolve().parents[1]


class V05SettingsReviewTests(unittest.TestCase):
    def setUp(self):
        self.report = json.loads((ROOT / "compatibility/v05-basic-settings-review.json").read_text())

    def test_profiles_cannot_enable_a_different_release_adapter(self):
        from tools.sign_compatibility_pack import validate_profiles
        profiles = json.loads((ROOT / "android/protocol/src/main/resources/compatibility/profiles.json").read_text())
        validate_profiles(profiles)
        old = next(p for p in profiles if p["release"] == "v0.4b1")
        new = next(p for p in profiles if p["release"] == "v0.5b")
        v06 = next(p for p in profiles if p["release"] == "v0.6")
        self.assertEqual("v06-settings", v06["commandAdapter"])
        self.assertEqual({"command.player.no_ragdoll", "command.model", "command.wardrobe",
                          "command.vehicle_spawn", "command.object", "command.animation"},
                         {c["id"] for c in v06["capabilities"]
                          if c["id"].startswith("command.") and c["status"] == "experimental"})
        self.assertEqual("v04b1", old["commandAdapter"])
        self.assertEqual("v05-basic", new["commandAdapter"])
        enabled = {c["id"] for c in new["capabilities"] if c["id"].startswith("command.") and c["status"] == "experimental"}
        self.assertEqual(review.OPERATIONS.keys(), enabled)
        with self.assertRaises(ValueError):
            validate_profiles([{**new, "loaderSha256": old["loaderSha256"]}])
        with self.assertRaises(ValueError):
            validate_profiles([{**old, "commandAdapter": "v05-basic"}])
        forged = copy.deepcopy(new)
        forged["capabilities"].append(dict(id="command.unreviewed", status="verified"))
        with self.assertRaises(ValueError):
            validate_profiles([forged])

    def private_inputs(self):
        originals = os.environ.get("LEONIDA_RESOURCES")
        modules = os.environ.get("LEONIDA_ANALYSIS_PYTHON")
        if not originals:
            self.skipTest("Set LEONIDA_RESOURCES for original evidence checks")
        if modules:
            sys.path.insert(0, modules)
        try:
            import capstone
            import elftools
        except ImportError:
            self.skipTest("Optional pinned analysis dependencies required")
        folder = Path(originals)
        return folder / "LeonidaMenu_v0.4b1.zip", folder / "LeonidaMenu_v0.5b.zip"

    def test_private_originals_descriptors_consumers_guards_and_runtime_relocations(self):
        result = review.verify(*self.private_inputs(), self.report)
        self.assertEqual(7, result["settings"])
        self.assertTrue(result["runtimeWindowsUnrelocated"])
        self.assertFalse(result["physicalGameplayValidated"])

    def test_private_originals_reject_corrupted_mapping_evidence(self):
        paths = self.private_inputs()
        damaged = copy.deepcopy(self.report)
        damaged["settings"][0]["newField"] += 4
        with self.assertRaises(ValueError):
            review.verify(*paths, damaged)


if __name__ == "__main__":
    unittest.main()
