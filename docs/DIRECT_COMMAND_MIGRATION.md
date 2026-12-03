# Direct command migration (v0.4b1)
 
Release requirement: no PBS, no simulated pad presses, no TV menu navigation. Do not distribute a replacement APK as consolidated until direct dictionary clips and wardrobe actions have verified adapters and the resulting build passes CI.
 
## Implementation
- Existing ps5debug local transport, exact PPSA38500 / 01.002.001 and v0.4b1 fingerprints.
- Original script tick dispatches typed mailbox words. No new injected executable code and no standalone command ELF is required for the supported subset.
- 327 vehicle records, 111 weapons, 1,664 character models, 14 static actions and 67 quick animations have direct command implementations. Existing 44 live controls remain separate.
- Verify code and resource identities, writable mappings, idle mailbox, foreground identity and local story-mode authorization before dispatch. Do not automatically retry commands. Mailbox consumption is not evidence of actual gameplay effect.
- Android screens route supported selections directly. Legacy controller code is retained as research, not exposed as a gameplay fallback.
 
## Not complete
- Full animation dictionary clip listing is produced by the original runtime page state. The 70,119 imported dictionary records do not themselves contain the live clip lists. Quick presets are separate from these records.
- Wardrobe lists and actor-specific outfit application need verified game-thread lifecycle and argument semantics.
- Other static catalog controls are reference-only unless independently mapped to the direct backend or existing live settings.
- Physical PS5 verification of the new direct adapters is outstanding. CI is compile/unit-test verification only.
- Existing Android music streaming targets original AirPlay-compatible receiver, not Google Cast.
 
## Acceptance
1. With PBS absent, connect to own PS5 using existing compatible loader/debugger.
2. Close original menu; run an offline story-mode test for each direct operation.
3. Verify actual spawn/model/weapon/animation/outfit effect, not just mailbox consumption.
4. Confirm disconnect, unsupported loader, busy mailbox and repeated command behavior.
5. Confirm full dictionary playback and wardrobe changes without controller or TV menu.
6. Build and sign one consolidated APK only once the implementation gates are met.
