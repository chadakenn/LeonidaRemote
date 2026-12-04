# Character Studio

> Historical research snapshot for an earlier release. For the current v0.4b1 beta, see the [app guide](APP_GUIDE.md) and [direct migration notes](DIRECT_COMMAND_MIGRATION.md).

The user requested appearance controls including chest, butt, overall height and optional eye color. Use only the controls supported by the original Leonida v0.3 beta menu.

## Static evidence
Both original loader and embedded menu fingerprints were rechecked. kBsCat has 39 unique category keys, all resolved to distinct labels through kWdCats/kWdText. The matching logic was verified against disassembly. All text offsets were in bounds. Two labels contain unresolved question marks; keep those hidden in the app until clarified. The 37 remaining labels are display metadata, not verified commands.

The scan path triggered by opening Body shape discovers model-dependent variants, with a storage limit of 32 discovered records per category. get_item returns an unavailable entry when fewer than two choices exist. Selection uses discrete integer variant indices and runtime-derived counts, not percentages. Build is handled separately from the other categories. The apply path checks that the Body Shape page is active and that the wardrobe request is idle; a remote setting change alone is not proven sufficient. Preserve menu behavior; do not bypass its checks. No actual execution or console test performed.

Butt Volume exists as a separate wardrobe string, but is not in this 39-category Body Shape table. Butt Additive Volume, Muscle: Butt and Weight: Butt are in the table. Eyes is a wardrobe label, not evidence of eye-color editing. Neither overall character height nor eye color is verified in Body Shape; omit both.

## Android screen
Add Character Studio under Mods > Character. Use profiles/body-shape-preview.json. Match the approved neon cyan/purple design, with compact grouped controls and search. Start with overall build, body proportions, regional muscle and regional weight. Offer model-specific discrete selectors only after capability/variant discovery is verified. Until then, display preview metadata or explicitly labeled simulator-only choices. Do not claim that a variant is a physical measurement or uniformly increasing size. Show unavailable controls clearly. Preserve native Android controls and existing API.

Future features: capture a baseline appearance, save named presets tied to the exact character model and menu version, restore the baseline only after supported restoration is verified, and invalidate available choices on model changes. Do not assume the existing outfit save routine preserves body variants. No automatic edits or live writes in this change.

## Acceptance
Verify a user-selected adult character in story mode. Compare choices and availability with Leonida's original Body Shape menu; confirm selected variants and actual visual changes independently before enabling commands. Test changing character, unsupported variants, restoration, and game restart. Original ELF unchanged; no APK or Android branch changes in this commit.
