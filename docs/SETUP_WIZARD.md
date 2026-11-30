# First-run setup and managed payload updates

Goal: a single Android app that helps users configure their own already-jailbroken PS5 using existing compatible Payload Manager and ELF loader services. No PC required for normal setup. Do not assume every jailbreak includes the same manager or that its service is running.

## First run
1. Enter or discover the console address, confirm it with the user, and probe the installed manager's documented version/capabilities. If unavailable, explain prerequisites; do not attempt a jailbreak or silently substitute another service.
2. List console-stored payloads and show installed versus running status separately. Check ELF loader availability and ps5debug-NG readiness.
3. Build a setup checklist for the existing ELF loader, Payload Manager, ps5debug-NG, original Leonida menu, and any future independently verified optional bridge. Do not require our native probe if the direct backend suffices.
4. Offer a reviewed install plan for missing compatible components. Obtain explicit confirmation before transfers. Prefer existing files; no silent replacement or duplicate launch.
5. Download publicly authorized release assets from verified upstream sources, or import user-supplied files using Android Storage Access Framework. For Leonida, use import unless an authorized distribution endpoint is verified. Never bundle or mirror the original Leonida binary or game files. Respect each upstream license.
6. Check release identity, filename, size bounds, compatibility, and published checksums/signatures where available; distinguish a locally calculated hash from an independently verified checksum. Use HTTPS and reject unexpected sources. Store via the compatible manager's documented upload interface and refresh the installed inventory. Keep partial failures visible and retry only with user confirmation.
7. Launch the selected debugger explicitly and verify readiness. Have the user start story mode and confirm character control before enabling the separate Leonida launch button. Uploading is not execution; transfer/launch acceptance is not verified initialization.

## Updates
- User-triggered check for updates to authorized components, with installed and available versions, release notes, compatibility warnings and source links.
- Pin known compatible releases instead of automatically selecting the newest asset. Never update while the menu is in use, or automatically install or launch an update.
- Preserve the existing payload where supported, enable explicit selection of the older version, and report failures without silently retrying.
- Never update the console firmware, jailbreak, or base Payload Manager automatically. Do not install game patches alongside Leonida.
- Keep manager and debugger access restricted to a trusted isolated LAN; no Internet exposure or general arbitrary remote command interface.

## Android architecture
Use a provider interface for component metadata, import/download, inventory, and install plan; reuse the existing PLDMGR client from STORED_PAYLOADS.md, direct ELF transfer fallback from LOADER_DASHBOARD.md and read-only diagnostics backend from native/PS5DEBUG_NG.md. Simulator must never make real transfers.

Test missing/incompatible manager, already-installed component, unavailable download, hash mismatch, partial upload, duplicate install, launch failure, and cancellation using mocks. Real console testing and upstream release-source validation remain pending. This is a feature specification, not an implemented installer.
