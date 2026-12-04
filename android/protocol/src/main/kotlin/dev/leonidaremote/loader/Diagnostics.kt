package dev.leonidaremote.loader

import java.io.DataInputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class DebuggerSnapshot(
    val reachable: Boolean,
    val protocolVersion: String?,
    val productVersion: String?,
    val branding: String?,
    val capability: String?,
    val firmwareDecimal: Int?,
    val firmwareLabel: String?,
    val foregroundPid: Int?,
    val foregroundTitle: String?,
    val foregroundName: String?,
    val compatibleProtocol: Boolean,
    val detail: String,
)

object DebugCommands {
    const val MAGIC = 0xFFAABBCC.toInt()
    const val VERSION = 0xBD000001.toInt()
    const val FW = 0xBD000500.toInt()
    const val BRANDING = 0xBD000501.toInt()
    const val FOREGROUND = 0xBDDD0006.toInt()
    const val WIRE_SUCCESS = 0x80000000.toInt()
    val allowed = intArrayOf(VERSION, FW, BRANDING, FOREGROUND)

    fun packet(cmd: Int): ByteArray {
        check(cmd in allowed) { "Refusing command ${cmd.toUInt().toString(16)}" }
        return ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(MAGIC)
            .putInt(cmd)
            .putInt(0)
            .array()
    }
}

fun formatFirmware(value: Int): String = "%d.%02d".format(value / 100, value % 100)

fun parseBranding(bytes: ByteArray): Pair<String, String?> {
    val nul = bytes.indexOf(0)
    val head = if (nul >= 0) bytes.copyOfRange(0, nul) else bytes
    val branding = head.toString(Charsets.UTF_8).trim()
    val capability = if (nul >= 0 && nul + 1 < bytes.size) {
        bytes.copyOfRange(nul + 1, bytes.size).toString(Charsets.UTF_8).trim().ifBlank { null }
    } else null
    return branding to capability
}

fun productVersionOf(branding: String?): String? {
    if (branding == null) return null
    val match = Regex("""v(\d+\.\d+\.\d+)""").find(branding) ?: return null
    return match.groupValues[1]
}

fun parseForeground(body: ByteArray): Triple<Int, String, String>? {
    if (body.size != 140) return null
    val buf = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
    val pid = buf.int
    fun cstr(at: Int, len: Int): String {
        val raw = body.copyOfRange(at, at + len)
        val end = raw.indexOf(0).let { if (it < 0) raw.size else it }
        return raw.copyOfRange(0, end).toString(Charsets.UTF_8).trim()
    }
    val title = cstr(4, 16)
    val name = cstr(84, 40)
    return Triple(pid, title, name)
}

class ReadOnlyDebugger(private val transport: DebugTransport = TcpDebugTransport()) {
    fun query(host: String): DebuggerSnapshot {
        if (!isPrivateLanHost(host)) {
            return empty("Debugger queries stay on a private LAN address. Nothing was sent.")
        }
        val version = transport.exchange(host, 744, DebugCommands.packet(DebugCommands.VERSION))
            ?: return empty("ps5debug version query on port 744 failed: " +
                ((transport as? TcpDebugTransport)?.lastFailure ?: "No reply") + ". Nothing else was sent.")
        val versionText = decodeLengthString(version, 32)
            ?: return empty("The version reply was not a short protocol string. No further commands were trusted.")
        val compatible = versionText == "1.3"
        val brandingBytes = if (compatible) transport.exchange(host, 744, DebugCommands.packet(DebugCommands.BRANDING)) else null
        val brandingParsed = brandingBytes?.let { raw ->
            decodeLengthBytes(raw, 256)?.let { parseBranding(it) }
        }
        val fwBytes = if (compatible) transport.exchange(host, 744, DebugCommands.packet(DebugCommands.FW)) else null
        val fw = fwBytes?.let { decodeU16(it) }
        val fgBytes = if (compatible) transport.exchange(host, 744, DebugCommands.packet(DebugCommands.FOREGROUND)) else null
        val fg = fgBytes?.let { decodeForeground(it) }
        val product = productVersionOf(brandingParsed?.first)
        return DebuggerSnapshot(
            reachable = true,
            protocolVersion = versionText,
            productVersion = product,
            branding = brandingParsed?.first,
            capability = brandingParsed?.second,
            firmwareDecimal = fw,
            firmwareLabel = fw?.let { formatFirmware(it) },
            foregroundPid = fg?.first?.takeIf { it != 0 },
            foregroundTitle = fg?.second?.takeIf { it.isNotBlank() },
            foregroundName = fg?.third?.takeIf { it.isNotBlank() },
            compatibleProtocol = compatible,
            detail = if (compatible) {
                "Read-only debugger query succeeded. No process was attached and no memory was written. A foreground title is not story-mode confirmation."
            } else {
                "Debugger protocol string was $versionText, not 1.3. Firmware and process commands were not sent."
            },
        )
    }

    private fun empty(detail: String) = DebuggerSnapshot(
        reachable = false,
        protocolVersion = null,
        productVersion = null,
        branding = null,
        capability = null,
        firmwareDecimal = null,
        firmwareLabel = null,
        foregroundPid = null,
        foregroundTitle = null,
        foregroundName = null,
        compatibleProtocol = false,
        detail = detail,
    )
}

fun interface DebugTransport {
    fun exchange(host: String, port: Int, packet: ByteArray): ByteArray?
}

/** Read one complete protocol response; TCP reads are not message boundaries. */
internal fun readDebugReply(input: InputStream, command: Int): ByteArray {
    val reader = DataInputStream(input)
    fun exact(size: Int) = ByteArray(size).also { reader.readFully(it) }
    return when (command) {
        DebugCommands.VERSION, DebugCommands.BRANDING -> {
            val header = exact(4)
            val size = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).int
            val max = if (command == DebugCommands.VERSION) 32 else 256
            require(size in 1..max) { "Invalid debugger reply length" }
            header + exact(size)
        }
        DebugCommands.FW -> exact(2)
        DebugCommands.FOREGROUND -> {
            val status = exact(4)
            if (ByteBuffer.wrap(status).order(ByteOrder.LITTLE_ENDIAN).int == DebugCommands.WIRE_SUCCESS)
                status + exact(140)
            else status
        }
        else -> throw IllegalArgumentException("Unsupported read-only query")
    }
}

class TcpDebugTransport : DebugTransport {
    @Volatile var lastFailure: String? = null
        private set

    override fun exchange(host: String, port: Int, packet: ByteArray): ByteArray? {
        lastFailure = null
        if (packet.size != 12) return null
        val header = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        val magic = header.int
        val command = header.int
        if (magic != DebugCommands.MAGIC || command !in DebugCommands.allowed || header.int != 0) return null
        val socket = Socket()
        var stage = "connect"
        return try {
            socket.connect(InetSocketAddress(host, port), 4_000)
            socket.soTimeout = 4_000
            stage = "send query"
            socket.getOutputStream().write(packet)
            socket.getOutputStream().flush()
            stage = "read reply"
            readDebugReply(socket.getInputStream(), command)
        } catch (e: Exception) {
            lastFailure = "$stage: ${e.javaClass.simpleName}"
            null
        } finally {
            runCatching { socket.close() }
        }
    }
}

fun discoverDebugger(host: String, timeoutMs: Int = 800): Boolean {
    if (!isPrivateLanHost(host)) return false
    val socket = DatagramSocket()
    return try {
        socket.soTimeout = timeoutMs
        val magic = byteArrayOf(0xAA.toByte(), 0xAA.toByte(), 0xFF.toByte(), 0xFF.toByte())
        val packet = DatagramPacket(magic, magic.size, InetAddress.getByName(host), 1010)
        socket.send(packet)
        val buf = ByteArray(4)
        val reply = DatagramPacket(buf, buf.size)
        socket.receive(reply)
        reply.length == 4 && buf.copyOf(4).contentEquals(magic)
    } catch (_: Exception) {
        false
    } finally {
        socket.close()
    }
}

private fun decodeLengthBytes(raw: ByteArray, max: Int): ByteArray? {
    if (raw.size < 4) return null
    val len = ByteBuffer.wrap(raw, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
    if (len < 0 || len > max || raw.size < 4 + len) return null
    return raw.copyOfRange(4, 4 + len)
}

private fun decodeLengthString(raw: ByteArray, max: Int): String? {
    val bytes = decodeLengthBytes(raw, max) ?: return null
    if (bytes.any { it < 32 || it > 126 }) return null
    return bytes.toString(Charsets.US_ASCII)
}

private fun decodeU16(raw: ByteArray): Int? {
    if (raw.size != 2) return null
    return ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
}

private fun decodeForeground(raw: ByteArray): Triple<Int, String, String>? {
    if (raw.size != 4 + 140) return null
    val status = ByteBuffer.wrap(raw, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
    if (status != DebugCommands.WIRE_SUCCESS) return null
    return parseForeground(raw.copyOfRange(4, raw.size))
}

/** Test helper that serves scripted replies and records every command word. */
class ScriptedDebugTransport(
    private val replies: Map<Int, ByteArray>,
) : DebugTransport {
    val commands = mutableListOf<Int>()
    override fun exchange(host: String, port: Int, packet: ByteArray): ByteArray? {
        val cmd = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).getInt(4)
        commands += cmd
        return replies[cmd]
    }
}

fun lengthPrefixed(text: String): ByteArray {
    val body = text.toByteArray(Charsets.US_ASCII)
    return ByteBuffer.allocate(4 + body.size).order(ByteOrder.LITTLE_ENDIAN).putInt(body.size).put(body).array()
}

fun u16le(value: Int): ByteArray =
    ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()
