# Quick start

[Home](../README.md) · [App guide](APP_GUIDE.md) · [Troubleshooting](TROUBLESHOOTING.md)

## Already running Leonida on your PS5?

1. Install the signed APK from [GitHub Releases](https://github.com/chadakenn/LeonidaRemote/releases) when available. Earlier debug builds may require a one-time uninstall.
2. Connect to the same trusted Wi-Fi/LAN as your PS5. Open Setup > Find my PS5, or enter its IPv4 address manually.
3. In Setup, choose Import original ZIP or ELF once. Select your exact original supported v0.4b1, v0.5b, or v0.6 archive or loader. The app identifies it automatically and caches resources on the phone. Importing does not upload or relaunch the console.
4. Enter the supported game in offline story mode, with the original mod active and TV overlay closed.
5. Open Mods for the studios and controls available for that release. v0.4b1 retains its existing controls. v0.5b offers seven experimental live settings and reviewed resource browsing. v0.6 browses the shared catalogs, Community Studio, and IPLs and interiors. Experimental offline story-mode actions cover character models, complete outfits, individual garments, vehicle spawn, objects, animation dictionary load and clip play, and no ragdoll. Teleport, weapons, vehicle customization, and the other player and vehicle booleans stay unavailable until a checked mailbox exists. Physical effects still need a PS5 check. Tap a star to save an item, and reopen it from Favorites. Open Online to review a ViceOnline invitation. A link or QR code stays on the review screen.
6. Open Updates to manage signed compatibility packs independently of Android app updates.

## New installation

Use your own firmware-compatible jailbreak and established service setup. This app does not jailbreak or install the game. Reference prerequisites: elfldr (TCP 9021), PLDManager (HTTP 8084), ps5debug-NG (TCP 744); FTP is optional. Never expose these ports to the internet.

Obtain your original Leonida ZIP from the author. Check the [ZIP installer guide](RELEASE_ZIP.md) for supported installation versions. Use Setup > Install from ZIP > Choose release ZIP. Only if the mod is not already stored, confirm the console and tap Install to PS5. Existing matching filenames are preserved; console file contents are not independently verified by the installer. Optional language transfer requires FTP and the game closed. See [ZIP installer](RELEASE_ZIP.md).

For v0.6 community XML, select a validated file in Community Studio and use Install to PS5. This requires ftpsrv on port 2121 and a confirmed console on the same private Wi-Fi. The app verifies the transferred bytes; then reload that folder in the original XML Community Menu to apply it. Transfer alone does not apply XML, and FTP is unencrypted.

Follow the original release's startup instructions and the app's verified version-specific startup flow. Avoid duplicate launches. The supported profile is PPSA38500 / 01.002.001. A successful launch response is not proof of hook health.

## Verify and report

Verify results in game. Some controls are experimental. If a request fails or is unconfirmed, inspect the game before trying again. Do not bypass version checks. Report reproducible issues with app version, game/loader version and sanitized error details.
