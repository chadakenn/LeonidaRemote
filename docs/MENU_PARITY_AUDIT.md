# Leonida v0.3 beta menu parity audit

Source: user-provided LeonidaLoader_v0.3_beta.elf, SHA-256 3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c. Embedded menu SHA-256 db670f66e0e8378650a7a671eb27753aed8ca64594f85eff8e75e319fb4332c3. Both fingerprints were independently rechecked during this audit.

## Weapon browser
WeaponLibrary.kt imports display names and original category ranges directly from kWeap, kWeapClass and kWeapText in the pinned original ELF. 106 unique names, 14 original categories, no invented weapon names or command IDs. HTML ampersand encoding is normalized for display only. Ordinals are local display keys, not execution values. Search and category filtering implemented; no console I/O. Host smoke test compiled with kotlinc and passed 13 checks on the original ELF, including malformed and altered imports. Android build not yet run for this change.

    ROOT=android/protocol/src/main/kotlin/dev/leonidaremote/research
    kotlinc "$ROOT/WeaponLibrary.kt" tools/weapon-smoke/Smoke.kt -include-runtime -d /tmp/weapon-smoke.jar
    java -jar /tmp/weapon-smoke.jar /path/to/LeonidaLoader_v0.3_beta.elf

## Static inventory
android/app/src/main/assets/profiles/static-menu-inventory.json records labels and original types for 461 descriptors across the 28 known static page tables extracted from the binary. Totals: 111 actions, 111 toggles, 54 sliders, 42 selectors, 67 submenu links, 63 headings and 13 informational rows. Not 461 independent mods. It is a parity checklist, not a live adapter. The original 76-feature catalog is only a partial list. Do not replace existing API IDs with inventory ordinals. Some old labels are aliases; match by page, row, semantics and type, not just label.

Confirmed examples of gaps in the original catalog:
- Weapon: Type weapon name, Refill clip, Teleport gun, Shoot vehicles, Gravity gun, Black hole and strength, Super punch and power, Shoot peds, Shoot anywhere, Explosive punch, One hit kill (melee).
- Vehicle: Delete last spawned, Fix engine, Refill fuel & charger, Make personal vehicle, Remove tracker, Lock doors, Nitro, Jump, Stick to ground, Drive in air, Flying car and speed, Speedometer, Customize, Handling, Camber, Ride height, Track width, All parts, Wash, Dirt, Lights, Alarm and additional destruction actions.
- Self: Refill armour, Sweat, Everyone ignores you, Undetectable, Invisible and alpha, Walk through walls, Forcefield, Possess and Clone controls.
- Stats: Relationship/points, separate Jason and Lucia criminal profiles, health/stamina/melee stamina/focus, Add bank, Remove cash, Remove bank.
- Wanted: Set wanted stars, Forget outfit & face, Lock wanted level.
- Teleport: Nearest vehicle/type/distance, Last used vehicle, Personal vehicles, Places, Map locations, Secrets, forward distance and upward altitude.
- World/time/water: Blackout, Clear area filters, Natural weather, Waves & wind, Clouds, Sync with console clock, time presets, Water level and Water look.
- Bodyguard: Model, Weapon, Count, Follow me, Attack my target, Formation, Spacing, Give weapon and removal controls.
- Fun: Ped chaos, Lightning strike, Chaos mode, Zombie mode, nearby entity effects, Disco lights, No gravity, Meteor shower, Fireworks, Money rain, Drunk mode.
- Spawner: Objects, All objects, Peds & animals, Spawned entities, typed model names, Delete last object, map markers, Stash bag, Raining animals.
- Misc: 60 FPS mode, Custom FOV (experimental), camera/post effects and ESP. Preserve incompatibility restrictions; never auto-enable experimental patches.
- Animation: Play on, Radius, Loop, typed animation/facial animation, quick submenus. These labels exist, but exact supported values and execution path still need validation.
- Settings, debug and presentation menus also occur in the inventory; don't mistake preview widgets for gameplay functions.

Corrections: Give weapon is a submenu; Explosive bullets is a selector; Shoot peds is a selector; Spawn customized and Play the story as this model are toggles. Original catalog remains unchanged to avoid breaking consumers; correct these when mapping to the new UI. A static slider descriptor is not proof of a valid runtime range or unit.

## Integration
Use a single approved ELF import to supply WeaponLibrary (and AnimationLibrary). Provide searchable weapon names and category filtering in Mods > Weapons; preserve the real Weapon menu labels and types. Add the static inventory as the completeness checklist, prioritize verified gameplay sections, and keep unmapped commands disabled. Existing Character Studio and animation work stays separate from this inventory. No invented eye color, character height, weapon attachments or give-all commands. Do not infer that absence from the static list proves absence from every dynamically generated menu.

Remaining work: dynamic submenus (vehicle customization and handling choices, teleport locations, model lists, weapon giving, and other runtime-generated items) and console-side execution. This audit does not prove any command works on hardware. The neon Mods screen now opens Weapons Studio and an All menus checklist generated from this inventory. One ELF import feeds both the weapon names and the animation list. Only the five existing bridge rows can be used, and they still wait for confirmation. Every other control stays off. Sliders and lists do not invent ranges or choices. Not verified on hardware.
