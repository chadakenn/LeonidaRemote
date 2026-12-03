# Single beta release workflow

The maintainer requests one consolidated APK, followed by issue-driven fixes. Do not request an APK install for every mapping.

Current code: God Mode with confirmed phone state readback; 44 additional typed settings (build #103 passed CI); offline resource browsers; native local radio sender and consent-based Android playback capture, plus external sender handoff; user-reviewed issue drafts. New UI requires CI and hardware checks. No public release or feature-complete designation yet.

## Remaining release scope

- Full v0.4b1 menu hierarchy and typed actions with original game-thread execution context.
- Character/model/outfit selection, vehicle spawning, weapon selection, animation playback, teleport, time/weather, remaining sliders and choices.
- Confirm actual effects, not only requested values. Do not convert unknown descriptors into arbitrary writes or invoke original functions from an arbitrary thread.
- Native Android sender compatibility with original receiver; external sender is the initial test path, not native casting.
- Regression checks for disconnect, restart, duplicates, and original-menu coexistence.
- Single versioned APK after the outstanding implementation is complete; bug reports through the app or GitHub, with user-reviewed repro steps and build ID.

Optional interim full-menu navigation: the separate [PBS-Payload](https://github.com/seregonwar/PBS-Payload) provides a browser viewer with virtual controller support. Its README lists a 12.20 firmware profile but controller hardware validation is incomplete. The companion links to the viewer only when the user already installed and started PBS. No auto-deployment, bundled ELF or claim of compatibility. This is not the direct feature parity target.

## Indexed catalog and optional native controller

Reopened the original ZIP and independently checked the pinned loader SHA-256. The indexed table begins at menu RVA 0x62890 and contains 182 slots before the first descriptor at 0x633f0. 55 static pages contain 751 rows; 14 other slots have a nonzero count and no static pointer, 113 have neither. All static row label relocations and submenu IDs were checked. The app now follows submenu targets rather than merging adjacent rows; dynamic lists are not fabricated.

The optional Original menu controller page sends explicit button pulses to a separately running PBS instance. HTTP framing and ownership were checked against [PBS source](https://github.com/seregonwar/PBS-Payload/blob/d389234f15ee0fab36a586f482927853d44ebd60/payload/src/common/http/controller_routes.h). A session is limited to the confirmed Wi-Fi subnet, no retries or auto-deployment; it releases on page/app exit, with the backend's own inactivity timeout as fallback. This lets the user navigate the original TV menu if the backend works. Requires hardware validation.

The new static-action navigator identifies 227 eligible action routes out of 229 static action entries. It checks the original menu fingerprint, cursor, page and selected row, then sends a single explicit activation through PBS. It requires ps5debug and PBS, and remains hardware-unverified. Dynamic studio item selection and direct game-native invocation are still outstanding.

The radio now accepts supported local audio formats and implements Android playback capture (Android 10+, explicit OS consent, foreground service). Audio compatibility is unverified; applications can prohibit capture. Synchronization, retransmission and artwork remain outstanding.
