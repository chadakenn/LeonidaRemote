![LeonidaRemote](android/app/src/main/res/drawable-nodpi/header_city.jpg)

# LeonidaRemote

**Your Leonida story-mode controls, right on your Android phone.**

An independent companion app for the original Leonida menu on a compatible PS5. Browse models, spawn vehicles, change live settings and control supported game features over your local network. Direct mapped controls do not require PBS or a virtual controller.

[Download APK](https://github.com/chadakenn/LeonidaRemote/releases) · [Setup guide](docs/QUICK_START.md) · [Report a bug](https://github.com/chadakenn/LeonidaRemote/issues)

## Screenshots

Actual Android app screens from v0.3.0. Tap any screenshot for a full-size view.

| Mods | Live controls | Vehicles | Characters |
| :---: | :---: | :---: | :---: |
| <a href="screenshots/mods.jpg"><img src="screenshots/mods.jpg" width="200" alt="Mods home screen"></a> | <a href="screenshots/live-controls.jpg"><img src="screenshots/live-controls.jpg" width="200" alt="Live control categories"></a> | <a href="screenshots/vehicles.jpg"><img src="screenshots/vehicles.jpg" width="200" alt="Searchable vehicle catalog"></a> | <a href="screenshots/characters.jpg"><img src="screenshots/characters.jpg" width="200" alt="Character and animal spawner"></a> |

| Garments | Ready outfits | Setup | Studio resources |
| :---: | :---: | :---: | :---: |
| <a href="screenshots/garments.jpg"><img src="screenshots/garments.jpg" width="200" alt="Wardrobe garment catalog"></a> | <a href="screenshots/outfits.jpg"><img src="screenshots/outfits.jpg" width="200" alt="Ready outfit catalog"></a> | <a href="screenshots/setup.jpg"><img src="screenshots/setup.jpg" width="200" alt="PS5 connection setup"></a> | <a href="screenshots/studio-resources.jpg"><img src="screenshots/studio-resources.jpg" width="200" alt="Studio resource import"></a> |

## Features

| Studio | What you can do |
| --- | --- |
| Live Controls | 152 settings plus God Mode; automatic category loading |
| Vehicles | 327 searchable entries across 24 classes |
| Characters | 1,664 model records, player models, peds and bodyguards |
| Weapons | 111 entries across 14 categories |
| Animations | 70,119 dictionary entries and experimental playback |
| Wardrobe | Garments, outfits, variants and body adjustments |
| Objects | 13,412 catalog objects and 49 favorite props |
| Effects | 377 presets |
| Teleport | 2,129 places and secrets |
| Entity tools | Move, rotate, duplicate, delete and preview prop scaling |
| Radio | Stream supported Android audio through the original AirPlay-compatible receiver |

Vehicle, weapon and model actions are available directly from their lists. Import the original Leonida resources once to access every studio.

## Getting started

1. Download the signed Android APK from [Releases](https://github.com/chadakenn/LeonidaRemote/releases).
2. Connect your phone and PS5 to the same trusted local network. Find your console in Setup.
3. Import the original Leonida v0.4b1 ZIP or loader ELF in Mods. This local import does not install anything on your PS5.
4. With the original mod running in offline story mode, close the TV overlay and choose a control or studio.

If you haven't installed Leonida yet, follow the [setup guide](docs/QUICK_START.md).

## Compatibility

- Android 8.0 or newer.
- Original Leonida v0.4b1 (loader 1.7).
- Supported game profile: PPSA38500 / 01.002.001.
- Compatible existing jailbreak and local debugger. [elfldr](https://github.com/ps5-payload-dev/elfldr), [PLDManager](https://github.com/itsPLK/ps5-payload-manager) and [ps5debug-NG](https://github.com/Pharaoh2k/ps5debug-NG) are reference components.
- Offline story mode only.

### v0.4.0 compatibility preview

The next release recognizes your original ZIP/ELF automatically. **Mods** contains gameplay studios, favorites and the v0.5b Player MP3 library. **Updates** manages signed support packs independently from APK updates. Imported originals stay available offline; a verified running release selects its matching cached resources.

v0.5b adds a reviewed vehicle-part catalog and wardrobe records. Shared garment/outfit, animation and object favorites persist when their exact local identities match. Player library transfers verify staged MP3 bytes and preserve existing songs; playback is controlled from the original PS5 menu. Weapon customization, paired animations and patches expose original options while their remote command mappings remain under review. Existing v0.4b1 controls remain available through their original studios.

[Compatibility details](docs/COMPATIBILITY.md) · [Local Update Studio](docs/UPDATE_STUDIO.md) · [Compatibility packs](docs/COMPATIBILITY_PACKS.md)

## Beta limitations

Some live controls have been verified on physical hardware; other gameplay actions remain experimental. Resource counts and successful command readbacks do not guarantee every game effect works. Prop scaling is temporary. Radio uses AirPlay-compatible streaming, not Google Cast, and Android playback capture depends on the source app's permission. Back up your saves and do not expose console services to the internet.

## Help

[App guide](docs/APP_GUIDE.md) · [Troubleshooting](docs/TROUBLESHOOTING.md) · [Phone music](docs/RADIO.md) · [Release notes](docs/RELEASE_NOTES.md)

## Credits

Original Leonida mod by its author ([support the author](https://ko-fi.com/alex0sh)). This is an independent companion, not affiliated with Sony or Rockstar. The original loader and game files are not included; obtain them from their authorized sources. No project license has been selected; public source visibility does not grant redistribution rights.
