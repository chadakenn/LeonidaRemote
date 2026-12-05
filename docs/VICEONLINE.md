# ViceOnline Hub

Open Mods → ViceOnline Hub. Basic features work offline without an account. The original v0.6 changelog describes private, password-protected sessions with **two players**, no public session browser, and an experimental story-world experience.

Host a session on your PS5 using Misc Menu → ViceOnline Menu. Enter its displayed session ID into the app and share the invitation with one friend using Android's share menu or the generated QR. Send the password separately through a private channel. The app stores no session password and includes no console IP address in invitations.

Join a friend by opening their invitation, entering their session ID, or selecting a QR image. Review the ID, then follow Show PS5 steps to enter it and the privately received password in the original menu. Opening a link, scanning a QR or saving a note never joins a session or transmits to the console.

The app-owned invitation format is `leonidaremote://vice/join?v=1&id=123456` (synthetic example). It contains only a decimal ID. The parser rejects other hosts, paths, versions, fragments, credentials, duplicate/extra query fields and encoded ambiguity. IDs are bounded to unsigned 32-bit decimal values, matching the independently checked original log format `session %08x`; actual acceptance and availability must still be confirmed in the original menu. Links require canonical decimal IDs. These are custom Android deep links, not verified HTTPS App Links or the original networking protocol. Install the app before opening them. Other apps could register a custom scheme; never include secrets in a link.

Local friends are display-name notes, not network identities. Recent players are explicitly recorded by you, not detected online. Saved sessions keep a label, ID and local record timestamp for reconnect reference; session existence and availability remain unknown. Records survive normal app restarts in app-private storage. Backups are disabled. Removing a friend/session or clearing recents affects only this phone.

QR scanning currently reads an image selected through Android's picker. Live camera scanning is not implemented. QR image size and decoded dimensions are bounded. QR content uses the same strict invitation parser as deep links.

Connection status explicitly remains unavailable. There is no validated implementation for automatic host/join/leave, mobile keyboard forwarding or live chat. The keyboard helper prepares/copies an ID or chat draft only; copying does not send text to PS5. Confirm results in the original session screen. The original's two-player restriction remains authoritative.

`ViceDirectoryService` defines a future opt-in friends/invitation provider, separate from local storage. `ViceConsoleIntegration` defines future status, entry and chat adapters with no production implementation. Before enabling either, require documented author-supported interfaces, explicit capability checks, runtime identity and validation of actual results. Do not infer integration from internal menu labels, memory offsets, discovery traffic or the unrelated PC web renderer. No matchmaking endpoint, public directory, telemetry or account flow is enabled.
