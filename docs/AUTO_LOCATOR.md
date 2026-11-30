# Automatic menu locator

Read-only proof of concept for the exact user-supplied LeonidaLoader_v0.3_beta.elf. SHA256 3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c. The loader disassembly around main+0x1927 shows it requires the hinted image allocation to match its requested address; if different it frees a valid allocation and clears the image pointer. It then records A_IMG. This is specific to this build, not a general rule for all versions.

The locator uses foreground metadata, process map enumeration (documented ps5debug-NG wire protocol 1.3), readable/executable mapping checks, three SHA256 code windows from the existing observer, and a second foreground identity check. It conservatively accepts only PPSA38500 and game version 01.002.001, even though the original loader can warn on a different title ID. There is no broad memory scan, no write, no remote function execution, and no automatic launch.

On a trusted isolated LAN with your own console:

    python -m tools.locate_leonida PS5_IP

No log file is required. A menu_identified result means the sampled code matched at the expected location, not that script hooks or game actions are operational. All outcomes have adapter_ready=false and live_enabled=false. A mismatch or missing mapping is not definitive proof of absence. Re-run after loading or restarting the game. Keep the log-based observer as an independent diagnostic fallback.

Protocol reference: https://github.com/Pharaoh2k/ps5debug-NG/blob/master/PROTOCOL.md

13 new mock tests, 47 total Python tests and 6 native host tests passed locally. Actual PS5 response format, map protections and in-memory fingerprints still need live confirmation. Android backend is unchanged; GitHub CI result not verified. Do not expose the debugger to the Internet.
