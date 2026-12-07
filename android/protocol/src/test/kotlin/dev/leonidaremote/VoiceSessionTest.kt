package dev.leonidaremote

import dev.leonidaremote.voice.VoiceSessionAdapter
import dev.leonidaremote.voice.VoiceStream
import dev.leonidaremote.voice.WebRtc
import org.junit.Assert.*
import org.junit.Test

class VoiceSessionTest {
    private class TestPeer : WebRtc {
        var attached = false
        var attachCount = 0
        var detachCount = 0
        var stream: VoiceStream? = null
        override fun attach() { attached = true; attachCount++ }
        override fun detach() { attached = false; detachCount++; stream = null }
        override fun setLocalStream(stream: VoiceStream?) { this.stream = stream }
        override fun setRemoteStreams(streams: List<VoiceStream>) = Unit
        override fun onTrack(stream: VoiceStream) { this.stream = stream }
    }

    @Test fun initialStateRejectsControls() {
        val session = VoiceSessionAdapter("123", "Guest")
        assertEquals("123", session.sessionId)
        assertEquals("Guest", session.label)
        assertFalse(session.ready)
        assertFalse(session.micAvailable)
        assertFalse(session.micReady)
        assertFalse(session.muted)
        assertFalse(session.pushToTalk())
        assertFalse(session.releaseToTalk())
        assertFalse(session.setMuted(true))
    }

    @Test fun startStopAndDisconnectAreIdempotent() {
        val peer = TestPeer()
        val session = VoiceSessionAdapter("123", "Guest", peer)
        assertTrue(session.start())
        assertTrue(session.ready)
        assertTrue(peer.attached)
        assertFalse(session.start())
        assertTrue(session.stop())
        assertFalse(session.ready)
        assertFalse(peer.attached)
        assertFalse(session.stop())
        assertFalse(session.disconnect())
        assertEquals(1, peer.attachCount)
        assertEquals(1, peer.detachCount)
        assertTrue(session.start())
        assertTrue(session.disconnect())
        assertFalse(peer.attached)
        assertEquals(2, peer.detachCount)
    }

    @Test fun disposalIsTerminalAndDetachesOnce() {
        val peer = TestPeer()
        val session = VoiceSessionAdapter("123", "Guest", peer)
        assertTrue(session.start())
        assertTrue(session.setMicAvailable(true))
        assertTrue(session.pushToTalk())
        assertTrue(session.teardown())
        assertFalse(session.ready)
        assertFalse(session.micAvailable)
        assertFalse(session.micOpen)
        assertFalse(session.talking)
        assertFalse(peer.attached)
        assertNull(peer.stream)
        assertFalse(session.start())
        assertFalse(session.dispose())
        assertFalse(session.stop())
        assertFalse(session.disconnect())
        assertFalse(session.setMicAvailable(true))
        assertFalse(session.setMuted(true))
        assertFalse(session.pushToTalk())
        assertEquals(1, peer.detachCount)
    }

    @Test fun disposalBeforeStartRejectsStart() {
        val peer = TestPeer()
        val session = VoiceSessionAdapter("123", "Guest", peer)
        assertTrue(session.dispose())
        assertFalse(session.start())
        assertFalse(peer.attached)
        assertEquals(0, peer.attachCount)
    }

    @Test fun muteActuallyChangesStateAndEndsTalk() {
        val peer = TestPeer()
        val session = VoiceSessionAdapter("123", "Guest", peer)
        assertTrue(session.start())
        assertTrue(session.setMicAvailable(true))
        assertTrue(session.pushToTalk())
        assertTrue(session.setMuted(true))
        assertTrue(session.muted)
        assertFalse(session.talking)
        assertFalse(session.micOpen)
        assertNull(peer.stream)
        assertFalse(session.pushToTalk())
        assertFalse(session.setMuted(true))
        assertTrue(session.setMuted(false))
        assertFalse(session.muted)
        assertFalse(session.micOpen)
        assertTrue(session.pushToTalk())
        assertTrue(session.stop())
        assertFalse(session.micOpen)
        assertFalse(session.talking)
    }

    @Test fun micPermissionIsRequiredAndRevocationEndsTalk() {
        val peer = TestPeer()
        val session = VoiceSessionAdapter("123", "Guest", peer)
        assertTrue(session.start())
        assertFalse(session.micReady)
        assertFalse(session.pushToTalk())
        assertTrue(session.setMicAvailable(true))
        assertTrue(session.micReady)
        assertFalse(session.setMicAvailable(true))
        assertTrue(session.pushToTalk())
        assertTrue(session.setMicAvailable(false))
        assertFalse(session.micReady)
        assertFalse(session.talking)
        assertFalse(session.micOpen)
        assertNull(peer.stream)
        assertFalse(session.pushToTalk())
        assertTrue(session.stop())
    }

    @Test fun pushToTalkCanBeRepeatedAndReleaseIsIdempotent() {
        val peer = TestPeer()
        val session = VoiceSessionAdapter("123", "Guest", peer)
        assertTrue(session.setMicAvailable(true))
        assertFalse(session.micReady)
        assertTrue(session.start())
        repeat(2) {
            assertTrue(session.pushToTalk())
            assertFalse(session.pushToTalk())
            assertTrue(session.talking)
            assertTrue(session.micOpen)
            assertEquals(VoiceStream("audio", "push-to-talk"), peer.stream)
            assertTrue(session.releaseToTalk())
            assertFalse(session.releaseToTalk())
            assertFalse(session.talking)
            assertFalse(session.micOpen)
            assertNull(peer.stream)
        }
        assertTrue(session.stop())
    }
}
