![LeonidaRemote city skyline and car header](android/app/src/main/res/drawable-nodpi/header_city.jpg)

# LeonidaRemote

**An independent Android companion for the original Leonida PS5 story-mode mod menu.**

Manage payloads, discover your PS5 on Wi-Fi, view the console's Payload Manager dashboard, and explore the original menu's features from your phone. No PC is needed for the intended everyday workflow after initial console setup.

> **Development preview — not a finished remote mod controller.** The v0.3 beta read-only identification and hook activity checks have passed on a real PS5 and Android phone. v0.4b identity support is implemented, but its hook fields and actual mod activation still require console validation. A successful build or payload upload does not prove a mod works.

## Screenshots

![Actual Android screenshots of Setup, Dashboard, Payloads, Mods and Updates](docs/images/android-screenshots.webp)

*Current Android interface, captured while disconnected from the console. Screens are shown as a compact gallery; unavailable mod controls are intentional.*

## Getting started

- [Download a development APK](https://github.com/chadakenn/LeonidaRemote/actions?query=branch%3Afeature%2Fleonida-v04b): open a successful **Android debug APK** run and download the `leonida-remote-debug-apk` artifact. A GitHub sign-in and repository access may be needed. Extract the ZIP and install the APK on Android 8.0 or newer. This is not a signed public release.
- [Full PS5 setup and loading order](docs/QUICK_START.md): start here if setting up a console for the first time.
- [Troubleshooting and validation](docs/TROUBLESHOOTING.md): connection problems, payload uploads, versions and diagnostics.
- [Android development](android/README.md): build the APK and run the protocol tests.

## At a glance: the loading order

```text
Firmware-compatible jailbreak
        |
        v
Persistent ELF loader (elfldr, TCP 9021)
        |
        v
PLDManager (HTTP 8084)
        |
        v
ps5debug-NG (TCP 744)
        |
        v
Compatible game -> Story mode -> Character controllable
        |
        v
LeonidaRemote -> Confirm and continue -> Original Leonida menu
```

If your existing jailbreak/game setup needs additional compatible runtime components, follow those components' own instructions and complete them before opening the game. They are not universal LeonidaRemote dependencies. **Do not put Leonida in boot autoload.** It must wait for the compatible game and story-mode confirmation. Do not start a second copy of a running debugger or menu.

On the same trusted Wi-Fi network, open **Setup > Find my PS5**, select your console and tap **Save and connect**. In **Payloads > Upload ELF to PS5**, select your original Leonida ELF. When the game is ready, return to **Dashboard** and confirm story mode. The app is designed to launch the stored menu once per game session and avoid launching a second copy.

## Compatibility and current status

| Component | Version / requirement |
| --- | --- |
| Android | 8.0+ (API 26); native Kotlin / Jetpack Compose |
| PS5 jailbreak | User-provided, compatible with the console firmware |
| Persistent ELF loader | elfldr v0.28 pinned; port 9021 |
| Payload Manager | PLDManager v0.6.3 reference; port 8084 |
| Debugger | ps5debug-NG 1.3.3 pinned, wire protocol 1.3; port 744 |
| Game profile | Title PPSA38500, app version 01.002.001 |
| Leonida v0.3 beta | Read-only menu identity and hook activity verified in a console test |
| Leonida v0.4b | Separate identity profile implemented; hardware confirmation and hook/state mapping pending |

| Feature | Status |
| --- | --- |
| Android interface | Installed and viewed on a real phone |
| Read-only v0.3 game diagnostics | Console test passed |
| Native ELF storage upload | Implemented; end-to-end transfer test pending |
| PS5 discovery | Implemented; on-network discovery test pending |
| In-app PLDManager dashboard | Implemented; live settings/autoload test pending |
| Automatic Leonida startup | Implemented; full clean-boot validation pending |
| v0.4b recognition | Implemented; live verification pending |
| God Mode / other remote mod actions | Not validated or ready for general use |
| Static menu browser and studios | Browse-only; some libraries require imported resources |

## Important

Use only on a console you own or are authorized to manage, with a lawfully obtained compatible game and payloads. Intended for offline story mode only. Never expose PS5 payload services or the development bridge to the public internet. Keep backups of your saves. This repository does not supply a jailbreak, game dump, third-party ELF, or game assets.

This project is independent and is not affiliated with the Leonida author, Sony, or Rockstar. Original payloads remain the property of their respective authors.

## Upstream projects

- [PS5 Payload Manager](https://github.com/itsPLK/ps5-payload-manager)
- [ps5debug-NG](https://github.com/Pharaoh2k/ps5debug-NG)
- [elfldr](https://github.com/ps5-payload-dev/elfldr)

Historical Python simulator and integration research remain in the repository for developers; they are not required for the Android companion. See [integration notes](docs/integration.md).

## Release readiness

This branch is a development preview. Before a public release, confirm the full console workflow, finish version-specific live control validation, audit third-party asset permissions, choose a distribution license, and produce a properly signed APK. Do not interpret screenshots or CI results as proof of remote mod functionality.
