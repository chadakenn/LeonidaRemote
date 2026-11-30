# Console transport smoke test

This is a read-only test payload, not a working mod bridge. Build using the PS5 Payload SDK v0.50 release (https://github.com/ps5-payload-dev/sdk/releases/tag/v0.50). With the SDK extracted, set PS5_PAYLOAD_SDK to its root and run make -C native ps5. The expected output is native/build/LeonidaRemote-probe.elf.

For loaders that do not pass arguments, the wrapper reads a user-created /data/leonidaremote/token.txt containing one random URL-safe token, 24-128 characters. Use a fresh high-entropy token, never reuse your account passwords, and keep the file private. Missing or invalid configuration prevents startup. With this explicit configuration it listens on port 8765 on the LAN. Only use an isolated trusted local network; HTTP is not encrypted, never forward this port. Stop the payload using the loader or reboot after testing.

First test independently of Leonida and GTA; then check coexistence. Pair the Android client with the console address, port 8765 and the token. GET /api/v1/status should return mode native-probe, adapter_ready false, ps5_connected false. The latter indicates no verified game connection, not a broken HTTP transport. Commands must return HTTP 503. No game access or mod state verification implemented.

Host tests: make -C native test; six tests passed locally. Console startup wrapper also compiles on host. SDK cross-build and physical console test are still pending. Existing menu stays untouched. Do not label this build a functioning mod controller.
