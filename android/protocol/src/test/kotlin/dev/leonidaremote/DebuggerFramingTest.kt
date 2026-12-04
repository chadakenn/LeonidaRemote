package dev.leonidaremote.loader

import java.io.ByteArrayInputStream
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class DebuggerFramingTest {
    private fun fragmented(bytes: ByteArray) = object : ByteArrayInputStream(bytes) {
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, minOf(1, len))
    }

    @Test fun versionMatchesActualConsoleReply() {
        val reply = byteArrayOf(3, 0, 0, 0, 0x31, 0x2e, 0x33)
        assertArrayEquals(reply, readDebugReply(fragmented(reply), DebugCommands.VERSION))
    }

    @Test fun brandingReadsFullBody() {
        val reply = lengthPrefixed("ps5debug-NG v1.3.3")
        assertArrayEquals(reply, readDebugReply(fragmented(reply), DebugCommands.BRANDING))
    }

    @Test fun fixedFirmwareAndForegroundFrames() {
        val fw = u16le(1220)
        assertArrayEquals(fw, readDebugReply(fragmented(fw), DebugCommands.FW))
        val fg = ByteBuffer.allocate(144).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(DebugCommands.WIRE_SUCCESS).array()
        assertArrayEquals(fg, readDebugReply(fragmented(fg), DebugCommands.FOREGROUND))
    }

    @Test fun foregroundErrorDoesNotWaitForSuccessBody() {
        val status = byteArrayOf(1, 0, 0, 0)
        assertArrayEquals(status, readDebugReply(fragmented(status), DebugCommands.FOREGROUND))
    }

    @Test(expected = EOFException::class)
    fun truncatedVersionRejected() {
        readDebugReply(fragmented(byteArrayOf(3, 0, 0, 0, 0x31)), DebugCommands.VERSION)
    }

    @Test(expected = IllegalArgumentException::class)
    fun oversizeVersionRejected() {
        readDebugReply(fragmented(byteArrayOf(33, 0, 0, 0)), DebugCommands.VERSION)
    }
}
