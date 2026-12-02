# Native transport milestone

> **Historical development research.** The active Android app supports Leonida v0.4b1 only. Do not use the older v0.3 offsets, tools or profile as a current installation guide. Start with the [project README](../README.md) and [beginner setup](../docs/QUICK_START.md). These original notes are retained for reproducibility, not current hardware support.

Host-tested C transport probe; **not yet a PS5 ELF or Leonida adapter**. No game memory access. It serves the same status endpoint on port 8765 and rejects all mod commands with HTTP 503 until the adapter is implemented. Android should display mode native-probe as transport only, not game-connected. Existing simulator stays unchanged.

Build on POSIX:
```sh
cc -std=c11 -Wall -Wextra -Werror -O2 native/probe.c -o /tmp/leonida-probe
/tmp/leonida-probe "$(python3 -c 'import secrets; print(secrets.token_urlsafe(24))')"
```
For a host LAN experiment, pass --lan explicitly and use a known random token to pair. HTTP is plaintext, trusted isolated development networks only; do not port-forward. A production build needs encrypted authenticated transport.

Host checks: missing auth -> 401, authenticated status -> 200 with ps5_connected false, authenticated command -> 503, unknown path -> 404. PS5 cross-compilation, loader argument support, on-console execution and actual mod integration remain untested.

Static observations of Leonida v0.3 beta: loader messages request ps5debug-NG >=1.3 on port 744, describe a helper that runs until the game exits, and identify /data/leonida/loader.log and /data/leonida/menu.log. No supported external command API verified. Prefer a documented author interface if available. Original binary remains unchanged. Target SDK: https://github.com/ps5-payload-dev/sdk .
