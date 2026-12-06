# Independent ViceOnline integration

Experimental phone → private TLS companion → existing debugger → original ONL1 mailbox. The original v0.6 loader owns authentication, multiplayer networking and the two-player restriction. No executable is patched. Physical PS5 operation is unverified.

## Research

This development file was missing at starting commit `b531b57`. Existing ViceOnline, compatibility, v0.6 resource/integration reports and original archive documentation were reviewed. Private originals, disassembly, Ghidra databases and evidence remain outside Git under `~/Documents/Leonida-Resources/viceonline-analysis`.

Original CHANGELOG documents private password sessions and two players. CONFIG does not store session state/passwords. FTP transfers files only; the PC web renderer is not a ViceOnline API. Existing virtual-pad routes target v0.4b1, not verified v0.6 keyboard input. Existing v0.6 mod guards require no ViceOnline session and remain untouched.

REA MCP tools were absent from this agent session. Cached `rea-agents@6.8.0` CLI doctor found aligned Codex registration, 229 advertised MCP tools and 175 CLI commands; this does not prove a live MCP connection. No registrations were changed or engines installed. With process-local `GHIDRA_INSTALL_DIR`, installed Ghidra 12.1 passed backend checks. REA Windows Ghidra P0 nevertheless rejected ELF (`target_format_unsupported`: PE/raw6502 only). Hopper is unsupported here; IDA/Kuna are unconfigured; available JADX is irrelevant to native ELF.

REA `inspect-native-exports` inspected the exact extracted menu. Parent Evidence `ev_bf9759d746a7973c19db21138b912a9459dfdbf31c196e1b6d7075e864a9c6c8` reports three memory-helper exports, not a public ViceOnline ABI. Exports do not establish runtime reachability. The failed REA deep-analysis attempt generated no pseudocode Evidence.

Direct Ghidra headless fallback imported the menu and decompiled the ONL1 producer/getter, corroborating Capstone/pyelftools dataflow. Its analysis image base `0x100000` is synthetic, not a runtime load base. Loader symbols `ol_tick`, `ol_status`, `ol_finish`, `ol_flush` and `hb_install` supplied consumer/state evidence. These are static findings, not observed console execution.

`tools/verify_viceonline.py` reproduces exact digests, nine relocation-free code windows and opcode dispatch, emitting metadata only. Original loader SHA-256: `c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0`. Embedded menu: `3c08933dc6c2945386f8c0bc01f639c0fb9bea43d670e6ebad1486fc06fb1e76`. No original bytes, session service endpoints or private credentials are committed.

## Contract and implementation

ONL1 v1 requests use odd staging, then even publication. The loader double-reads and validates the sequence. Operations are 1 (name), 3 (create), 4 (authenticated join), 5 (leave). Listing/op2 is unused. Name is 23 bytes plus NUL; password is at most 16 raw bytes; original player limit is two. Name follows the original Session name UI and also supplies the local display nickname. It is not an independently configurable nickname/title pair. Host/join do not require the unrelated resource pointer, which is preserved.

Original phases 4–7 establish authenticated session membership, not peer gameplay connectivity. Roster count includes the local player, so a solo active host reports one. ID is exposed only for active membership. These facts are checked statically; actual service availability remains unknown.

`vice_runtime.py` checks debugger 1.3, exact foreground game/build, mapping protections, menu identity/producer and separate loader consumer fingerprints. Discovery considers at most 256 processes and 256 executable mapping starts and requires one matching consumer. It does not guess process names or scan address spaces. Nonstandard/split mappings or inaccessible consumer processes fail closed. Consumer identity and helper pointer are pinned for this companion lifetime. Every write refreshes mappings and rechecks code/foreground. Only sequence/arguments/name/password fields are writable; status and executable bytes are read-only.

`vice_mailbox.py` requires stable status, advancing heartbeat, idle sequence, ownership, matching acknowledgement and completed original result. Host submits name then create. Host/join additionally require an actual active ID, matching the requested ID for join. Leave requires observed exit. Acknowledgement alone is not connection success. Competing requests, timeouts and interruptions block further writes. Unknown roles after a companion restart are not guessed. An original-controller request can race external writers: the original seqlock is not an interprocess compare-and-swap lock. Keep its menu closed and use a single writer.

`vice_companion.py` provides token-authenticated HTTPS, private literal IPv4 binding, one fixed console target, bounded bodies/workers, strict fields and UUID deduplication. Request identity retains keyed digests, not passwords. Unknown outcomes latch mutations off. Access/exception logs are suppressed; response messages are fixed. The existing debugger itself remains unauthenticated and must stay on the trusted isolated LAN; the companion is not a generic debugger proxy.

The Android client pins exact certificate SHA-256, checks validity and normal IP hostname/SAN validation, disables proxies/redirects/retries and bounds responses/timeouts. Pairing/passwords remain in memory; password arrays are cleared, although JSON/HTTP string allocations do not guarantee forensic RAM erasure. No password enters saved state, records, logs, links or QR codes. UI operations are explicit, with join confirmation and no automatic polling/retry. Existing invitation/friends/history and six navigation tabs remain.

## Install companion

Use Python 3.10+ on a private-network computer. Exact original v0.6 and debugger access must already run on PS5; no new console payload is installed from this branch. Keep original menu closed while controlling sessions from the phone.

Create a private folder **outside Git**, save `secrets.token_urlsafe(32)` to a private token file, and create a TLS certificate/key with OpenSSL. Replace this synthetic IP with the computer's actual private IP:

```text
openssl req -x509 -newkey rsa:3072 -sha256 -nodes -days 30 -keyout companion.key -out companion.crt -subj "/CN=ViceOnline companion" -addext "subjectAltName=IP:192.168.1.20"
openssl x509 -in companion.crt -outform DER -out companion.der
```

Use SHA-256 of `companion.der` as the pin (PowerShell `Get-FileHash -Algorithm SHA256 companion.der`). Restrict key/token files to your user. Allow only your phone on the private firewall port. From the worktree, with actual private addresses/paths:

```text
python -m tools.vice_companion --host 192.168.1.20 --port 8766 --certificate /private/companion.crt --private-key /private/companion.key --token-file /private/pairing-token --console 192.168.1.30
```

In Online → Private companion setup, enter `https://<computer-private-IP>:8766`, the token and DER SHA-256, then pair/check status. Omitting `--console` leaves operations unavailable. Never port-forward either service. Do not place private values in screenshots or PRs.

## Qualification

Test results and private APK identity are recorded in `VICEONLINE_VALIDATION.md`. Controlled fixtures never contact the original session service. Host Windows loopback TLS was intercepted by Avast certificate replacement: strict pin/CA verification correctly failed. Production TLS context/SAN checks use controlled MemoryBIO, Android pin checks use a synthetic certificate, and request/state tests use explicitly controlled transports. This is not successful end-to-end pairing. No security setting was disabled.

One PS5 is sufficient to test runtime discovery, create once, compare returned ID with the original display, invitation privacy, status and leave. Test interruption without a second create, runtime mismatch refusal and name display. Two PS5s are needed for rejected/correct passwords, ID matching, both QR paths, explicit join, the two-player limit, peer disconnect, leave and reconnect. Verify pinned TLS on the actual phone/network without interception.

Chat/mobile keyboard, live nickname edits, ping, join/leave notifications, world/friendly-fire settings and teleport stay disabled: complete qualified request/result contracts are not implemented. Physical console mapping/discovery, service availability, actual membership and peer gameplay remain unverified. None is replaced by a simulated success.
