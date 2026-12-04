![LeonidaRemote header](android/app/src/main/res/drawable-nodpi/header_city.jpg)

# LeonidaRemote

**Control the original Leonida story-mode menu from your Android phone.**

LeonidaRemote is an independent Android companion for a compatible, already jailbroken PS5. Browse original resource libraries, change live settings and send mapped game commands over your trusted local network. Direct controls do not require PBS or simulated controller input.

[Releases](https://github.com/chadakenn/LeonidaRemote/releases) · [Quick start](docs/QUICK_START.md) · [Report a bug](https://github.com/chadakenn/LeonidaRemote/issues)

> Beta 0.3.0 is being prepared for permanent signing. Compatible profile: original Leonida v0.4b1 (loader 1.7), game PPSA38500 / 01.002.001, offline story mode only. Not a jailbreak or game installer. Not all gameplay paths have been tested on physical hardware.

## Features

| Feature | Current scope |
| --- | --- |
| Live controls | 152 typed settings plus God Mode, automatically read by category |
| Vehicle Studio | 327 searchable entries in 24 classes; one-tap spawn |
| Character and ped selection | 1,664 model records; direct model, ped and guard selection |
| Weapons | 111 records in 14 categories; direct giving to player or guards |
| Animation | 70,119 dictionary entries; experimental original clip loading and playback |
| Outfit Studio | Original garments, outfit presets, variants and body adjustments |
| Objects and effects | 13,412 catalog objects, 49 favorites and 377 effect presets |
| Teleport | 1,563 places and 566 secrets |
| Entity tools | Tracked entity operations, experimental positioning/rotation and temporary prop scale previews |
| Radio | Local audio and Android playback capture sent to the original AirPlay-compatible receiver |
| Setup | Local discovery, verified original ZIP/ELF import, payload manager and optional config tools |

**Validation:** Real-console discovery, menu identification, live setting readbacks and some gameplay settings have been reported working. Resource import and weapon lists were observed on Android. Build #335 passed compilation and automated tests. Catalog counts and command mappings are not evidence that every in-game action works. Newly changed screens and other experimental game commands still require testing.

## Get started

1. Download the signed APK from [Releases](https://github.com/chadakenn/LeonidaRemote/releases) once published. Debug Actions artifacts are developer builds and may have different signatures.
2. Obtain the original v0.4b1 ZIP or loader ELF from the mod author. Import it once in Mods. The file stays on your phone; the existing PS5 installation is untouched.
3. Connect the phone and PS5 to the same trusted network. Use Setup to find your console.
4. With the compatible game and original menu already running, close the TV overlay. Open Mods, choose a category or studio, and use the controls.

If Leonida is not installed, follow the separate [ZIP installer](docs/RELEASE_ZIP.md) and [beginner setup](docs/QUICK_START.md). Do not launch the same payload twice or expose debugger/loader services to the internet.

## Known limitations

- Original prop scaling is temporary, not persistent.
- Google Cast is not supported by the original receiver. Android 10+ playback capture requires OS permission and a source app that permits capture.
- Unsupported dynamic controls and objects outside the original catalog are not guaranteed available.
- A consumed request or matching state readback is not proof of the gameplay effect.
- The first permanent-signed build may require uninstalling earlier debug builds once. That clears app-local data; it does not remove the PS5 mod.

## Documentation

[App guide](docs/APP_GUIDE.md) · [Live controls](docs/LIVE_SETTINGS.md) · [Radio](docs/RADIO.md) · [Troubleshooting](docs/TROUBLESHOOTING.md) · [Beta release scope](docs/BETA_RELEASE.md) · [Release notes](docs/RELEASE_NOTES.md) · [Developer build](android/README.md) · [Maintainer signing](docs/SIGNING.md) · [Technical migration notes](docs/DIRECT_COMMAND_MIGRATION.md)

## Requirements and credits

Android 8+ (API 26), an authorized compatible console, the original user-provided Leonida loader and compatible local services. Reference components: [elfldr](https://github.com/ps5-payload-dev/elfldr), [PLDManager](https://github.com/itsPLK/ps5-payload-manager), [ps5debug-NG](https://github.com/Pharaoh2k/ps5debug-NG). FTP is optional.

Original Leonida mod belongs to its author; [support the author](https://ko-fi.com/alex0sh). Independent project; not affiliated with Sony or Rockstar. No third-party ELF, game dump or game asset is intentionally bundled. Respect distribution rights, back up saves, and use only offline story mode. No project license has been selected yet; public visibility does not itself grant permission to redistribute source or assets.
