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
