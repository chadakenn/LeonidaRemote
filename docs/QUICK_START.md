# First-time PS5 setup

Return to the [README](../README.md). This guide documents the intended Android-first setup and distinguishes implemented features from hardware-verified behavior. It does not install or supply a jailbreak, a game, or Leonida itself.

## 1. Prepare your console and phone

Use a PS5 you control, a firmware-compatible jailbreak/autoloader, a compatible game you are authorized to use, and a trusted private network. Keep the PS5 and phone on the same local network (the PS5 may use Ethernet and the phone Wi-Fi). Do not use a public network or port forwarding.

Check the exact PS5 firmware in system information. Follow the instructions for your existing, firmware-compatible jailbreak and autoloader; do not update firmware solely to use this app. A debugger supporting a firmware does not guarantee that a jailbreak or a particular game build works on it.

Reference components:

| Component | Reference release | Purpose |
| --- | --- | --- |
| elfldr | [v0.28](https://github.com/ps5-payload-dev/elfldr/releases/tag/v0.28) | Persistent payload loader |
| PLDManager | [v0.6.3](https://github.com/itsPLK/ps5-payload-manager/releases/tag/v0.6.3) | Store, manage and load payloads |
| ps5debug-NG | [1.3.3](https://github.com/Pharaoh2k/ps5debug-NG/releases/tag/1.3.3) | Read-only diagnostics transport, protocol 1.3 |
| Leonida | Original v0.3 beta or v0.4b supplied by the user | Story-mode menu |
| LeonidaRemote | Development APK from the branch's Actions workflow | Android companion |

The only game identity currently pinned in the client is PPSA38500 / 01.002.001. Do not assume that other title IDs, game versions or payload versions are compatible.

## 2. Start the jailbreak and persistent loader

1. Start your usual compatible jailbreak on the console using its own documented instructions.
2. Ensure the persistent ELF loader is running. A supported autoloader may already handle this. The initial exploit's loader and the persistent elfldr service are different; the persistent service normally listens on TCP 9021. Refer to the [elfldr v0.28 instructions](https://github.com/ps5-payload-dev/elfldr/tree/v0.28#quick-start) if you need to bootstrap it.
3. Complete any other prerequisites required by your own existing console/game setup before opening the game. Do not install additional game-code patches alongside Leonida just to make this app work.

## 3. Start PLDManager and configure the autoload list

Follow the [PLDManager installation instructions](https://github.com/itsPLK/ps5-payload-manager/tree/v0.6.3#installation). Its documented setup uses a compatible autoloader to start `pldmgr.elf`, or allows the manager to be started manually using an existing ELF loader.

On the console or a trusted device on the same network, verify the manager dashboard at `http://PS5-IP:8084/`. You can also open that dashboard inside LeonidaRemote once connected.

For the intended everyday boot sequence:

- Arrange for the existing loader and PLDManager to start following your autoloader's documentation.
- In PLDManager, install the correct ps5debug-NG 1.3.3 ELF from its upstream release if it is not already stored. Enable autoload and add the debugger to the appropriate startup list so it starts before the game.
- Keep any firmware-specific prerequisites in the order required by their own documentation. Leave the existing working configuration intact unless you know a change is required.
- Do not add Leonida to boot autoload. Keep only one copy of the debugger running; do not configure both your underlying autoloader and PLDManager to start it a second time.
- Save the manager's settings, verify the configured list, and confirm the debugger answers on port 744 before opening GTA VI. Use a known-good autoload delay suitable for your console rather than an invented fixed delay.

PLDManager's dashboard controls its own autoload configuration; LeonidaRemote does not replace your jailbreak or its boot configuration. The app's built-in manager view is new and still needs a hardware test.

## 4. Install and connect LeonidaRemote

1. Open the [Android debug APK workflow](https://github.com/chadakenn/LeonidaRemote/actions?query=branch%3Afeature%2Fleonida-v04b). Select a successful run for the desired commit.
2. Download its `leonida-remote-debug-apk` artifact, extract the ZIP, and install the APK. Android may ask you to allow installation from the app that opened the file. Install only builds you trust; the debug APK is not a public signed release.
3. Connect the phone to the same trusted network as the PS5. Open LeonidaRemote.
4. In **Setup**, tap **Find my PS5**. On first open, the app attempts debugger discovery; the manual search also falls back to a bounded local PLDManager search when debugger discovery returns no results. Select the discovered address and tap **Save and connect**.
5. If discovery fails, select **Enter IP manually**, enter the console's IPv4 address from network settings, then tap **Save and connect**.
6. Check **Connection status**. PLDManager and the debugger have different roles. A reachable manager can store files even if the game and debugger are not yet running.

The manual manager-only discovery fallback is limited to Wi-Fi subnets with at most 254 usable addresses. Discovery and the manager dashboard require a real local connection, not mobile data from a remote location.

## 5. Upload the original Leonida payload

1. Obtain your original compatible Leonida ELF from its authorized source and save it on the Android phone.
2. Open **Payloads > Upload ELF to PS5** and pick the ELF from Downloads or another folder.
3. The app stages the file, checks its ELF header, and requests storage through PLDManager. It shows upload progress and refreshes the manager's list to identify the new slot. The current upload limit is 128 MB.
4. Check that the file appears in the stored list or the manager dashboard. A duplicate filename uses keep-both rather than replacing the old file. A response without a verified new slot is not proof of storage; check the list before retrying.
5. Use PS5 storage for the normal automatic-startup workflow. If multiple Leonida entries exist, select the correct entry in Payloads. The app recognizes the supplied v0.4b fingerprint and prefers its matching stored filename when the imported file is retained.

Uploading **stores** the ELF. It does not execute the menu or add it to autoload. Do not switch to direct-send mode merely because a storage request fails. Native upload is implemented but not yet confirmed end-to-end on the PS5.

## 6. Start the game and menu

1. Confirm your debugger is already running, and disable other game-code patches that could conflict with Leonida. Do not use a second debugger/menu copy.
2. Launch the compatible game and enter offline story mode. Wait until you can control your character.
3. Open **Dashboard** in LeonidaRemote. The startup checks wait for the matching title and game version.
4. When prompted, tap **Confirm and continue** only after story mode is controllable and other game patches are off.
5. The app is designed to launch the selected stored Leonida payload once for that game process. Return to the TV and verify the original menu actually opens using the menu author's controls. If the original menu is already running, the app should identify it rather than launch it again.
6. If the menu is not verified or a launch result is uncertain, stop and troubleshoot. Do not repeatedly send the payload.

For v0.3 beta, read-only fingerprint and hook activity checks have passed on real hardware. For v0.4b, menu recognition code exists, but the new hook counters and God Mode state mapping are not verified. The app will not treat v0.3 addresses as v0.4b fields. You may see v0.4b identified with hook validation unavailable; this is expected at this stage.

The original PS5 menu remains usable independently. Phone mod switches remain unavailable until their actual remote operations are validated.

## 7. Everyday use after setup

Start your known-good jailbreak/autoloader, confirm PLDManager and ps5debug are running, open the compatible game and story mode, open the Android app, and confirm story mode when prompted. The app remembers the saved console address. It should not send another copy of an identified menu.

Use **Dashboard > Payload Manager** or **Payloads > Open Payload Manager** for the embedded console dashboard: edit autoload order/delays and manager settings using the manager's own UI. Use the app's native Upload ELF button for file transfers. The manager page restricts external navigation and does not provide browser file-picker access.

See [troubleshooting](TROUBLESHOOTING.md) for recovery and [Android development](../android/README.md) for builds.
