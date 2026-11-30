package dev.leonidaremote.research

import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** In-process simulator contract. It never opens a socket or writes console memory. */
object CommandSpecs {
    val weather = listOf(
        "Sunny", "Clear", "Clouds", "Overcast", "Dark overcast", "Misty", "Fog", "Drizzle",
        "Shower", "Rain", "Thunder", "Thunderstorm", "Hurricane", "Sandstorm",
    )
    val all: Map<String, Spec> = listOf(
        Spec.toggle("player.god"),
        Spec.toggle("player.never_wanted"),
        Spec.toggle("vehicle.god"),
        Spec.toggle("world.freeze_time"),
        Spec.toggle("world.hold_weather"),
        Spec.action("vehicle.repair"),
        Spec.action("world.teleport_waypoint"),
        Spec.action("teleport.forward"),
        Spec.integer("player.jump_height", 1, 10, 1),
        Spec.integer("teleport.forward_distance", 5, 500, 5),
        Spec.integer("world.hour", 0, 23, 1),
        Spec.integer("world.minute", 0, 59, 1),
        Spec.choice("world.weather", weather),
    ).associateBy { it.id }
}

data class Spec(
    val id: String,
    val kind: String,
    val minimum: Int? = null,
    val maximum: Int? = null,
    val step: Int? = null,
    val choices: List<String>? = null,
) {
    companion object {
        fun toggle(id: String) = Spec(id, "toggle")
        fun action(id: String) = Spec(id, "action")
        fun integer(id: String, lo: Int, hi: Int, step: Int) = Spec(id, "integer", lo, hi, step)
        fun choice(id: String, choices: List<String>) = Spec(id, "choice", choices = choices)
    }
}

class CommandError(message: String) : IllegalArgumentException(message)

data class AdapterRequest(
    val id: String,
    val session: String,
    val requestId: String,
    /** Absent for actions. Present values are Boolean, Int, or String only. */
    val value: Any? = ABSENT,
    val unexpectedFields: Boolean = false,
) {
    companion object {
        val ABSENT = object {
            override fun toString() = "absent"
        }
    }
}

data class AdapterResult(
    val id: String,
    val requestId: String,
    val session: String,
    val revision: Int,
    val outcome: String,
    val appliedToConsole: Boolean,
    val duplicate: Boolean,
)

data class Capability(val kind: String, val simulated: Boolean, val liveEnabled: Boolean)

data class AdapterStatus(
    val mode: String,
    val ps5Connected: Boolean,
    val adapterReady: Boolean,
    val session: String,
    val revision: Int,
    val state: Map<String, Any>,
    val capabilities: Map<String, Capability>,
)

class SimulatorAdapter {
    private val lock = ReentrantLock()
    val session: String = UUID.randomUUID().toString().replace("-", "")
    var revision: Int = 0
        private set
    private val state = CommandSpecs.all.filterValues { it.kind == "toggle" }
        .mapValues { entry -> false as Any }
        .toMutableMap()
    private val seen = LinkedHashMap<String, Pair<Pair<String, Any?>, AdapterResult>>()

    fun status(): AdapterStatus = lock.withLock {
        AdapterStatus(
            mode = "simulator",
            ps5Connected = false,
            adapterReady = false,
            session = session,
            revision = revision,
            state = state.toMap(),
            capabilities = CommandSpecs.all.mapValues {
                Capability(kind = it.value.kind, simulated = true, liveEnabled = false)
            },
        )
    }

    fun execute(request: AdapterRequest): AdapterResult {
        if (request.unexpectedFields) throw CommandError("Unexpected or missing fields")
        val spec = CommandSpecs.all[request.id] ?: throw CommandError("Unsupported command")
        if (!REQUEST_ID.matches(request.requestId)) throw CommandError("Invalid request ID")
        val value = validateValue(spec, request.value)
        val signature = request.id to value
        return lock.withLock {
            if (request.session != session) throw CommandError("Stale session")
            val previous = seen[request.requestId]
            if (previous != null) {
                if (previous.first != signature) throw CommandError("Conflicting request ID")
                return@withLock previous.second.copy(duplicate = true)
            }
            if (seen.size >= 1024) throw CommandError("Session capacity reached; start a new simulator")
            if (spec.kind != "action") state[request.id] = value as Any
            revision += 1
            val result = AdapterResult(
                id = request.id,
                requestId = request.requestId,
                session = session,
                revision = revision,
                outcome = "simulated",
                appliedToConsole = false,
                duplicate = false,
            )
            seen[request.requestId] = signature to result
            result
        }
    }

    private fun validateValue(spec: Spec, value: Any?): Any? {
        return when (spec.kind) {
            "action" -> {
                if (value !== AdapterRequest.ABSENT) throw CommandError("Unexpected or missing fields")
                null
            }
            "toggle" -> {
                if (value !is Boolean) throw CommandError("Expected boolean")
                value
            }
            "integer" -> {
                if (value !is Int) throw CommandError("Invalid integer selection")
                val lo = spec.minimum ?: throw CommandError("Invalid integer selection")
                val hi = spec.maximum ?: throw CommandError("Invalid integer selection")
                val step = spec.step ?: throw CommandError("Invalid integer selection")
                if (value !in lo..hi || (value - lo) % step != 0) throw CommandError("Invalid integer selection")
                value
            }
            "choice" -> {
                if (value !is String || value !in (spec.choices ?: emptyList())) throw CommandError("Invalid preset")
                value
            }
            else -> throw CommandError("Unsupported command")
        }
    }

    companion object {
        private val REQUEST_ID = Regex("^[A-Za-z0-9_-]{1,64}$")
    }
}
