# Regenerate the README screenshot gallery

Use the private PS5 Test APK and an Android emulator with ADB. The capture script uses Android's UI hierarchy text and content descriptions as selectors, waits for expected screen text, captures through `adb screencap`, and writes optimized JPEG files. It does not clear application data. It reports each missing screen and exits nonzero if a capture fails.

From the repository root:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\tools\Capture-ReadmeScreenshots.ps1 `
  -ApkPath .\artifacts\private-testing\LeonidaRemote-v0.6.0-rc-ps5test.apk `
  -OutputDirectory .\screenshots
```

The script detects the only ready ADB device. Pass `-DeviceSerial emulator-5554` when more than one device is connected. Pass a local `-OriginalZipPath` to import an additional reviewed original for version-specific screens; its temporary emulator copy is removed after import. Do not commit the original archive. Use `-SeedSyntheticData` on a clean demo install to add a synthetic Community Studio example. Existing community data is retained.

The screenshot set is portrait and uses the device's current resolution and density. Use the same AVD and display settings for each release gallery. The checked-in gallery is from the `LeonidaRC_Clean` API 37 AVD at 1344 x 2992 and 360 dpi. The synthetic invitation uses session ID `424242`; it does not represent a real player or connection. The Community Studio preview is synthetic XML. Screenshots must be visually checked for dialogs, keyboards, personal data, console addresses, session credentials, or unrendered content before merging.

Current captures are linked in the README under Getting Started, Gameplay and Customization, ViceOnline, Community Studio, and Universal Compatibility. The automation result JSON lists captured and failed screen names.
