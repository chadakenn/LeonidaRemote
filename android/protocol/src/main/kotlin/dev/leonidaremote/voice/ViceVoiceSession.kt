package dev.leonidaremote.voice

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Minimal stream description. Peer media is never decoded or routed here.
 */
data class VoiceStream(val kind: String, val label: String)

/**
 * Lifecycle and control surface for one voice session.
 *
 * Deliberately has no peer, no signaling, and no network I/O. A future WebRTC
 * adapter plugs into [WebRtc] without changing any method here, and the interface
 * compiles on plain JVM so it can be exercised by unit tests.
 *
 * Every operation reports whether it took effect; idempotent calls return false
 * instead of throwing.
 */
interface VoiceSession {
    val sessionId: String
    val label: String
    val muted: Boolean
    val micAvailable: Boolean
    val micReady: Boolean
    val ready: Boolean

    fun start(): Boolean
    fun stop(): Boolean
    fun setMicAvailable(available: Boolean): Boolean
    fun setMuted(muted: Boolean): Boolean
    fun pushToTalk(): Boolean
    fun releaseToTalk(): Boolean
    fun disconnect(): Boolean
    fun teardown(): Boolean
    fun dispose(): Boolean
}

/** Adapter seam for a future WebRTC peer. No org.webrtc dependency and no peer connection. */
interface WebRtc {
    fun attach()
    fun detach()
    fun setLocalStream(stream: VoiceStream?)
    fun setRemoteStreams(streams: List<VoiceStream>)
    fun onTrack(stream: VoiceStream)
}

/** No-op adapter, used until a real peer is wired in. */
object NoopWebRtc : WebRtc {
    val attached = AtomicBoolean(false)
    override fun attach() { attached.set(true) }
    override fun detach() { attached.set(false) }
    override fun setLocalStream(stream: VoiceStream?) = Unit
    override fun setRemoteStreams(streams: List<VoiceStream>) = Unit
    override fun onTrack(stream: VoiceStream) = Unit
}

/**
 * Drop-in implementation of [VoiceSession] plus the [WebRtc] seam.
 *
 * Holds no media and opens no socket. [start] attaches whatever [WebRtc] adapter
 * is supplied; with none supplied the session is still lifecycle-complete.
 *
 * Microphone capability is set externally through [setMicAvailable]; the protocol
 * module is platform-independent and owns no Android capture code.
 */
class VoiceSessionAdapter(
    override val sessionId: String,
    override val label: String,
    private val webRtc: WebRtc? = null,
) : VoiceSession {
    private val started = AtomicBoolean(false)
    private val disposed = AtomicBoolean(false)
    private val micAvailableFlag = AtomicBoolean(false)
    private val micOpenFlag = AtomicBoolean(false)
    private val mutedFlag = AtomicBoolean(false)
    private val talkingFlag = AtomicBoolean(false)

    override val muted: Boolean get() = mutedFlag.get()
    override val micAvailable: Boolean get() = micAvailableFlag.get()
    override val micReady: Boolean get() = ready && micAvailable
    override val ready: Boolean get() = started.get() && !disposed.get()
    val talking: Boolean get() = talkingFlag.get()
    val micOpen: Boolean get() = micOpenFlag.get()

    @Synchronized
    override fun start(): Boolean {
        if (disposed.get() || started.get()) return false
        webRtc?.attach()
        started.set(true)
        return true
    }

    @Synchronized
    override fun stop(): Boolean {
        if (!started.getAndSet(false)) return false
        mutedFlag.set(false)
        try {
            clearTalk()
        } finally {
            webRtc?.detach()
        }
        return true
    }

    @Synchronized
    override fun setMicAvailable(available: Boolean): Boolean {
        if (disposed.get() || micAvailable == available) return false
        micAvailableFlag.set(available)
        if (!available) clearTalk()
        return true
    }

    @Synchronized
    override fun setMuted(muted: Boolean): Boolean {
        if (!ready || this.muted == muted) return false
        mutedFlag.set(muted)
        if (muted) clearTalk()
        return true
    }

    @Synchronized
    override fun pushToTalk(): Boolean {
        if (!micReady || muted || talking) return false
        webRtc?.onTrack(VoiceStream("audio", "push-to-talk"))
        talkingFlag.set(true)
        micOpenFlag.set(true)
        return true
    }

    private fun clearTalk(): Boolean {
        val wasTalking = talkingFlag.getAndSet(false)
        micOpenFlag.set(false)
        if (wasTalking) webRtc?.setLocalStream(null)
        return wasTalking
    }

    @Synchronized
    override fun releaseToTalk(): Boolean = clearTalk()

    @Synchronized
    override fun disconnect(): Boolean = stop()

    @Synchronized
    override fun teardown(): Boolean = dispose()

    @Synchronized
    override fun dispose(): Boolean {
        if (disposed.getAndSet(true)) return false
        try {
            stop()
        } finally {
            micAvailableFlag.set(false)
            mutedFlag.set(false)
        }
        return true
    }
}
