# Quick start

[Home](../README.md) · [App guide](APP_GUIDE.md) · [Troubleshooting](TROUBLESHOOTING.md)

## Already running Leonida on your PS5?

1. Install the signed APK from [GitHub Releases](https://github.com/chadakenn/LeonidaRemote/releases) when available. Earlier debug builds may require a one-time uninstall.
2. Connect to the same trusted Wi-Fi/LAN as your PS5. Open Setup > Find my PS5, or enter its IPv4 address manually.
3. In Mods, choose Import ZIP or ELF once. Select your original Leonida v0.4b1 archive or loader. The verified local copy is shared by every studio; no console upload or relaunch happens.
4. Enter the supported game in offline story mode, with the original mod active and TV overlay closed.
5. Open Live controls > Player for God Mode or choose another category. Values load automatically. Vehicle and weapon actions are sent from the list.

## New installation

Use your own firmware-compatible jailbreak and established service setup. This app does not jailbreak or install the game. Reference prerequisites: elfldr (TCP 9021), PLDManager (HTTP 8084), ps5debug-NG (TCP 744); FTP is optional. Never expose these ports to the internet.

Obtain the original Leonida v0.4b1 ZIP from the author. Use Setup > Install from ZIP > Choose release ZIP. Only if the mod is not already stored, confirm the console and tap Install to PS5. Existing matching filenames are preserved; console file contents are not independently verified by the installer. Optional language transfer requires FTP and the game closed. See [ZIP installer](RELEASE_ZIP.md).

Launch only after entering story mode and ensuring your character can move. Keep Leonida out of boot autoload; avoid duplicate launches. The supported profile is PPSA38500 / 01.002.001. A successful launch response is not proof of hook health.

## Verify and report

Verify results in game. Some controls are experimental. If a request fails or is unconfirmed, inspect the game before trying again. Do not bypass version checks. Report reproducible issues with app version, game/loader version and sanitized error details.
