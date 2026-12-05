![LeonidaRemote](android/app/src/main/res/drawable-nodpi/header_city.jpg)

# LeonidaRemote

**Your Leonida story-mode controls, right on your Android phone.**

LeonidaRemote is a free-to-download, independent companion app for the original Leonida menu on a compatible PS5. Browse searchable game catalogs, save favorite items, manage supported releases and use available gameplay controls over your local network.

[Download signed APK](https://github.com/chadakenn/LeonidaRemote/releases) · [Quick start](docs/QUICK_START.md) · [Report a bug](https://github.com/chadakenn/LeonidaRemote/issues)

**v0.5.0 RC2 remains the private fallback.** The current development build is `0.6.0-dev` and is pending physical PS5 installation, startup, and gameplay checks. Public downloads remain separate from candidate builds.

## What's new in the 0.6.0-dev work

- Exact original Leonida v0.6 / Loader 1.9 recognition, alongside v0.4b1 and v0.5b.
- [ViceOnline Hub](docs/VICEONLINE.md) has its own Online tab: private invitation sharing, Android links, image and live-camera QR review, local friends, and saved reconnect notes. Hosting and joining remain guided through the original PS5 menu. Automatic host, join, leave, status, and chat stay disabled.
- [Community Studio](docs/COMMUNITY_STUDIO.md): secure XML import, including shared XML and batches, preview, search, folders, categories, favorites, backup, export, and sharing for documented outfits, garage cars, model favorites, Spooner formats, and version-2 teleport name and author metadata. Coordinate records stay opaque. Verified name and author edits are saved as a new file. A full library stays within the 512 KiB index, and a change that would exceed it is refused.
- IPL/interior browsing for all 1,729 original row labels in 11 groups. Forty extra listings of repeated records stay in every group they belong to. Live map actions remain disabled.
- Version-aware config and language paths for v0.6. No automatic file migration.
- Offline cached original resources and signed compatibility pack 4 (prepared, unpublished).
- One installer for all three supported releases, with Keep both by default and explicit same-version replacement.
- A searchable, persistent Favorites hub across supported studios.
- Independent signed compatibility updates with offline caching and rollback, in the Updates tab.
- Leonida v0.5b resource browsing, including 3,568 vehicle customization parts and 12,352 garments.
- Seven experimental v0.5b player and vehicle settings.
- v0.5b Player MP3 library browsing and file transfers; playback stays in the original PS5 menu.
- Existing v0.4b1 studios and controls retained.

**v0.5b support is partial.** Resource browsing is not the same as executing gameplay actions. The seven new settings have automated and static validation; physical PS5 effects still need verification. Unreviewed commands remain disabled.

## Screenshots

Actual Android app screens from v0.3.0. The current development build adds the Online tab, Community Studio, the IPL browser, and compatibility tools on Updates, so the layout and available controls differ. Tap any screenshot for a full-size view.

| Mods | Live controls | Vehicles | Characters |
| :---: | :---: | :---: | :---: |
| <a href="screenshots/mods.jpg"><img src="screenshots/mods.jpg" width="200" alt="Mods home screen"></a> | <a href="screenshots/live-controls.jpg"><img src="screenshots/live-controls.jpg" width="200" alt="Live control categories"></a> | <a href="screenshots/vehicles.jpg"><img src="screenshots/vehicles.jpg" width="200" alt="Searchable vehicle catalog"></a> | <a href="screenshots/characters.jpg"><img src="screenshots/characters.jpg" width="200" alt="Character and animal spawner"></a> |

| Garments | Ready outfits | Setup | Studio resources |
| :---: | :---: | :---: | :---: |
| <a href="screenshots/garments.jpg"><img src="screenshots/garments.jpg" width="200" alt="Wardrobe garment catalog"></a> | <a href="screenshots/outfits.jpg"><img src="screenshots/outfits.jpg" width="200" alt="Ready outfit catalog"></a> | <a href="screenshots/setup.jpg"><img src="screenshots/setup.jpg" width="200" alt="PS5 connection setup"></a> | <a href="screenshots/studio-resources.jpg"><img src="screenshots/studio-resources.jpg" width="200" alt="Studio resource import"></a> |


## Compatibility

| Original Leonida | Loader | Available support |
| --- | --- | --- |
| v0.4b1 | 1.7 | Existing live controls, mapped vehicle/model/weapon actions, wardrobe, animations, objects, effects, teleport and other studios |
| v0.5b | 1.8 | Reviewed resource catalogs, seven experimental live settings, Player library management |
| v0.6 | 1.9 | Verified shared catalogs, installer/storage/startup, new file paths, Player library; gameplay and automatic ViceOnline commands disabled |
| Unknown or modified release | — | Commands disabled |

Android 8.0 or newer. Supported game profile: PPSA38500 / 01.002.001. Requires an existing compatible PS5 jailbreak and local services. Story-mode companion; v0.6 ViceOnline invitations support the original private two-player test feature. The app does not supply game files or the original Leonida loader.

## Getting started

1. Install the signed APK from [Releases](https://github.com/chadakenn/LeonidaRemote/releases).
2. Connect your Android phone and PS5 to the same trusted local network. Find your console in Setup.
3. Import your exact original supported ZIP or ELF for resource browsing. Follow the [ZIP installer guide](docs/RELEASE_ZIP.md) if you need to store a loader on the console.
4. With the original mod active in offline story mode, open Mods to browse resources, save favorites, or use the controls available for that release. Open Online to review a ViceOnline invitation. Open Community Studio from Mods to import a documented XML file.
5. Open Updates to manage compatibility packs separately from APK updates.

Existing permanently signed installations can normally be updated without uninstalling. Earlier debug-signed installations may require a one-time uninstall, which clears app-local data.

## Features at a glance

| Area | What you can browse or use, depending on release |
| --- | --- |
| Live controls | Player, vehicle and other supported settings |
| Vehicles | Searchable vehicle models and v0.5b customization records |
| Characters | Player models, peds and bodyguards |
| Weapons | Weapon catalog and supported actions |
| Animations | 70,119 dictionary entries; supported playback paths |
| Wardrobe | Garments, outfits and model-specific options |
| Objects | 13,412 object records and original prop presets |
| Effects and teleport | Effects, destinations and secrets |
| Favorites | Search and reopen saved items without browsing the entire catalog |
| Music | Original AirPlay-compatible receiver and v0.5b Player library management |
| Online | Invitation review, local friends, and saved reconnect notes. Automatic session commands stay disabled |
| Community Studio | Documented XML import, organization, backup, and sharing |

Availability depends on the running original and the verified compatibility profile. Unsupported actions stay disabled.

## Beta limitations

Back up saves and verify effects in game. Do not retry an unconfirmed command blindly or bypass version checks. Physical testing is incomplete, particularly for v0.5b gameplay and Player audio. Vehicle-part installation, weapon customization, paired animation playback, patch execution and other unreviewed v0.5b remote commands are not supported yet. Google Cast is not supported.

Keep console services on a trusted private network; never expose them to the internet.

## Help

[Quick start](docs/QUICK_START.md) · [App guide](docs/APP_GUIDE.md) · [Compatibility](docs/COMPATIBILITY.md) · [Troubleshooting](docs/TROUBLESHOOTING.md) · [Music](docs/RADIO.md) · [Release notes](docs/RELEASE_NOTES.md)

## Credits

Original Leonida mod by its author ([support the author](https://ko-fi.com/alex0sh)). This is an independent companion, not affiliated with Sony or Rockstar. The original loader and game files are not included; obtain them from their authorized sources. No project license has been selected; public source visibility does not grant redistribution rights.
