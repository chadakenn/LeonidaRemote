# Before sharing a public release

This checklist tracks release readiness; it is not a promise that every item has passed.

- [x] Android development APK builds have passed for earlier commits.
- [x] Android UI screenshots collected.
- [x] Original v0.3 beta menu identified on real console from Android.
- [x] Original v0.3 beta hook activity confirmed from Android.
- [ ] Verify the final branch APK and repeat the clean install.
- [ ] Test auto-discovery with debugger running and PLDManager only.
- [ ] Upload a new ELF using Android; confirm storage, duplicate keep-both behavior and interrupted-transfer recovery.
- [ ] Open the manager dashboard in-app; test editing/saving autoload order and delays, then verify on the console.
- [ ] Test a complete clean-boot sequence with automatic startup, no duplicate debugger/menu launch, app restart, Wi-Fi loss, and game restart.
- [ ] Verify v0.4b menu identity on hardware; map and validate its own hook/state fields.
- [ ] Validate manual God Mode state transitions and any proposed remote activation independently; verify applied game effect rather than only request state.
- [ ] Validate every advertised live feature before enabling it.
- [ ] Review repository history, bundled artwork, third-party resource permissions and local data for public distribution.
- [ ] Choose and add a project license with the maintainer's approval; retain all applicable upstream notices.
- [ ] Configure signed release APK/versioning and a reproducible release workflow.
- [ ] Publish a changelog and verify download/setup/troubleshooting links.
- [ ] Review release notes for accurate supported firmware, game and menu versions. Do not claim broader compatibility based solely on upstream firmware lists.
- [ ] Decide when to make the repository/release public. Until then leave access unchanged.
