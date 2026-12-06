![LeonidaRemote](android/app/src/main/res/drawable-nodpi/header_city.jpg)

# LeonidaRemote

**A phone companion for the original Leonida menu on PS5.**

LeonidaRemote is a free-to-download, independent companion app for the original Leonida menu on a compatible PS5. Browse searchable game catalogs, save favorite items, manage supported releases, transfer validated community XML, and use the gameplay controls verified for each original version over your local network.

[Download signed APK](https://github.com/chadakenn/LeonidaRemote/releases) · [Quick start](docs/QUICK_START.md) · [Report a bug](https://github.com/chadakenn/LeonidaRemote/issues)

**v0.5.0 RC2 remains the private fallback.** The current development build is `0.6.0-dev` and is pending physical PS5 installation, startup, and gameplay checks. Public downloads remain separate from candidate builds.

## What's new in the 0.6.0-dev work

- Exact original Leonida v0.6 / Loader 1.9 recognition, alongside v0.4b1 and v0.5b.
- [ViceOnline Hub](docs/VICEONLINE.md) has its own Online tab: private invitation sharing, Android links, image and live-camera QR review, local friends, and saved reconnect notes. Hosting and joining remain guided through the original PS5 menu. Automatic host, join, leave, status, and chat stay disabled.
- [Community Studio](docs/COMMUNITY_STUDIO.md): secure XML import, preview, organization, favorites, backup, export, and sharing for documented formats. Validated files can be transferred over private-LAN ftpsrv FTP (port 2121), read back and hash-verified, then manually reloaded in the original menu. Transfer does not apply or execute a file.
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

**v0.6 is browse and file-management support only for gameplay studios.** Its characters, outfits, garments, animations, objects and vehicle parts have no verified phone command interface; catalog selections do not apply them. Community XML transfer requires a manual reload in Leonida. ViceOnline hosting/joining remain manual on PS5. v0.5b support is also partial: seven settings have static and automated validation, but their physical effects remain subject to the testing checklist. Unreviewed commands remain disabled.

## Screenshots

Captured from the private 0.6.0-dev APK on the Android emulator. Screens show offline/manual states and synthetic invitation and Community Studio records. No screenshot claims a connected console or multiplayer session. Select an image to open the full-size capture. [Regenerate the gallery with ADB](docs/SCREENSHOTS.md).

### Getting Started

| Dashboard | Setup | Universal installer | Payload Manager |
| :---: | :---: | :---: | :---: |
| <a href="screenshots/dashboard.jpg"><img src="screenshots/dashboard.jpg" width="190" alt="LeonidaRemote Dashboard"></a> | <a href="screenshots/setup.jpg"><img src="screenshots/setup.jpg" width="190" alt="Setup and original import"></a> | <a href="screenshots/universal-installer.jpg"><img src="screenshots/universal-installer.jpg" width="190" alt="Universal Leonida ZIP installer"></a> | <a href="screenshots/payload-manager.jpg"><img src="screenshots/payload-manager.jpg" width="190" alt="Payload Manager"></a> |

### Gameplay and Customization

| Mods hub | Universal Favorites | Vehicle customization | Character browser |
| :---: | :---: | :---: | :---: |
| <a href="screenshots/mods-hub.jpg"><img src="screenshots/mods-hub.jpg" width="190" alt="Mods hub"></a> | <a href="screenshots/universal-favorites.jpg"><img src="screenshots/universal-favorites.jpg" width="190" alt="Universal favorites"></a> | <a href="screenshots/vehicle-customization.jpg"><img src="screenshots/vehicle-customization.jpg" width="190" alt="Vehicle customization browser"></a> | <a href="screenshots/character-browser.jpg"><img src="screenshots/character-browser.jpg" width="190" alt="Character browser"></a> |

| Wardrobe garments | Ready outfits | Animations | IPLs and interiors |
| :---: | :---: | :---: | :---: |
| <a href="screenshots/wardrobe-garments.jpg"><img src="screenshots/wardrobe-garments.jpg" width="190" alt="Wardrobe garments"></a> | <a href="screenshots/wardrobe-outfits.jpg"><img src="screenshots/wardrobe-outfits.jpg" width="190" alt="Saved outfit catalog"></a> | <a href="screenshots/animation-studio.jpg"><img src="screenshots/animation-studio.jpg" width="190" alt="Animation browser"></a> | <a href="screenshots/ipl-interiors.jpg"><img src="screenshots/ipl-interiors.jpg" width="190" alt="IPL and interior browser"></a> |

### ViceOnline

| Hub | Host guide | Join guide | Synthetic invitation QR |
| :---: | :---: | :---: | :---: |
| <a href="screenshots/viceonline-hub.jpg"><img src="screenshots/viceonline-hub.jpg" width="190" alt="ViceOnline Hub with manual connection status"></a> | <a href="screenshots/viceonline-host.jpg"><img src="screenshots/viceonline-host.jpg" width="190" alt="Host session guide"></a> | <a href="screenshots/viceonline-join.jpg"><img src="screenshots/viceonline-join.jpg" width="190" alt="Join a friend with session ID entry"></a> | <a href="screenshots/viceonline-qr-invitation.jpg"><img src="screenshots/viceonline-qr-invitation.jpg" width="190" alt="Generated invitation QR for a synthetic session ID"></a> |

### Community Studio

| XML library | Validated XML preview |
| :---: | :---: |
| <a href="screenshots/community-studio.jpg"><img src="screenshots/community-studio.jpg" width="190" alt="Offline Community Studio library"></a> | <a href="screenshots/community-xml-preview.jpg"><img src="screenshots/community-xml-preview.jpg" width="190" alt="Community XML metadata and validation preview"></a> |

### Universal Compatibility

| Signed compatibility updates |
| :---: |
| <a href="screenshots/compatibility-updates.jpg"><img src="screenshots/compatibility-updates.jpg" width="190" alt="Compatibility pack updates and rollback"></a> |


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
| Community Studio | Documented XML import, organization, backup, sharing, and verified file transfer with manual reload |

Availability depends on the running original and the verified compatibility profile. Unsupported actions stay disabled.

## Beta limitations

Back up saves and verify effects in game. Do not retry an unconfirmed command blindly or bypass version checks. v0.6 gameplay selections, vehicle-part installation, weapon customization, paired animation playback, patch execution, and automatic ViceOnline session controls are not available. The seven v0.5b settings and Player audio still need physical verification. Google Cast is not supported.

Keep console services on a trusted private network; never expose them to the internet.

## Help

[Quick start](docs/QUICK_START.md) · [App guide](docs/APP_GUIDE.md) · [Compatibility](docs/COMPATIBILITY.md) · [Troubleshooting](docs/TROUBLESHOOTING.md) · [Music](docs/RADIO.md) · [Release notes](docs/RELEASE_NOTES.md)

## Credits

Original Leonida mod by its author ([support the author](https://ko-fi.com/alex0sh)). This is an independent companion, not affiliated with Sony or Rockstar. The original loader and game files are not included; obtain them from their authorized sources. No project license has been selected; public source visibility does not grant redistribution rights.
