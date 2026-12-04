# Android polish pass

This branch preserves the previous v0.4b branch. It adds:

- Android Share target for binary/ELF MIME types; the user confirms the destination before a shared file is uploaded. The existing native picker still starts the storage upload directly.
- Saved console IP list and per-console recent confirmed upload history. No automatic switching to another discovered console.
- Wi-Fi subnet checks for setup, startup and file transfer; lightweight foreground-session monitoring after readiness, with retry on disconnect. Keep duplicate-launch protection and clear story confirmation on loss of the session.
- A GitHub stable-release version check. Private repositories return no public release; the app never embeds credentials or installs APKs automatically. Users open the official releases page. A signed distribution workflow and public release must be decided by the maintainer.
- Shareable sanitized diagnostic summary (not raw logs).
- Search all catalog mods and sort favorites first, including quick actions.
- Refreshed vector icon and Android 12+ splash theme.
- Partial v0.4b offline audit in [V04B_RESEARCH.md](V04B_RESEARCH.md).

All changes require compilation, UI checks and relevant console validation. No release is published and no live mod fields are enabled.
