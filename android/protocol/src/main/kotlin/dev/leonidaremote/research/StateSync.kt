package dev.leonidaremote.research

/** UI reducer for independently validated read-only snapshots. No console I/O. */
class StateSync(val ttlSeconds: Double = 3.0) {
    init {
        if (!ttlSeconds.isFinite() || ttlSeconds <= 0.0) throw IllegalArgumentException("Invalid freshness interval")
    }

    var generation: Int = 0
        private set
    private var connected = false
    private var sequence = -1
    private var sample: Triple<Int, Int, Int>? = null
    private var receivedAt: Double? = null

    @Synchronized
    fun connect(): Int {
        generation += 1
        connected = true
        sequence = -1
        sample = null
        receivedAt = null
        return generation
    }

    @Synchronized
    fun disconnect(generation: Int): Boolean {
        if (generation != this.generation) return false
        connected = false
        sample = null
        receivedAt = null
        return true
    }

    @Synchronized
    fun ingest(generation: Int, sequence: Int, snapshot: GodObservation, nowSeconds: Double): Boolean {
        if (!connected || generation != this.generation) return false
        if (sequence <= this.sequence) return false
        val previous = receivedAt
        if (!nowSeconds.isFinite() || (previous != null && nowSeconds < previous)) return false
        this.sequence = sequence
        receivedAt = nowSeconds
        val raw = listOf(snapshot.godRequestedRaw, snapshot.godTrackedRaw, snapshot.pedOverrideRaw)
        sample = if (snapshot.mode == "read-only" && raw.all { it == 0 || it == 1 }) {
            Triple(raw[0], raw[1], raw[2])
        } else {
            null
        }
        return true
    }

    @Synchronized
    fun view(nowSeconds: Double): SyncView {
        val base = SyncView()
        val at = receivedAt
        if (!connected) return base.copy(status = "disconnected")
        if (at == null) return base.copy(status = "awaiting_sample")
        val age = nowSeconds - at
        if (!nowSeconds.isFinite() || age < 0.0 || age >= ttlSeconds) return base.copy(status = "stale")
        val held = sample ?: return base.copy(status = "invalid_sample")
        val requested = held.first != 0
        val tracked = held.second != 0
        val override = held.third != 0
        val status = when {
            override -> "override_observed"
            requested != tracked -> "transition"
            tracked -> "observed_on"
            else -> "observed_off"
        }
        return base.copy(status = status, requested = requested, tracked = tracked)
    }
}

data class GodObservation(
    val mode: String,
    val godRequestedRaw: Int,
    val godTrackedRaw: Int,
    val pedOverrideRaw: Int,
)

data class SyncView(
    val status: String = "unknown",
    val requested: Boolean? = null,
    val tracked: Boolean? = null,
    val observedGameEffect: Boolean? = null,
    val liveEnabled: Boolean = false,
    val adapterReady: Boolean = false,
)
