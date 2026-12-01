# Troubleshooting and validation

[First-time setup](QUICK_START.md) · [README](../README.md)

## Connection and discovery

| Symptom | Check |
| --- | --- |
| Find my PS5 says connect to Wi-Fi | Join the same trusted LAN as your PS5. The app does not discover your home console over cellular data. |
| No console found | Confirm the console is awake, the appropriate services are running, and Wi-Fi client isolation is off. Try manual IPv4 entry. Manager-only discovery is a bounded fallback, not a universal network scanner. |
| PLDManager found but debugger missing | Start the configured compatible debugger before launching the game. You can still manage stored payloads through the manager. |
| Manager dashboard will not open | Check PLDManager is running on the saved address and port 8084. The in-app dashboard verifies the manager on the current Wi-Fi before opening. |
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
- v0.4b identification does not enable v0.3 hook counters, God Mode observation or live writes.

## Diagnostic checks

Open **Setup > Diagnostics**. With the known v0.3 beta menu running and the compatible game in story mode, tap **Identify menu**, then **Check readiness**. The raw results are `menu_identified` and `hook_activity_observed` respectively, displayed in friendlier wording. The latter means counters indicate hook activity, not that a mod has been applied.

On the original v0.3 beta, both checks passed in an actual Android-to-PS5 session. A separate manual OFF/ON/OFF God Mode validation is still pending. Keep the game in a controlled offline story-mode session. Use the original TV menu to set God Mode OFF, record a stage under **God Mode validation**, then ON and record, then OFF and record. This is read-only observation; even a matching report is not permission to enable remote writes. Do not run this test against v0.4b until its field mapping is verified.

## Reporting issues

Use the repository's [Issues page](https://github.com/chadakenn/LeonidaRemote/issues) when it becomes available to testers. Include:

- APK workflow run and commit SHA
- PS5 firmware, jailbreak/autoloader name, debugger and manager versions
- game title ID and app version, Leonida version
- action performed, expected and actual result
- exact error text and whether the original TV menu works
- screenshot or sanitized diagnostic report if available

Remove IP addresses, credentials, pairing tokens, personal information, and unrelated files before posting. Do not attach game dumps or third-party payloads. If a feature is marked unavailable, that is intentional until the corresponding integration has been validated.
