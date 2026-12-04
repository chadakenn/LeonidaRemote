package dev.leonidaremote

import dev.leonidaremote.research.ConsoleValidation
import dev.leonidaremote.research.ForegroundIdentity
import dev.leonidaremote.research.GodObservation
import dev.leonidaremote.research.HookSample
import dev.leonidaremote.research.ValidationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ConsoleValidationTest {
    private fun fixtures(): LinkedHashMap<String, List<ValidationSample>> {
        val out = linkedMapOf<String, List<ValidationSample>>()
        for ((name, value) in ConsoleValidation.phases) {
            out[name] = (0 until 3).map { index ->
                sample(value, frame = 100 + index * 30, script = 99 + index * 30, calls = 80 + index * 30)
            }
        }
        return out
    }

    private fun sample(
        value: Int,
        frame: Int,
        script: Int,
        calls: Int,
        pid: Int = 42,
        title: String = "PPSA38500",
        version: String = "01.002.001",
        guard: Long = 0,
        hookOk: Long = 1,
        mode: String = "read-only",
        tracked: Int = value,
        override: Int = 0,
    ) = ValidationSample(
        HookSample(ForegroundIdentity(pid, title, version), frame.toLong(), script.toLong(), calls.toLong(), guard, hookOk),
        GodObservation(mode, value, tracked, override),
    )

    @Test fun roundtrip() {
        val report = ConsoleValidation.evaluate(fixtures())
        assertEquals("manual_state_roundtrip_observed", report.status)
        assertEquals(3, report.phases.size)
        assertFalse(report.liveEnabled || report.adapterReady || report.gameEffectVerified)
    }

    @Test fun missingPhase() {
        val phases = fixtures()
        phases.remove("on")
        assertEquals("incomplete", ConsoleValidation.evaluate(phases).status)
    }

    @Test fun shortPhase() {
        val phases = fixtures()
        phases["on"] = phases.getValue("on").dropLast(1)
        assertEquals("incomplete", ConsoleValidation.evaluate(phases).status)
    }

    @Test fun wrongGame() {
        val phases = fixtures()
        phases["on"] = listOf(sample(1, 100, 99, 80, title = "OTHER")) + phases.getValue("on").drop(1)
        assertEquals("unsupported_game", ConsoleValidation.evaluate(phases).status)
    }

    @Test fun restart() {
        val phases = fixtures()
        val rows = phases.getValue("off_after").toMutableList()
        rows[0] = sample(0, 100, 99, 80, pid = 43)
        phases["off_after"] = rows
        assertEquals("session_changed", ConsoleValidation.evaluate(phases).status)
    }

    @Test fun guard() {
        val phases = fixtures()
        val rows = phases.getValue("on").toMutableList()
        rows[1] = sample(1, 130, 129, 110, guard = 1)
        phases["on"] = rows
        assertEquals("guard_active", ConsoleValidation.evaluate(phases).status)
    }

    @Test fun stall() {
        val phases = fixtures()
        val rows = phases.getValue("on").toMutableList()
        rows[1] = rows[0]
        phases["on"] = rows
        assertEquals("activity_not_confirmed", ConsoleValidation.evaluate(phases).status)
    }

    @Test fun override() {
        val phases = fixtures()
        val rows = phases.getValue("on").toMutableList()
        rows[0] = sample(1, 100, 99, 80, override = 1)
        phases["on"] = rows
        assertEquals("state_unverified_or_override", ConsoleValidation.evaluate(phases).status)
    }

    @Test fun notApplied() {
        val phases = fixtures()
        val rows = phases.getValue("on").toMutableList()
        rows[0] = sample(1, 100, 99, 80, tracked = 0)
        phases["on"] = rows
        assertEquals("expected_state_not_observed", ConsoleValidation.evaluate(phases).status)
    }

    @Test fun notRestored() {
        val phases = fixtures()
        val rows = phases.getValue("off_after").toMutableList()
        rows[0] = sample(1, 100, 99, 80)
        phases["off_after"] = rows
        assertEquals("expected_state_not_observed", ConsoleValidation.evaluate(phases).status)
    }

    @Test fun badMode() {
        val phases = fixtures()
        val rows = phases.getValue("on").toMutableList()
        rows[0] = sample(1, 100, 99, 80, mode = "simulator")
        phases["on"] = rows
        assertEquals("state_unverified_or_override", ConsoleValidation.evaluate(phases).status)
    }
}
