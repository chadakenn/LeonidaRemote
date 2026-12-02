# First-time setup (start here)

[Home](../README.md) · [ZIP installation](RELEASE_ZIP.md) · [App guide](APP_GUIDE.md)

This guide assumes you own or are authorized to manage the console and have a compatible game. LeonidaRemote is an Android companion, not a jailbreak installer. Use offline story mode and a trusted private network.

## 1. Get the phone app and release ZIP

1. Open [GitHub Actions for the Android branch](https://github.com/chadakenn/LeonidaRemote/actions?query=branch%3Afeature%2Fandroid-polish-v04b).
2. Choose a successful Android build, download the leonida-remote-debug-apk artifact, extract that artifact and install the APK. GitHub access/sign-in may be required. Android may ask permission to install from your file manager. Only install builds you trust.
3. Obtain the original LeonidaMenu_v0.4b1.zip from the mod author. **Do not extract the Leonida ZIP.** Keep it in Downloads.
4. Open Setup > Install from ZIP, choose the ZIP, and confirm that the loader is verified. You can do this away from home: the app saves a local copy for browsing.

## 2. Prepare the PS5

Follow your established firmware-compatible jailbreak/autoloader instructions. Do not update firmware for this app. Do not start a second instance of services already running.

| Reference component | Role | Default port |
| --- | --- | --- |
| [elfldr v0.28](https://github.com/ps5-payload-dev/elfldr/tree/v0.28) | Persistent ELF loader | TCP 9021 |
| [PLDManager v0.6.3](https://github.com/itsPLK/ps5-payload-manager/tree/v0.6.3) | Stores and manages payloads | HTTP 8084 |
| [ps5debug-NG 1.3.3](https://github.com/Pharaoh2k/ps5debug-NG) | Read-only identification | TCP 744 |
| FTP (optional) | Saved config / translation transfer | etaHEN 1337 or ftpsrv 2121 |

Start your usual jailbreak, ensure elfldr is available, then start PLDManager. Use the manager's autoload settings or your existing autoloader to start one copy of ps5debug before the game. Follow the relevant component's instructions for any additional prerequisites your console needs. They vary by firmware. Leave Leonida itself out of boot autoload. No extra patch or payload is installed automatically from an archive.

## 3. Connect the phone

1. Join the same home network as the PS5. The PS5 can be on Ethernet while the phone uses Wi-Fi.
2. Setup > Find my PS5. Select the detected address, then Save and connect. If discovery fails, use Enter IP manually and the console's IPv4 address from network settings.
3. Check Dashboard for the connection. Mobile data alone cannot reach the local console.
4. Payload Manager is available from Dashboard or Payloads. If its embedded view fails, use Open in browser on the same LAN.

## 4. Install the mod

1. Setup > Install from ZIP (or Payloads > Install Leonida ZIP).
2. Choose the original archive if not already selected, then Install to PS5.
3. The app uploads the verified loader to PLDManager and checks for a new named slot. It keeps an existing exact filename and does not verify that remote file's contents. If installation is incomplete, check the manager before retrying.
4. English users can leave the optional language box off. To install the template, use the optional FTP service and close the game first. Existing translations and config are kept.
5. The installer stores the loader, not launches it. The original mod creates config.json through its own Save settings command.

## 5. Enter story mode

1. Open the compatible game (PPSA38500 / 01.002.001) and enter story mode. Wait until your character can move.
2. Return to Dashboard and confirm story mode only once the app prompts. Other game patches must be off.
3. Automatic startup is designed to select the stored v0.4b1 loader once per game process. Do not reload an already identified menu or repeatedly send the ELF if a result is uncertain.
4. Open the original TV menu using **R3 + D-pad Right**. A detected fingerprint is not proof that all hooks work; live phone controls are disabled until verified.

## 6. Explore the phone app

Mods contains searchable resource studios and a saved-settings editor. It works offline after local import. The config transfer is separate and requires the game closed. See [App guide](APP_GUIDE.md) and [configuration](V04B1_CONFIG.md). For errors, see [Troubleshooting](TROUBLESHOOTING.md).

**Validation status:** discovery, real-console menu identification and the offline build #79 resource workflow are confirmed. Full ZIP transfer, automatic startup, new studios, and FTP still need hardware/Android tests.
