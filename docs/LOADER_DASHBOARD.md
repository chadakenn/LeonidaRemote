# Phone-side loader dashboard

Source: user-provided screenshot of Leonida v0.3 beta announcement. It instructs users to start ps5debug first, enter story mode and wait for character control, then send the original LeonidaLoader_v0.3_beta.elf to the ELF loader on port 9021, and wait for "Leonida Menu loaded". It warns against concurrent 60 FPS, VI-Patch and other game code patches.

## Android feature
- Import the user's own ELF via Android Storage Access Framework; persist access or copy into app-private storage. Do not bundle or download third-party payloads. Display filename, size and SHA-256.
- Use the selected PS5 address and configurable loader port (default 9021). Confirm the destination and chosen file before transfer. Determine the exact wire protocol from the user's loader documentation; port number alone does not establish protocol compatibility.
- Keep the debugger status and foreground game detection separate from story-mode readiness. Require explicit user confirmation that the character is controllable before sending Leonida. Do not automatically inject just because a game is foregrounded.
- Warn to disable other game patches; do not claim their absence can be detected.
- Display transfer progress, finite timeouts, cancel/error states, and distinguish bytes sent from verified menu loaded. Never automatically retry a payload after a partial or ambiguous transfer, or send twice in the same session without explicit confirmation.
- Optional separate debugger launcher for a user-imported file, before starting the game, with the same safety checks.
- Keep existing simulator, HTTP and diagnostics backends. Simulator must never transmit a payload.
- If the ELF loader is unavailable during gameplay, explain that it must be started and kept running; do not claim to bypass that requirement.
- Logs if needed: /data/leonida/loader.log and /data/leonida/menu.log (and menu.log.1 if present). No log retrieval assumed until a supported interface is verified.

## Acceptance
Test against a local mock receiver first, then a compatible console loader controlled by the user. Verify byte counts, cancellation, no silent resend, game readiness confirmation, and the original menu's actual success notification. Native Android implementation is pending; this document does not imply a tested transfer.
