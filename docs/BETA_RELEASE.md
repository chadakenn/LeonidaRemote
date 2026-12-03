# Single beta release workflow

The maintainer requests one consolidated APK, followed by issue-driven fixes. Do not request an APK install for every mapping.

Current code: God Mode with confirmed phone state readback; 24 additional typed settings (build #88 passed CI); offline resource browsers; radio discovery and external Android sender handoff; user-reviewed issue drafts. New UI requires CI and hardware checks. No public release or feature-complete designation yet.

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

The optional Original menu controller page sends explicit button pulses to a separately running PBS instance. HTTP framing and ownership were checked against [PBS source](https://github.com/seregonwar/PBS-Payload/blob/d389234f15ee0fab36a586f482927853d44ebd60/payload/src/common/http/controller_routes.h). A session is limited to the confirmed Wi-Fi subnet, no retries or auto-deployment; it releases on page/app exit, with the backend's own inactivity timeout as fallback. This lets the user navigate the original TV menu if the backend works, not select a phone catalog row to spawn an item. Requires hardware validation. Native direct one-shot execution and native audio sender remain outstanding.

A native, local WAV-only PCM sender is now implemented in addition to external sender handoff. Audio compatibility is unverified; protected streaming-app capture, synchronization, retransmission and artwork are still outstanding. Direct native one-shot action execution remains incomplete.
