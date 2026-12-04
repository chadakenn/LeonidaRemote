# LeonidaRemote v0.4.0 — in development

- Fingerprint-based compatibility profiles and a shared capability registry.
- Automatic local/runtime release recognition and offline original caching. Mods contains gameplay and favorites; support management lives in Updates.
- Local Python Update Studio for release analysis, comparison and unreviewed candidate generation.
- Signed, data-only compatibility packs with a pinned public key, independent GitHub checks, offline caching and rollback. Packs are activated separately from APK updates.
- Universal favorites from PR #3, preserving existing saved items and sharing verified animation/object identities across compatible releases.
- Verified v0.5b vehicle-part records, retained garment/outfit identities, and original weapon/paired-animation/patch options.
- Player MP3 library management with bounded audio validation, unique staged files and integrity checks. Playback remains in the original PS5 menu.

Seven experimental v0.5b player and vehicle settings have compiled static mappings. Their physical effects are untested, and no other v0.5b gameplay command is enabled. Remote playback remains in the original PS5 menu. Static resource validation does not establish gameplay behavior. The existing v0.4b1 command adapter and permanent Android signing configuration are retained. Physical PS5 validation is pending; no v0.4.0 signed APK has been published.

# LeonidaRemote v0.3.0 Beta

Initial signed Android beta for Leonida v0.4b1.

- Automatic live category loading and God Mode under Player.
- One-tap vehicle, character, ped and weapon actions.
- Shared local resource import for all studios.
- Searchable vehicle, character, weapon, object, effect and teleport catalogs.
- Experimental animation, wardrobe, entity positioning and prop scale previews.
- Android audio streaming via the original AirPlay-compatible receiver.

Direct mapped commands do not require PBS. Some gameplay paths remain unverified on hardware. Scaling is temporary and native Google Cast is not supported.

Earlier debug builds signed with a different key require a one-time uninstall before installing the signed release. Uninstalling clears app-local data, not the PS5 installation. Keep the original resource archive to import again. Future updates require the same signing certificate.

[Setup](QUICK_START.md) · [Known issues and troubleshooting](TROUBLESHOOTING.md)
