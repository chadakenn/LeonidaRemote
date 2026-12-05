# Troubleshooting

[Quick start](QUICK_START.md) · [Home](../README.md)

| Symptom | What to do |
| --- | --- |
| App not installed when updating | Older debug APKs may use different certificates. Back up local data if available; uninstall once before the permanent-signed beta. Future releases must use the same key. |
| Empty vehicle or weapon list | Mods > Import ZIP or ELF once. Select the exact supported original loader or ZIP; no need to reinstall the PS5 mod just to browse. |
| ZIP rejected | Use the exact original supported release, not an altered file or another version. |
| Can't find PS5 | Same trusted LAN, console awake, services running, no client isolation. Try entering the IPv4 address manually. |
| Wrong game version | Use PPSA38500 / 01.002.001 with an exact supported original release. Do not bypass fingerprint checks. |
| v0.5b action unavailable | Support is partial. Browsing a catalog does not enable its remote actions. Only seven experimental live settings are mapped. |
| Compatibility update rejected | Use a verified signed pack compatible with the installed APK. Built-in support remains available offline. |
| Unknown live value | Close original TV overlay, check connection and Refresh values. |
| Request unconfirmed | Check the actual game before retrying; do not repeat commands blindly. |
| Radio plays nothing | Enable original custom station, select it in game, check receiver and Android capture permission. Some source apps block capture. Google Cast is not supported. |

Use existing compatible jailbreak and services. Never expose debugger, manager, FTP or ELF loader ports to the internet. Do not duplicate launch requests. An upload response does not prove the mod is active.

## Report a bug

Open [GitHub Issues](https://github.com/chadakenn/LeonidaRemote/issues). Include the app version/build, PS5 firmware, game title/version, original mod and debugger versions, action, expected vs observed result, and exact error message. Remove IPs, credentials, personal details and unrelated files. Do not attach game dumps or third-party payloads.
