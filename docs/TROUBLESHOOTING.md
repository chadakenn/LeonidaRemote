# Troubleshooting and validation

[First-time setup](QUICK_START.md) · [README](../README.md)

## Connection and discovery

| Symptom | Check |
| --- | --- |
| Find my PS5 says connect to Wi-Fi | Join the same trusted LAN as your PS5. The app does not discover your home console over cellular data. |
| No console found | Confirm the console is awake, the appropriate services are running, and Wi-Fi client isolation is off. Try manual IPv4 entry. Manager-only discovery is a bounded fallback, not a universal network scanner. |
| PLDManager found but debugger missing | Start the configured compatible debugger before launching the game. You can still manage stored payloads through the manager. |
| Manager dashboard will not open | Check PLDManager is running on the saved address and port 8084. The in-app dashboard verifies the manager on the current Wi-Fi before opening. Try Open in browser if that verification fails. |
| Debugger timeout | Avoid simultaneous debugger clients. Recheck the local connection and use Diagnostics; a timeout is not proof the menu is absent. |
| Wrong game version | Use the exact supported title/build. Do not bypass the fingerprint or title/version checks. |

Services: UDP 1010 debugger discovery, TCP 744 debugger, HTTP 8084 PLDManager, TCP 9021 persistent ELF loader. The development HTTP bridge uses TCP 8765 and is not needed for ordinary app use. Do not forward any of these to the internet.

## Upload and startup

- Upload ELF to PS5 stores files using PLDManager. It is not a direct execution request. A 100% progress indicator means bytes were sent; the refreshed inventory must identify a new stored slot before the UI reports verified storage.
- A duplicate filename is kept alongside the existing file. If an upload result is uncertain, check the actual manager list before retrying. Select the correct version explicitly if needed.
- A payload launch response, a process name or a reachable TCP port does not prove the menu is running. Look at the original menu on the TV and use the supported read-only diagnostics.
- If the game is in a loading screen or the character is not controllable, do not confirm story mode.
- If the menu fingerprint check fails, do not reload the payload repeatedly. A mismatched signature can indicate an unsupported build or other changes. Restart the game or use your existing recovery procedure only when necessary.
- The app's automatic launch is intended to prevent duplicate loads; the full clean-boot workflow is still awaiting hardware validation. Do not use a separate autoload entry for Leonida or manually launch it concurrently.
- Only the original v0.4b1 loader is supported. Use Install from ZIP for the release archive; use the standalone ELF picker only for extracted ELF files. Older stored filenames are excluded from automatic startup; other payloads remain untouched.

## Offline resources and ZIP

- ZIP verified while on 5G is expected. Actual PS5 installation needs the same local network.
- If the ZIP is rejected, use the original v0.4b1 package, not an altered loader or language file.
- If the package was imported on build #79, select it once more to create the newer persistent cache. The saved ELF is restored separately.
- If Vehicle Studio shows a class count but no names, the missing names require the running game to resolve them. This is not a failed import.
- All menus groups are provisional. Search labels or expand the group; the screen cannot apply mods.

## Diagnostic checks

Open **Setup > Diagnostics** and tap **Identify menu**. A matching v0.4b1 fingerprint was observed on a real console. Identification does not prove hook health or live mod state. If an older menu is detected, the app refuses another automatic launch. Older hook sampling and God Mode validation have been removed from the active diagnostics interface. Prior research is preserved in the [archived snapshot](https://github.com/chadakenn/LeonidaRemote/tree/c3bab17425b9799211546ad5a7f5611afacc4240).

For the documented saved settings, see [configuration instructions](V04B1_CONFIG.md). Direct FTP transfer remains experimental and requires the game to be fully closed.

## Reporting issues

Use the repository's [Issues page](https://github.com/chadakenn/LeonidaRemote/issues) when it becomes available to testers. Include:

- APK workflow run and commit SHA
- PS5 firmware, jailbreak/autoloader name, debugger and manager versions
- game title ID and app version, Leonida version
- action performed, expected and actual result
- exact error text and whether the original TV menu works
- screenshot or sanitized diagnostic report if available

Remove IP addresses, credentials, pairing tokens, personal information, and unrelated files before posting. Do not attach game dumps or third-party payloads. If a feature is marked unavailable, that is intentional until the corresponding integration has been validated.
