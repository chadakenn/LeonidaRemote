package dev.leonidaremote.research

/** Read-only God Mode roundtrip check. A pass is not permission to write memory. */
data class ValidationSample(val readiness: HookSample, val state: GodObservation)

data class ValidationReport(
    val status: String,
    val phases: Map<String, String> = emptyMap(),
    val liveEnabled: Boolean = false,
    val adapterReady: Boolean = false,
    val gameEffectVerified: Boolean = false,
)

object ConsoleValidation {
    val phases = listOf("off_before" to 0, "on" to 1, "off_after" to 0)

    fun evaluate(phases: Map<String, List<ValidationSample>>): ValidationReport {
        if (phases.keys.toList() != this.phases.map { it.first }) {
            return ValidationReport("incomplete")
        }
        var identity: ForegroundIdentity? = null
        val matched = linkedMapOf<String, String>()
        for ((name, expected) in this.phases) {
            val rows = phases.getValue(name)
            if (rows.size != 3) return ValidationReport("incomplete", matched)
            val ready = rows.map { it.readiness }
            for (sample in ready) {
                val ident = sample.identity
                if (ident.pid <= 0 || ident.pid.toLong() >= (1L shl 31) ||
                    ident.title != LeonidaBuild.TITLE || ident.appVersion != LeonidaBuild.APP_VERSION
                ) {
                    return ValidationReport("unsupported_game", matched)
                }
                if (identity == null) identity = ident
                if (ident != identity) return ValidationReport("session_changed", matched)
            }
            val health = classifyReadiness(ready).status
            if (health != "hook_activity_observed") return ValidationReport(health, matched)
            for (row in rows) {
                val state = row.state
                if (state.mode != "read-only" || state.pedOverrideRaw != 0) {
                    return ValidationReport("state_unverified_or_override", matched)
                }
                if (state.godRequestedRaw != expected || state.godTrackedRaw != expected) {
                    return ValidationReport("expected_state_not_observed", matched)
                }
            }
            matched[name] = "matched"
        }
        return ValidationReport("manual_state_roundtrip_observed", matched)
    }

    /** One read-only sample. Throws if the pinned fields are not readable or the session moves. */
    fun collect(diagnostics: MenuDiagnostics): ValidationSample {
        val ready = diagnostics.readinessSample()
        val pid = ready.identity.pid
        val ranges = diagnostics.maps(pid)
        val fields = listOf(LeonidaBuild.godRequested, LeonidaBuild.godTracked, LeonidaBuild.godOverride)
        for ((offset, size) in fields) {
            val addr = LeonidaBuild.imageBase + offset.toULong()
            val readable = ranges.any { it.start <= addr && addr + size.toULong() <= it.end && it.prot and 1 == 1 }
            if (!readable) throw DiagnosticException("State field not mapped readable")
        }
        val state = diagnostics.snapshot(pid, ready.identity.title, LeonidaBuild.imageBase)
        if (diagnostics.locate().status != "menu_identified" || diagnostics.foreground() != ready.identity) {
            throw DiagnosticException("Session changed")
        }
        return ValidationSample(ready, state.observation)
    }

    fun sanitizedJson(report: ValidationReport, observed: Map<String, List<ValidationSample>>): String {
        val phases = report.phases.entries.joinToString(",") { (name, value) ->
            "\"${json(name)}\":\"${json(value)}\""
        }
        val samples = ConsoleValidation.phases.joinToString(",") { (name, _) ->
            val rows = observed[name].orEmpty().joinToString(",") { sample ->
                val id = sample.readiness.identity
                val s = sample.state
                "{" +
                    "\"pid\":${id.pid},\"title\":\"${json(id.title)}\",\"version\":\"${json(id.appVersion)}\"," +
                    "\"frame\":${sample.readiness.frame},\"script_frame\":${sample.readiness.scriptFrame}," +
                    "\"script_calls\":${sample.readiness.scriptCalls},\"guard\":${sample.readiness.guard}," +
                    "\"hook_ok\":${sample.readiness.hookOk},\"mode\":\"${json(s.mode)}\"," +
                    "\"god_requested_raw\":${s.godRequestedRaw},\"god_tracked_raw\":${s.godTrackedRaw}," +
                    "\"ped_override_raw\":${s.pedOverrideRaw}" +
                    "}"
            }
            "\"${json(name)}\":[$rows]"
        }
        return "{" +
            "\"status\":\"${json(report.status)}\"," +
            "\"phases\":{$phases}," +
            "\"live_enabled\":false,\"adapter_ready\":false,\"game_effect_verified\":false," +
            "\"samples\":{$samples}," +
            "\"note\":\"Observed flags only. This is not proof of invulnerability and it does not enable writes.\"" +
            "}"
    }

    private fun json(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")
}
