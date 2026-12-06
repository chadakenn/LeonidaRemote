# App guide

[Home](../README.md) · [Quick start](QUICK_START.md) · [Compatibility](COMPATIBILITY.md)

| Tab | Purpose |
| --- | --- |
| Setup | Console connection, diagnostics and installation |
| Dashboard | Current connection and startup status |
| Payloads | Local payload storage and existing manager |
| Mods | Gameplay, searchable studios, Community Studio, favorites and supported music features |
| Online | ViceOnline invitation review, local friends and saved reconnect notes |
| Updates | Android releases and independent signed compatibility updates |

## Everyday use

Import the exact original supported ZIP or loader ELF once. The app recognizes the release and caches its resources. Browsing locally does not install or launch anything on the console.

Tap the star beside supported items to save or remove favorites. Open Favorites from Mods to search saved items across studios. Saving a favorite never sends a game command. Shared item identities are retained across releases when verified; incompatible items remain release-specific.

## v0.4b1

Existing live categories automatically read current values. God Mode is a normal switch in Player. Mapped vehicle, weapon and model actions are available from their lists. Wardrobe, animations, objects, effects, teleport and entity tools retain their existing per-action experimental limitations.

## v0.5b

Reviewed catalogs include vehicles and customization parts, characters, weapons, wardrobe, animations, objects, effects and destinations. Browsing customization records, patch options or paired animations does not execute those actions.

Seven experimental live settings are available: infinite health (ragdoll), no ragdoll, infinite breath, never wanted, vehicle god mode, no visual damage and infinite fuel. Actual effects require physical testing.

Player library management can list and transfer MP3 files through the supported local FTP service. Playback and rescan use the original PS5 menu. Radio uses the original AirPlay-compatible receiver, not Google Cast. See [music guide](RADIO.md).

## v0.6

The Online tab is the ViceOnline hub. It reviews decimal invitations, shared Android links, image QR codes, and the live-camera scanner, and it keeps local friends and reconnect notes on the phone. Image scanning was confirmed in user phone testing; live-camera decoding remains unverified on physical hardware. Host, join, leave, status, and chat stay unavailable.

Community Studio, opened from Mods, imports documented outfit, garage, model-favorite, map, build, and version-2 teleport files. It can search, organize, favorite, back up, restore, export, and share them. For v0.6, validated XML can be transferred through ftpsrv FTP on port 2121 over the same private Wi-Fi network. The app reads the bytes back to verify SHA-256 and preserves conflicting existing files. Reload the folder in the original XML Community Menu; transfer does not apply the file. FTP is unencrypted. A full library stays within the 512 KiB index. Teleport coordinates stay opaque.

The IPL browser lists all 1,729 stored labels in 11 groups. Repeated records stay in every group they belong to. Rows are labels, and map-load commands stay disabled.

Compatibility pack 4 is prepared and unpublished. Install, offline cache, and rollback stay on Updates.

## Compatibility updates

Updates handles verified signed data packs separately from Android APK releases. Built-in support remains available offline. An invalid pack does not replace active support. New executable features may still require an APK update.

Use available controls only with the exact supported running original, confirmed local connection and offline story mode. Verify every uncertain result in game before retrying.
