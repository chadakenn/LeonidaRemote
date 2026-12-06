# ViceOnline

Online remains between Mods and Updates, with the existing purple/cyan theme. Friends, recent players, reconnect notes, sharing, image/camera QR scanning and deep links are preserved.

This private candidate adds an **experimental local companion** for exact original Leonida v0.6. Host, join, leave and status use its original ONL1 mailbox and multiplayer implementation. Automated fixtures and original-artifact checks pass; **physical PS5 and multiplayer behavior are unverified**. No executable code is patched and no matchmaking, NAT traversal, relay or authentication protocol is recreated.

## Connect

A private-network computer runs the Python companion while you play. It needs Python 3.10+, a TLS certificate with the computer's IP in its subject alternative name, and a random pairing token. Your PS5 must already run exact original v0.6 and the compatible debugger on port 744. The companion does not install those components. See [installation and qualification](development/VICEONLINE.md).

In Online, expand **Private companion setup**. Enter the computer's literal private HTTPS address including port, certificate SHA-256 fingerprint and token, then **Pair and check status**. Pairing only checks status. Credentials stay in memory; leaving Online discards them.

Both the menu producer and separate loader consumer must match compiled fingerprints, and the original heartbeat must advance. Unsupported versions, ambiguous discovery, inaccessible loader/debugger and changed helper mappings disable operations. Keep the original console menu closed while the phone owns requests; do not submit simultaneously from the controller.

## Create and join

Select **Host a session**, enter a name and private password, then **Create session**. Naming follows the original Session name operation; that buffer also supplies the local display nickname. Names allow 23 printable ASCII characters and passwords 16, without silent truncation.

Only a matching original acknowledgement, successful original result and active nonzero session ID populate the invitation field. Share that ID or QR with one friend. The original two-player limit remains fixed. Send the password separately through a private channel.

To join, enter an ID, open an invitation, scan a QR, or open a saved session. Enter the private password and explicitly confirm **Join**. Links, scans and saved notes never connect automatically. The original result must identify the requested active session before confirmation is shown. This verifies original session membership, not that another player's gameplay is working.

Use **Refresh status** for another observation or **Leave session** for an acknowledged exit. Backgrounding clears the observation. There is no automatic retry/reconnect. After an uncertain write, inspect the console before restarting the companion; repeating a command can create an unintended second request.

## Invitations and records

The app-owned format is `leonidaremote://vice/join?v=1&id=123456` (synthetic example). It contains only a canonical unsigned 32-bit decimal ID, separate from the original wire protocol. Passwords and console addresses never enter links, QR codes, logs or saved records. Zero remains accepted by the legacy invitation parser as a number, but is not an active session.

The parser rejects other hosts/paths/versions, fragments, credentials, duplicate/extra fields and encoded ambiguity. Image decoding is bounded; live-camera decoding needs physical phone validation. Friends/recent players are local notes, not online identities or detected presence. Saved sessions preserve labels/IDs, with availability unknown until observed.

Chat/mobile keyboard, in-session nickname changes, latency, notifications, world settings, friendly fire and teleport remain disabled. Copying a chat draft still only uses the phone clipboard. Manual instructions remain available without a companion.

Pinned TLS and authenticated private IPv4 access are required. Never port-forward the companion/debugger. Certificate replacement by security software must fail pairing; do not disable verification to connect.
