# Readiness evidence (read-only)

> Historical research snapshot for an earlier release. For the current v0.4b1 beta, see the [app guide](APP_GUIDE.md) and [direct migration notes](DIRECT_COMMAND_MIGRATION.md).
Static analysis of the original fingerprint-pinned v0.3 beta ELF confirms pad_hook increments g_frame, script_hook updates g_scriptFrame and increments g_mlScriptN, and pad_hook compares the unsigned frame difference against 60 to update hookOk. script_hook updates g_guardBad. menu_entry separately installs the controller hook and sets a loader handshake flag; that flag alone does not prove game-side activity.

The new diagnostic checks the known game identity and code fingerprints before and after each bounded sample, requires readable mappings for five fixed fields, and observes three samples with advancing counters, zero guard and hookOk=1. The 60-count threshold is a counter difference, not a duration. The zero-guard policy and three-sample requirement are conservative diagnostic choices, not an exact reproduction of every action's prerequisites.

    python -m tools.readiness PS5_IP

Run only against your own console on an isolated trusted LAN. No writes, calls, uploads or launches. All results leave adapter_ready and live_enabled false. Hook activity is not proof that every mod is ready. Counters are not atomic across fields, so inconsistent reads, game pauses or startup may produce inconclusive results. A matching PID is not a unique lifetime identifier. Actual console protocol, memory layout and timing must be verified. Story-mode readiness still needs user confirmation.

57 Python tests and six native host tests passed locally, including ten new synthetic classifier tests. The new diagnostic's live transport path has not been tested on a physical console. Android and existing HTTP API unchanged.
