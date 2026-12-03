![LeonidaRemote header](android/app/src/main/res/drawable-nodpi/header_city.jpg)

# LeonidaRemote

**An Android companion for the original Leonida story-mode menu.** Install from a ZIP, manage your PS5 payloads, browse the menu and create saved mod presets from your phone.

> Development preview. Supports **Leonida v0.4b1 (loader 1.7)** and game profile PPSA38500 / 01.002.001 only. Experimental live settings are available for offline story mode; most gameplay effects still need hardware verification. This is an independent project, not the original mod.

## Screenshots

![Real Android screenshots of the ZIP installer, Mods, Weapons Studio, Animation Studio and All menus](docs/images/android-screenshots.webp)

Actual offline tests on Android, captured on build #79. Cropped for privacy.

![Updated Mods homepage, Character Studio and Vehicle Studio](docs/images/android-studios-preview.webp)

Newer Android screenshots confirm both model studios load offline. The first gallery still shows the earlier menu and animation layouts.

## Start here

**Already have a compatible jailbroken PS5 and Payload Manager?** Download the development APK from [GitHub Actions](https://github.com/chadakenn/LeonidaRemote/actions?query=branch%3Afeature%2Fandroid-polish-v04b), install it, and open **Setup > Install from ZIP**. Pick the original LeonidaMenu_v0.4b1.zip, confirm the console, and tap Install to PS5. No manual extraction.

**New to the setup?** Read the [complete beginner guide](docs/QUICK_START.md) first. The APK does not jailbreak your console.

```text
Your firmware-compatible jailbreak
  -> persistent elfldr service
  -> PLDManager
  -> ps5debug-NG
  -> compatible game in story mode
  -> LeonidaRemote: confirm story mode
  -> original Leonida menu (R3 + D-pad Right)
```

Keep Leonida out of boot autoload. Only launch after the game is ready. Use your existing working prerequisites, not extra bundled payloads blindly.

## Features and testing

| Feature | Status |
| --- | --- |
| Local PS5 discovery / connection | Observed on a real PS5 |
| v0.4b1 menu fingerprint | Observed on a real PS5 |
| ZIP extraction and local ELF import | Passed on Android #79 |
| Weapons Studio | 111 original selections with verified controller navigation; hardware test pending |
| Animation Studio | 70,119 dictionary entries; runtime clip list and original controller playback implemented, hardware test pending |
| All menus | Recovered 55 indexed static pages, 751 rows, submenu links; new UI untested on phone |
| Character Studio | 1,664 models across 17 categories; experimental verified controller navigation |
| Vehicle Studio | All 327 records selectable across 24 classes; 286 use exact model hashes until the original runtime name cache resolves them |
| Recent animations and persistent package | Implemented; restart/history testing pending |
| Stored payload transfer / ZIP install to PS5 | Hardware test pending |
| Embedded PLDManager, FTP settings / language | Experimental; hardware test pending |
| Automatic Leonida startup | Verified on real PS5; user opened menu without manual launch |
| God Mode | Manual read-only roundtrip and phone ON/OFF state readbacks observed on real PS5; gameplay effect not separately confirmed |
| 44 additional live settings | Build #103 passed; new gameplay effects need hardware verification |
| Radio | Local audio decoder, native RAOP sender, consent-based Android playback capture and external sender handoff; receiver test pending |
| Static menu controls | 524 eligible routes across 52 pages (actions, toggles, sliders, choices); original controller navigation; hardware test pending |
| Outfit Studio | Original garment categories, items, ready outfits, worn variants and model-specific body adjustments; hardware test pending |
| Original menu controller | Native D-pad and face buttons via separately running PBS; compatibility test pending |
| Beta support | User-reviewed GitHub issue drafts |

Weapon, vehicle, character, outfit, animation and static menu controls use the original menu via a separately running compatible PBS controller and ps5debug. The app validates the menu identity and cursor before navigation and activation. Unresolved vehicle and clothing labels use their original identifiers; runtime labels depend on the game's available data. These integrations are experimental until gameplay is verified on compatible hardware. Other unsupported dynamic pages are accessible with the original controller, not reconstructed as independent native calls. Google Cast is not implemented; the Android sender uses the original AirPlay-compatible radio receiver. The ZIP installer never launches payloads or changes the original config/crash guard. The app does not include third-party ELF files, game dumps or game assets.

## Documentation

- [First-time setup and payload order](docs/QUICK_START.md)
- [ZIP installer](docs/RELEASE_ZIP.md)
- [App navigation and resource browsing](docs/APP_GUIDE.md)
- [Live settings and category testing](docs/LIVE_SETTINGS.md)
- [God Mode hardware test](docs/LIVE_GOD_TEST.md)
- [Saved settings and presets](docs/V04B1_CONFIG.md)
- [Radio and Android feasibility](docs/RADIO.md)
- [Consolidated beta release scope](docs/BETA_RELEASE.md)
- [Troubleshooting](docs/TROUBLESHOOTING.md)
- [Release checklist](docs/RELEASE_CHECKLIST.md)
- [Android development](android/README.md)
- [Historical technical research](docs/android-client.md)

## Requirements

Android 8.0+ (API 26); a trusted local network; your own authorized console and compatible game; user-provided original Leonida v0.4b1 ZIP. Reference components: [elfldr v0.28](https://github.com/ps5-payload-dev/elfldr), [PLDManager v0.6.3](https://github.com/itsPLK/ps5-payload-manager), [ps5debug-NG 1.3.3](https://github.com/Pharaoh2k/ps5debug-NG). FTP is optional for configuration and translation transfer. Never forward these services to the public internet.

Original mod by its author; support the author at [Ko-fi](https://ko-fi.com/alex0sh). No affiliation with Sony or Rockstar. Use only offline story mode, back up your saves, and respect the original author's distribution terms. No public signed APK or project license has been selected yet. Earlier versions remain in [GitHub history](https://github.com/chadakenn/LeonidaRemote/tree/c3bab17425b9799211546ad5a7f5611afacc4240).
