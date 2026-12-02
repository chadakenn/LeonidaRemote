package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Internal fixed request; callers must verify the pinned code and writable mapping first.
 * No address, size, opcode or arbitrary data can be provided by UI.
 */
internal fun sendB1GodRequested(pipe: BytePipe, identity: ForegroundIdentity, enabled: Boolean, stillAllowed: () -> Boolean = { true }) {
    require(identity.pid > 0 && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION)
    val address = LeonidaBuild.imageBase + 0xbfcd0uL
    fun status() {
        val word = ByteBuffer.wrap(pipe.recvExact(4)).order(ByteOrder.LITTLE_ENDIAN).int
        if (word != DebugCommands.WIRE_SUCCESS) throw DiagnosticException("Debugger rejected God Mode write")
    }
    val packet = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(DebugCommands.MAGIC).putInt(0xBDAA0003.toInt()).putInt(16)
        .putInt(identity.pid).putLong(address.toLong()).putInt(4).array()
    if (!stillAllowed()) throw DiagnosticException("Authorization withdrawn before write")
    pipe.send(packet)
    status()
    if (!stillAllowed()) throw DiagnosticException("Authorization withdrawn before data phase")
    pipe.send(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(if (enabled) 1 else 0).array())
    status()
}
