# PS5 manual state roundtrip validation

This is a read-only development harness, not a remote activation adapter. It uses the existing pinned locator, readiness probe and observer. No extra payload, ELF patch, firmware change or write request is needed. Only run against your own console on a trusted isolated private LAN; never expose the debugger to the internet.

With the original Leonida menu loaded in controllable story mode, use the original controller menu to set God Mode OFF, ON, then OFF again, closing the menu and resuming gameplay each time. Confirm each stage in the harness; it takes three samples per stage and emits a JSON report. From the repository root:

    python -m tools.console_validation PS5_PRIVATE_IPV4 > console-validation.json

Prompts are on stderr. The harness verifies the pinned game/menu signatures, readable mapped state, same observed process identity across phases, active hook counters and matching requested/tracked flags with no override. Counter activity is tested per phase because the operator can pause between phases. A pass establishes observed state correlation, not proof of actual invulnerability or a remotely writable command. PID reuse and other unobserved session changes cannot be excluded. If interrupted, manually restore God Mode OFF. The tool never restores or writes anything automatically.

Android handoff: implement the same three-phase operator workflow over the existing Kotlin read-only diagnostics. Expose the structured result and a shareable sanitized report. Do not enable commands based on a passing report alone; keep live writes disabled pending separate command-path and real-effect validation.

Local Python snapshot: 68 unittest tests passed including 11 new synthetic evaluator tests. No physical console connected. Network sampling and the Android workflow have not been verified on hardware. No changes to the Android redesign branch.
