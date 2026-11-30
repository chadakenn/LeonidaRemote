# Existing debugger transport evaluation

Upstream: https://github.com/Pharaoh2k/ps5debug-NG
Protocol: https://github.com/Pharaoh2k/ps5debug-NG/blob/master/PROTOCOL.md

The upstream protocol reference describes release 1.3.3 and wire protocol 1.3. It lists PS5 firmware 12.20 as supported. The debugger already offers discovery, firmware and foreground game identification, process inspection and memory operations. Do not assume the installed debugger has all current capabilities.

## Decision
Preserve both the original Leonida loader/menu and the existing HTTP simulator contract. Evaluate a separate read-only diagnostics client against the debugger before deciding whether an additional ELF is required. A direct Android debugger backend is a possible alternative, not a verified integration. Keep the existing native probe as a fallback. Do not duplicate, fork or bundle the debugger at this stage; upstream is GPL-3.0.

## Diagnostics client scope
- User-entered console address on a trusted isolated LAN.
- Query protocol version, branding, firmware, and foreground application metadata.
- Distinguish debugger reachable, game detected, and Leonida adapter ready.
- Use bounded exact reads, finite socket timeouts, and reject unexpected lengths or versions.
- No game memory writes, debugger attach, arbitrary command forwarding or kernel operations in the diagnostics client.
- No claim of applied mod status until menu identity and applied state are independently verified.
- The debugger TCP service is on port 744, and UDP discovery on 1010. Its scan handshake is not general access control. Treat the debugger as a privileged service; never expose it to the Internet. Keep Android command dispatch restricted to known story-mode features; retain a restricted bridge if needed for security and lifecycle management.

Android work can continue independently on feature/android-app. No changes to that branch or current HTTP command API are required for this evaluation.

Live testing and supported Leonida integration remain pending.
