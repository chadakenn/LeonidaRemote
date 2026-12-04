# Read-only God Mode observation

> **Historical development research.** The active Android app supports Leonida v0.4b1 only. Do not use the older v0.3 offsets, tools or profile as a current installation guide. Start with the [project README](../README.md) and [beginner setup](../docs/QUICK_START.md). These original notes are retained for reproducibility, not current hardware support.

Use only with your own console in story mode on a trusted isolated LAN. No writes, injections or function calls are implemented. Do not expose the debugger service to the internet.

The v0.3 beta loader's IMAGE log format has been checked in disassembly: the first address is assigned to A_IMG. The observer uses a fresh loader.log to obtain the current PID/title and image base. Three SHA-256 code-window checks from the original embedded menu are required on every sample; foreground identity and game version 01.002.001 must match before and after reading. The data layout is a hypothesis until checked live. No raw third-party binary bytes are distributed.

Static analysis identifies requested God Mode, its internal tracking flag and a candidate temporary ped-mode override (g_pdK.0). peds_tick saves, clears and restores g_sGod, so blind writes are inappropriate. Internal tracked state is not independently proven invulnerability. Vehicle repair clears its request in script_hook; that is not necessarily proof of success.

Obtain a fresh /data/leonida/loader.log and optionally menu.log from the PS5 with your existing FTP setup after Leonida is loaded. Keep the game running. On a computer connected to the same LAN, run:

    python tools/observe_leonida.py PS5_IP loader.log --samples 30

Manually switch God Mode OFF, ON, OFF during the samples with several seconds between transitions. Avoid other mods and patches. Capture the JSON lines. Stop if the observer rejects the build, signature or session; do not weaken the checks. If the log format or reported app version differs, collect evidence first. No Android changes needed yet.

Protocol reference: https://github.com/Pharaoh2k/ps5debug-NG/blob/master/PROTOCOL.md . Requires protocol 1.3 and foreground metadata support. The actual installed debugger and console behavior remain untested.

Local checks passed against the supplied ELF and a fragmented mock debugger response: code hashes, log parsing, snapshot, signature mismatch fail-closed, missing image rejection. Physical console test pending. No mod command is enabled.
