package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

data class CodeWindow(val offset: Int, val size: Int, val sha256: String)

data class LoaderSession(val pid: Int, val title: String, val imageBase: ULong)

data class ForegroundIdentity(val pid: Int, val title: String, val appVersion: String)

data class MapRange(val start: ULong, val end: ULong, val prot: Int)

data class LocateReport(
    val mode: String = "read-only",
    val status: String,
    val menuFingerprintMatch: Boolean,
    val adapterReady: Boolean = false,
    val liveEnabled: Boolean = false,
    val error: String? = null,
    val menuVersion: String? = null,
)

data class ReadinessReport(
    val status: String,
    val hookActivityObserved: Boolean,
    val adapterReady: Boolean = false,
    val liveEnabled: Boolean = false,
    val error: String? = null,
)

data class HookSample(
    val identity: ForegroundIdentity,
    val frame: Long,
    val scriptFrame: Long,
    val scriptCalls: Long,
    val guard: Long,
    val hookOk: Long,
)

data class ObservedGod(
    val observation: GodObservation,
    val adapterReady: Boolean = false,
)

data class B1GodSample(val identity: ForegroundIdentity, val requested: Int, val tracked: Int)

fun validateB1GodRoundtrip(samples: List<B1GodSample>): Boolean =
    samples.size == 3 && samples.all { it.identity == samples.first().identity } &&
        samples.map { it.requested } == listOf(0, 1, 0) &&
        samples.map { it.tracked } == listOf(0, 1, 0)

class DiagnosticException(message: String) : IllegalStateException(message)

class DebuggerClosed(message: String = "Debugger disconnected") : RuntimeException(message)

interface BytePipe {
    fun send(bytes: ByteArray)
    fun recvExact(n: Int): ByteArray
}

class ScriptedPipe(data: ByteArray) : BytePipe {
    val sent = mutableListOf<ByteArray>()
    private var pos = 0
    private val data = data.copyOf()

    override fun send(bytes: ByteArray) {
        sent += bytes.copyOf()
    }

    override fun recvExact(n: Int): ByteArray {
        if (n == 0) return ByteArray(0)
        if (pos + n > data.size) throw DebuggerClosed()
        val out = data.copyOfRange(pos, pos + n)
        pos += n
        return out
    }
}

class SocketPipe(host: String, port: Int = 744, timeoutMs: Int = 10_000,
    private val socket: Socket = Socket()) : BytePipe, AutoCloseable {

    init {
        try {
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            socket.soTimeout = timeoutMs
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
    }

    override fun send(bytes: ByteArray) {
        socket.getOutputStream().write(bytes)
        socket.getOutputStream().flush()
    }

    override fun recvExact(n: Int): ByteArray {
        val out = ByteArray(n)
        var off = 0
        val input = socket.getInputStream()
        while (off < n) {
            val read = try {
                input.read(out, off, n - off)
            } catch (e: java.net.SocketTimeoutException) {
                throw java.net.SocketTimeoutException("Read timed out after receiving $off of $n bytes").apply {
                    initCause(e)
                }
            }
            if (read < 0) throw DebuggerClosed()
            off += read
        }
        return out
    }

    override fun close() {
        runCatching { socket.close() }
    }
}

object LeonidaBuild {
    const val TITLE = "PPSA38500"
    const val APP_VERSION = "01.002.001"
    val imageBase: ULong = 0x9200400000L.toULong()
    const val MAX_MAPS = 200_000
    const val MAPS = 0xBDAA0004.toInt()
    const val MEM_READ = 0xBDAA0002.toInt()
    val signatures = listOf(
        CodeWindow(0x539b, 64, "5bc874039806721307165bcb6ce18a72140f01fd0d206ec1525482192f810cc6"),
        CodeWindow(0x54a9, 48, "bfdb306c32aa32f48d6aef8944c9bd255a4ee7ed85b0a31c98dcf55f0d4e4be8"),
        CodeWindow(0x55b3, 34, "2dbd7579dfcc896c0096e0fd0ba80174e58859c5a1babfb01133ad7aba4b085e"),
    )
    // v0.4b identity only: SHA-256 windows in the executable PT_LOAD of the supplied embedded ELF.
    const val V04B_LOADER_SHA256 = "dc7b3da5306566134cdb43ee3382d3c8daa7b746a37c241fa5de10f55c907b12"
    const val V04B_MENU_SHA256 = "006b3ac2e171a966dd83416099e9bdcba3d6b5d84178e4fbc23fc8c71673fe84"
    val v04bSignatures = listOf(
        CodeWindow(0x539b, 64, "af751c98f28d5347b51db80d6e9fb032d0cda3db2bc47f811049a3b8e4a99eee"),
        CodeWindow(0x54a9, 48, "adc9724e318f41dd06c54b37a2b4923a376acf83c184d5a903baf3153fc12e7e"),
        CodeWindow(0x55b3, 34, "6e074d296ed54b3d3af5985a00a4495ff95bd67a3539be022e803c9088b39850"),
    )
    // Independently calculated from the original supplied v0.4b1 loader.
    const val V04B1_LOADER_SHA256 = "dd965f19b3da7ae409fa0b73bcfbbe11d144b419355d14400f0da5efde3a88f7"
    const val V04B1_MENU_SHA256 = "5963f76f3ba827e67877d6a43947f7e660a4f43c954c2bc165109688d64f18f2"
    const val V06_LOADER_SHA256 = "c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0"
    const val V06_MENU_SHA256 = "3c08933dc6c2945386f8c0bc01f639c0fb9bea43d670e6ebad1486fc06fb1e76"
    val v06Signatures = listOf(
        CodeWindow(0x539b,64,"0c09ea3e8c558aeaa49591a06488cfce2468f05ccf696435467cc838c14f2f22"),
        CodeWindow(0x54a9,48,"d025b0ae82b482654a741fc1dc0dcd116d56d5c5a3379b967ecf4442570adead"),
        CodeWindow(0x55b3,34,"f0fe96195095bfcf56bc24f39eccabd4642a57d6e75e3dab9b7eab09a577fcab"),
    )
    const val V05_LOADER_SHA256 = "7e9e78eef279ffd912852583ba4f0bc6176b4fad316f711b807663427a871338"
    const val V05_MENU_SHA256 = "58a19ce879a3f4a60e15bc3d8f99819fff2a084d9edabe04c61c7b1a63b179f7"
    // Read-only identity windows in executable PT_LOAD, independently checked against RELR.
    val v05Signatures = listOf(
        CodeWindow(0x539b,64,"687652bf977f57d6d2cec2c26cf71bbcc57bd227139cd305053d6ec4b7637b8f"),
        CodeWindow(0x54a9,48,"e344ea10c06d698ae27f2f4c36db34c183bc064083b2de01f821022bcecd0204"),
        CodeWindow(0x55b3,34,"7d5b53e1018d7ca31d37b8cb670145461e6db8284f85b7a4691730f71dd5460a"),
    )
    val v04b1Signatures = listOf(
        CodeWindow(0x539b, 64, "0bdb0276f35c4ef64a6ae6a1e392da14c349da13d822bb6b8d2de510d04d776f"),
        CodeWindow(0x54a9, 48, "9cf1a541a028ec349cff162989431779ed36329b7bf0f27512b10a536ebfe523"),
        CodeWindow(0x55b3, 34, "9af43d14cad6898612b65617233dd162ab7ea0644f56afc27565905ddf652dce"),
    )
    fun newerLoaderVersion(hash: String): String? = when (hash) {
        V04B_LOADER_SHA256 -> "v0.4b"
        V04B1_LOADER_SHA256 -> "v0.4b1"
        V05_LOADER_SHA256 -> "v0.5b"
        V06_LOADER_SHA256 -> "v0.6"
        else -> null
    }
    val godRequested = 0xa53e0 to 4
    val godTracked = 0xa53c0 to 1
    val godOverride = 0xa7f40 to 4
    val readinessFields = mapOf(
        "frame" to 0x84a40,
        "script_frame" to 0x84a44,
        "script_calls" to 0x84a78,
        "hook_ok" to 0x848f4,
        "guard" to 0x86d60,
    )
    val refusedWrites = intArrayOf(0xBDAA0003.toInt(), 0xBDAA0007.toInt())
}

private const val MASK = 0xffffffffL

fun parseLoaderLog(text: String): LoaderSession {
    val sessions = Regex("""pid (\d+), title (\S+), build 01\.002\.001 ok""").findAll(text).toList()
    if (sessions.isEmpty()) throw IllegalArgumentException("No compatible loader session in log")
    val session = sessions.last()
    val tail = text.substring(session.range.last + 1)
    val images = Regex("""IMAGE (0x[0-9a-fA-F]+) B 0x[0-9a-fA-F]+ T 0x[0-9a-fA-F]+ ext 0x[0-9a-fA-F]+""")
        .findAll(tail).map { it.groupValues[1] }.toList()
    if (images.size != 1) throw IllegalArgumentException("Expected exactly one IMAGE in latest session")
    val pid = session.groupValues[1].toInt()
    val base = images[0].removePrefix("0x").removePrefix("0X").toULong(16)
    if (pid <= 0 || pid.toLong() >= (1L shl 31) || base < 0x4000uL || base >= (1uL shl 47) || base % 0x1000uL != 0uL) {
        throw IllegalArgumentException("Invalid session identity")
    }
    return LoaderSession(pid, session.groupValues[2], base)
}

fun classifyReadiness(samples: List<HookSample>): ReadinessReport {
    fun report(status: String) = ReadinessReport(
        status = status,
        hookActivityObserved = status == "hook_activity_observed",
        adapterReady = false,
        liveEnabled = false,
    )
    if (samples.size < 3) return report("insufficient_samples")
    if (samples.any { it.identity != samples[0].identity }) return report("session_changed")
    if (samples.any { it.guard != 0L }) return report("guard_active")
    if (samples.any { it.hookOk != 1L }) return report("hook_not_healthy")
    if (samples.any { u32(it.frame - it.scriptFrame) >= 60L }) return report("script_lag_or_inconsistent_sample")
    for ((a, b) in samples.zipWithNext()) {
        val moving = listOf(b.frame to a.frame, b.scriptFrame to a.scriptFrame, b.scriptCalls to a.scriptCalls)
        if (moving.any { (next, prev) ->
                val delta = u32(next - prev)
                delta == 0L || delta >= (1L shl 31)
            }
        ) {
            return report("activity_not_confirmed")
        }
    }
    return report("hook_activity_observed")
}

private fun u32(value: Long): Long = value and MASK

/** Read-only dispatcher; the separately gated v0.4b1 God Mode operation is the sole experimental mutation. */
class MenuDiagnostics(
    private val pipe: BytePipe,
    private val windows: List<CodeWindow> = LeonidaBuild.signatures,
    private val newerWindows: List<CodeWindow> = if (windows == LeonidaBuild.signatures) LeonidaBuild.v04bSignatures else emptyList(),
    private val b1Windows: List<CodeWindow> = if (windows == LeonidaBuild.signatures) LeonidaBuild.v04b1Signatures else emptyList(),
    private val v05Windows: List<CodeWindow> = if (windows == LeonidaBuild.signatures) LeonidaBuild.v05Signatures else emptyList(),
    private val v06Windows: List<CodeWindow> = if (windows == LeonidaBuild.signatures) LeonidaBuild.v06Signatures else emptyList(),
) {
    internal fun request(opcode: Int, body: ByteArray = ByteArray(0)) {
        if (opcode !in intArrayOf(DebugCommands.VERSION, DebugCommands.FOREGROUND, LeonidaBuild.MEM_READ)) {
            throw IllegalArgumentException("Read-only commands only")
        }
        val header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(DebugCommands.MAGIC)
            .putInt(opcode)
            .putInt(body.size)
        pipe.send(header.array() + body)
    }

    fun version() {
        request(DebugCommands.VERSION)
        val n = exactU32()
        if (n !in 1..32) throw DiagnosticException("Unsupported protocol version")
        val text = pipe.recvExact(n.toInt()).toString(Charsets.US_ASCII).trimEnd('\u0000')
        if (text != "1.3") throw DiagnosticException("Unsupported protocol version")
    }

    fun foreground(): ForegroundIdentity {
        request(DebugCommands.FOREGROUND)
        status()
        val body = pipe.recvExact(140)
        val pid = ByteBuffer.wrap(body, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return ForegroundIdentity(pid, ascii(body, 4, 16), ascii(body, 124, 16))
    }

    fun maps(pid: Int): List<MapRange> {
        if (pid <= 0 || pid.toLong() >= (1L shl 31)) throw IllegalArgumentException("Invalid PID")
        val packet = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(DebugCommands.MAGIC)
            .putInt(LeonidaBuild.MAPS)
            .putInt(4)
            .putInt(pid)
            .array()
        pipe.send(packet)
        status()
        val count = exactU32()
        if (count > LeonidaBuild.MAX_MAPS) throw DiagnosticException("Map count exceeds limit")
        val raw = pipe.recvExact((count * 58).toInt())
        val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        return List(count.toInt()) {
            buf.position(buf.position() + 32)
            val start = buf.long.toULong()
            val end = buf.long.toULong()
            buf.long
            val prot = buf.short.toInt() and 0xFFFF
            if (start >= end) throw DiagnosticException("Invalid map range")
            MapRange(start, end, prot)
        }
    }

    fun locate(): LocateReport {
        version()
        val identity = foreground()
        fun report(status: String, version: String? = null) = LocateReport(
            status = status,
            menuFingerprintMatch = status == "menu_identified",
            menuVersion = version,
            adapterReady = false,
            liveEnabled = false,
        )
        if (identity.title != LeonidaBuild.TITLE || identity.appVersion != LeonidaBuild.APP_VERSION ||
            identity.pid <= 0 || identity.pid.toLong() >= (1L shl 31)
        ) {
            return report("unsupported_game")
        }
        val ranges = maps(identity.pid)
        val candidates = mutableListOf("v0.3 beta" to windows)
        if (newerWindows.isNotEmpty() &&
            newerWindows.map { it.offset to it.size } == windows.map { it.offset to it.size }) {
            candidates.add("v0.4b" to newerWindows)
        }
        if (b1Windows.isNotEmpty() && b1Windows.map { it.offset to it.size } == windows.map { it.offset to it.size }) {
            candidates.add("v0.4b1" to b1Windows)
        }
        if (v06Windows.isNotEmpty() && v06Windows.map { it.offset to it.size } == windows.map { it.offset to it.size }) {
            candidates.add("v0.6" to v06Windows)
        }
        if (v05Windows.isNotEmpty() && v05Windows.map { it.offset to it.size } == windows.map { it.offset to it.size }) {
            candidates.add("v0.5b" to v05Windows)
        }
        if (windows.any { window ->
                val addr = LeonidaBuild.imageBase + window.offset.toULong()
                ranges.none { it.start <= addr && addr + window.size.toULong() <= it.end && it.prot and 5 == 5 }
            }) return report("expected_code_mapping_missing")
        for ((index, window) in windows.withIndex()) {
            val digest = sha256(readWindow(identity.pid, LeonidaBuild.imageBase, window))
            candidates.removeAll { (_, profile) -> profile[index].sha256 != digest }
            if (candidates.isEmpty()) return report("menu_fingerprint_mismatch")
        }
        if (foreground() != identity) return report("session_changed")
        if (candidates.size != 1) return report("menu_fingerprint_mismatch")
        return report("menu_identified", candidates.single().first)
    }

    // Reuse the same fresh map for fingerprint and readiness field checks.
    // The caller verifies the pinned game identity first.
    private fun verifyMenu(identity: ForegroundIdentity, ranges: List<MapRange>): String {
        for (window in windows) {
            val addr = LeonidaBuild.imageBase + window.offset.toULong()
            val covered = ranges.any { range ->
                range.start <= addr && addr + window.size.toULong() <= range.end && range.prot and 5 == 5
            }
            if (!covered) return "expected_code_mapping_missing"
        }
        for (window in windows) {
            val bytes = readWindow(identity.pid, LeonidaBuild.imageBase, window)
            if (sha256(bytes) != window.sha256) return "menu_fingerprint_mismatch"
        }
        if (foreground() != identity) return "session_changed"
        return "menu_identified"
    }

    fun snapshot(pid: Int, title: String, base: ULong): ObservedGod {
        val expected = ForegroundIdentity(pid, title, LeonidaBuild.APP_VERSION)
        if (foreground() != expected) throw DiagnosticException("Foreground session changed or incompatible")
        for (window in windows) {
            val bytes = readWindow(pid, base, window)
            if (sha256(bytes) != window.sha256) throw DiagnosticException("Menu signature mismatch; no state read")
        }
        val requested = u32Of(readFixed(pid, base, LeonidaBuild.godRequested.first, LeonidaBuild.godRequested.second))
        val tracked = readFixed(pid, base, LeonidaBuild.godTracked.first, LeonidaBuild.godTracked.second)[0].toInt() and 0xFF
        val override = u32Of(readFixed(pid, base, LeonidaBuild.godOverride.first, LeonidaBuild.godOverride.second))
        if (foreground() != expected) throw DiagnosticException("Foreground session changed during observation")
        return ObservedGod(
            GodObservation("read-only", requested, tracked, override),
            adapterReady = false,
        )
    }

    /** Pinned v0.4b1 only. Reads two display-independent candidate state fields.
     * The original controller must establish their semantics before any write is considered.
     */
    fun b1GodSample(): B1GodSample {
        version()
        val identity = foreground()
        if (identity.title != LeonidaBuild.TITLE || identity.appVersion != LeonidaBuild.APP_VERSION || identity.pid <= 0)
            throw DiagnosticException("Unsupported foreground game")
        val signatures = LeonidaBuild.v04b1Signatures + listOf(
            CodeWindow(0x6f96, 64, "2269fbcad86637bfa7edc29e75a0360c135d40c9c41859dee00ad554b09fc4d7"),
            CodeWindow(0x702d, 7, "a9d7415db01b0331d3f6c067c44221ce3166291b05d3a93b76cf93d91aa21e00"),
        )
        fun read(offset: Int, size: Int, ranges: List<MapRange>, protection: Int): ByteArray {
            val address = LeonidaBuild.imageBase + offset.toULong()
            if (ranges.none { it.start <= address && address + size.toULong() <= it.end && it.prot and protection == protection })
                throw DiagnosticException("Candidate field not mapped")
            request(LeonidaBuild.MEM_READ, packRead(identity.pid, address, size))
            status()
            return pipe.recvExact(size)
        }
        fun verify(ranges: List<MapRange>) {
            for (window in signatures) {
                if (sha256(read(window.offset, window.size, ranges, 5)) != window.sha256)
                    throw DiagnosticException("v0.4b1 code fingerprint mismatch")
            }
            if (foreground() != identity) throw DiagnosticException("Foreground session changed")
        }
        val ranges = maps(identity.pid)
        verify(ranges)
        val requested = u32Of(read(0xbfcd0, 4, ranges, 1))
        val tracked = read(0xbfcb0, 1, ranges, 1)[0].toInt() and 255
        verify(maps(identity.pid))
        if (requested !in 0..1 || tracked !in 0..1) throw DiagnosticException("Unexpected candidate state")
        return B1GodSample(identity, requested, tracked)
    }

    /** Experimental, one typed setting only. No retries of the write, no writes to tracked state. */
    fun setB1God(expected: B1GodSample, enabled: Boolean, stillAllowed: () -> Boolean): B1GodSample {
        requireCompatibility("command.god")
        val target = if (enabled) 1 else 0
        if (!stillAllowed()) throw DiagnosticException("Local session no longer authorized")
        val before = b1GodSample()
        if (before != expected || before.requested != before.tracked)
            throw DiagnosticException("State or session changed. Read again before trying.")
        if (before.requested == target) return before
        val addr = LeonidaBuild.imageBase + 0xbfcd0uL
        if (maps(before.identity.pid).none { it.start <= addr && addr + 4uL <= it.end && it.prot and 3 == 3 })
            throw DiagnosticException("Requested field not mapped writable")
        if (foreground() != before.identity || !stillAllowed())
            throw DiagnosticException("Session changed before write")
        // This fixed-size, fixed-address operation is deliberately outside the read-only request dispatcher.
        sendB1GodRequested(pipe, before.identity, enabled, stillAllowed)
        // Acknowledged transfer is not proof of applied state. Only the original mod updates tracked.
        repeat(2) {
            Thread.sleep(750)
            if (!stillAllowed()) throw DiagnosticException("Write sent; session no longer authorized for readback")
            val after = b1GodSample()
            if (after.identity != before.identity) throw DiagnosticException("Write sent; game session changed")
            if (after.requested == target && after.tracked == target) return after
            if (after.requested != target) throw DiagnosticException("Requested state did not persist")
        }
        throw DiagnosticException("Write sent; tracked state did not confirm. Check original menu.")
    }

    fun v05SettingsIO(): V05SettingsIO = object : V05SettingsIO {
        override fun version() = this@MenuDiagnostics.version()
        override fun foreground() = this@MenuDiagnostics.foreground()
        override fun maps(pid: Int) = this@MenuDiagnostics.maps(pid)
        override fun read(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int) =
            b1SettingBytes(identity, ranges, offset, size, protection)
        override fun write(identity: ForegroundIdentity, setting: V05Setting, value: Int, allowed: () -> Boolean) =
            sendV05Setting(pipe, identity, setting, value, allowed)
    }

    fun v06SettingsIO(): V06SettingsIO = object : V06SettingsIO {
        override fun version() = this@MenuDiagnostics.version()
        override fun foreground() = this@MenuDiagnostics.foreground()
        override fun maps(pid: Int) = this@MenuDiagnostics.maps(pid)
        override fun read(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int) =
            b1SettingBytes(identity, ranges, offset, size, protection)
        override fun write(identity: ForegroundIdentity, setting: V06Setting, value: Int, allowed: () -> Boolean) =
            sendV06Setting(pipe, identity, setting, value, allowed)
    }

    fun v06ModIO(): V06ModIO = object : V06ModIO {
        override fun version() = this@MenuDiagnostics.version()
        override fun foreground() = this@MenuDiagnostics.foreground()
        override fun maps(pid: Int) = this@MenuDiagnostics.maps(pid)
        override fun read(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int) =
            b1SettingBytes(identity, ranges, offset, size, protection)
        override fun write(identity: ForegroundIdentity, offset: Int, value: Int, allowed: () -> Boolean) =
            sendV06ModWord(pipe, identity, offset, value, allowed)
    }

    private fun b1SettingBytes(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int): ByteArray {
        val address = LeonidaBuild.imageBase + offset.toULong()
        if (ranges.none { it.start <= address && address + size.toULong() <= it.end && it.prot and protection == protection })
            throw DiagnosticException("Expected setting mapping missing")
        request(LeonidaBuild.MEM_READ, packRead(identity.pid, address, size))
        status()
        return pipe.recvExact(size)
    }

    private fun verifyB1Settings(identity: ForegroundIdentity, ranges: List<MapRange>, settings: List<B1Setting>) {
        val signatures = LeonidaBuild.v04b1Signatures + listOf(
            CodeWindow(0x1f6b9, 64, "a948d85e009d1db3aeb912a655d60796a0acd0281575b97f1feeb5ef50d51cad"),
            CodeWindow(0x52609, 69, "d50fb7c9c2360d982c9cadaa70b744edeed4298b53aa769c80871523fb172bae")
        ) + settings.map { it.consumer }
        for (window in signatures) {
            if (sha256(b1SettingBytes(identity, ranges, window.offset, window.size, 5)) != window.sha256)
                throw DiagnosticException("v0.4b1 setting fingerprint mismatch")
        }
        for (setting in settings) {
            if (!validB1Descriptor(setting, b1SettingBytes(identity, ranges, setting.row, 32, 1)))
                throw DiagnosticException("Original menu descriptor mismatch: ${setting.label}")
        }
        if (foreground() != identity) throw DiagnosticException("Foreground session changed")
    }

    fun readB1Settings(settings: List<B1Setting>, allowed: () -> Boolean): B1SettingsSnapshot {
        requireCompatibility("command.live_settings")
        require(settings.isNotEmpty() && settings.distinct().size == settings.size && settings.size <= 6)
        if (!allowed()) throw DiagnosticException("Local session no longer authorized")
        version()
        val identity = foreground()
        if (identity.title != LeonidaBuild.TITLE || identity.appVersion != LeonidaBuild.APP_VERSION || identity.pid <= 0)
            throw DiagnosticException("Unsupported foreground game")
        val ranges = maps(identity.pid)
        verifyB1Settings(identity, ranges, settings)
        val values = settings.associateWith { setting ->
            if (!allowed()) throw DiagnosticException("Authorization withdrawn")
            u32Of(b1SettingBytes(identity, ranges, setting.offset, 4, 1)).also {
                if (!setting.accepts(it)) throw DiagnosticException("Unexpected value: ${setting.label}")
            }
        }
        if (foreground() != identity || !allowed()) throw DiagnosticException("Session changed")
        return B1SettingsSnapshot(identity, values)
    }

    fun changeB1Setting(expected: B1SettingsSnapshot, setting: B1Setting, value: Int, allowed: () -> Boolean): B1SettingsSnapshot {
        require(setting.accepts(value) && expected.values.containsKey(setting))
        val before = readB1Settings(listOf(setting), allowed)
        if (before.identity != expected.identity || before.values[setting] != expected.values[setting])
            throw DiagnosticException("Original setting changed. Read category again.")
        if (before.values[setting] == value) return before
        val address = LeonidaBuild.imageBase + setting.offset.toULong()
        if (maps(before.identity.pid).none { it.start <= address && address + 4uL <= it.end && it.prot and 3 == 3 })
            throw DiagnosticException("Setting is not mapped writable")
        if (foreground() != before.identity || !allowed()) throw DiagnosticException("Session changed before write")
        sendB1Setting(pipe, before.identity, setting, value, allowed)
        Thread.sleep(500)
        val after = readB1Settings(listOf(setting), allowed)
        if (after.identity != before.identity || after.values[setting] != value)
            throw DiagnosticException("Write sent but state not confirmed. Check original menu.")
        return after
    }


    /** Experimental read-only observation of the original v0.4b1 controller state.
     * No game memory is written by menu navigation. Only original controller input is sent.
     */
    fun readB1MenuCursor(): B1MenuCursor {
        version()
        val identity = foreground()
        if (identity.title != LeonidaBuild.TITLE || identity.appVersion != LeonidaBuild.APP_VERSION || identity.pid <= 0)
            throw DiagnosticException("Unsupported foreground game")
        val ranges = maps(identity.pid)
        val signatures = LeonidaBuild.v04b1Signatures + listOf(
            CodeWindow(0x3179e, 32, "c0da0ecd90bc777f5c72287eca2b787f3329a40c2985933bae2a3bab92dd4422"),
            CodeWindow(0x322d5, 27, "bfba3328371333f27b9ee1e127a7c9c797ba3b1077a25932b0f33e3fbc1abfe1"),
            CodeWindow(0x3252e, 34, "20fa7be5c465545b275ae2ac7cfa3d234823cf6c017459dc0f087713edce5a36")
        )
        for (window in signatures) {
            if (sha256(b1SettingBytes(identity, ranges, window.offset, window.size, 5)) != window.sha256)
                throw DiagnosticException("Original controller fingerprint mismatch")
        }
        fun field(offset: Int) = u32Of(b1SettingBytes(identity, ranges, offset, 4, 1))
        fun read(): B1MenuCursor {
            val open = field(0x9efb4)
            val blocked = field(0x9efb0)
            val page = field(0x9f004)
            val index = field(0xba0f4)
            if (open !in 0..1 || blocked !in 0..1 || page !in 0..181 || index !in 0..3000)
                throw DiagnosticException("Unexpected original menu state")
            return B1MenuCursor(identity, open == 1 && blocked == 0, page, index)
        }
        val first = read()
        if (first != read() || foreground() != identity)
            throw DiagnosticException("Menu selection changed while reading")
        return first
    }

    /** Verify a selected static row against the exact pinned-file descriptor identity. */
    fun confirmB1MenuSelection(step: B1MenuStep): B1MenuCursor {
        val cursor = readB1MenuCursor()
        if (!cursor.interactive || cursor.page != step.page || cursor.index != step.index)
            throw DiagnosticException("Selected TV menu row does not match target")
        val ranges = maps(cursor.identity.pid)
        val base = LeonidaBuild.imageBase
        val table = ByteBuffer.wrap(b1SettingBytes(cursor.identity, ranges, 0x62890 + step.page * 16, 16, 1))
            .order(ByteOrder.LITTLE_ENDIAN)
        val pointer = table.long.toULong()
        val count = table.long
        if (count !in 1..2000 || step.index.toLong() >= count ||
            pointer + (step.index * 64).toULong() != base + step.descriptorRva.toULong())
            throw DiagnosticException("Static menu table does not match target")
        val descriptor = ByteBuffer.wrap(b1SettingBytes(cursor.identity, ranges, step.descriptorRva, 16, 1))
            .order(ByteOrder.LITTLE_ENDIAN)
        if (descriptor.long != step.header || descriptor.long.toULong() != base + step.labelRva.toULong())
            throw DiagnosticException("Original menu row identity changed")
        if (readB1MenuCursor() != cursor)
            throw DiagnosticException("TV menu selection changed before input")
        return cursor
    }


    /** Verify the category page and static original category metadata before entering a list. */
    fun readB1StudioCategory(target: B1StudioTarget, selected: Boolean = false): B1MenuCursor {
        val cursor = readB1MenuCursor()
        if (!cursor.interactive || cursor.page != target.kind.categoryPage ||
            cursor.index !in 0 until (target.kind.categories + if (target.kind == B1StudioKind.CHARACTER) 1 else 0) ||
            (selected && cursor.index != target.categoryIndex))
            throw DiagnosticException("Original studio category cursor does not match")
        val ranges = maps(cursor.identity.pid)
        fun checked(window: CodeWindow, protection: Int): ByteArray {
            val bytes = b1SettingBytes(cursor.identity, ranges, window.offset, window.size, protection)
            if (sha256(bytes) != window.sha256) throw DiagnosticException("Studio category fingerprint mismatch")
            return bytes
        }
        val code = when (target.kind) {
            B1StudioKind.WEAPON -> CodeWindow(0x56808, 42, "bd7814d9578a292ea6b221b5e9714c87e06b85fa4f1f6f6104762212429f5031")
            B1StudioKind.VEHICLE -> CodeWindow(0x56eac, 60, "636e5b240df8ed2f47a28f3cdce5b4216a34416bad5a4ebdc0b1e69fc3cd0398")
            B1StudioKind.CHARACTER -> CodeWindow(0x56d94, 80, "8e2f63bde862b1d40d043a21045c0ce352782e0e90a3fa8835ac8c46c7dade7e")
        }
        checked(code, 5)
        val classes = checked(when (target.kind) {
            B1StudioKind.WEAPON -> CodeWindow(0x93480, 168, "2ea26f3044e1baabb94d9a98aa09856b7e6bbf59cc21ad65794b7cc84e8cc2c9")
            B1StudioKind.VEHICLE -> CodeWindow(0x8bbb0, 288, "ac4dd42eb52965df9cbef3be416de1c836979e2a735bf55dfc3ec501c5aa9b74")
            B1StudioKind.CHARACTER -> CodeWindow(0x8c690, 204, "be045128097d0de6a8cc52b6f54eef2e2d0908c5b8ddff11f1a4f07156739d96")
        }, 1)
        val c = ByteBuffer.wrap(classes).order(ByteOrder.LITTLE_ENDIAN)
        val at = target.category * 12
        val firstOffset = if (target.kind == B1StudioKind.CHARACTER) 4 else 0
        val first = c.getShort(at+firstOffset).toInt() and 65535
        val count = c.getShort(at+firstOffset+2).toInt() and 65535
        if (target.index >= count || first + target.index != target.ordinal || readB1MenuCursor() != cursor)
            throw DiagnosticException("Studio category or item identity changed")
        return cursor
    }

    /** Verify the generated category list against its original code and immutable resource tables.
     * No dynamic pointer is followed and no memory is modified. */
    fun readB1StudioSelection(target: B1StudioTarget, requireSelected: Boolean = false): B1MenuCursor {
        val cursor = readB1MenuCursor()
        if (!cursor.interactive || cursor.page != target.kind.page)
            throw DiagnosticException("Open the original " + target.categoryName + " item list first")
        val ranges = maps(cursor.identity.pid)
        if (target.kind == B1StudioKind.CHARACTER) {
            fun checked(window: CodeWindow, protection: Int): ByteArray {
                val bytes = b1SettingBytes(cursor.identity, ranges, window.offset, window.size, protection)
                if (sha256(bytes) != window.sha256) throw DiagnosticException("Character model fingerprint mismatch")
                return bytes
            }
            listOf(
                CodeWindow(0x57cc6, 144, "bb029892f570cb2c5ab09ee846024b3920228002a231e289c60b0580253f210b"),
                CodeWindow(0x5404d, 17, "7df3b8aa2336bdab5d87ef873cad2cf0388a96c2f0ad7d95bfee4f9d54002e1f"),
                CodeWindow(0x54083, 13, "92f364e7f3466f6483377e3871cc154042739ce0d44d6b3294032638b2fd77d0")
            ).forEach { checked(it, 5) }
            val classes = ByteBuffer.wrap(checked(CodeWindow(0x8c690, 204,
                "be045128097d0de6a8cc52b6f54eef2e2d0908c5b8ddff11f1a4f07156739d96"), 1)).order(ByteOrder.LITTLE_ENDIAN)
            checked(CodeWindow(0x7e640, 19968,
                "77ef46f5ee9aca04fed4034ddf9bd941b3e8d94459c09223fcbececd34aafca2"), 1)
            val first = classes.getShort(target.category * 12 + 4).toInt() and 65535
            val count = classes.getShort(target.category * 12 + 6).toInt() and 65535
            fun category() = u32Of(b1SettingBytes(cursor.identity, ranges, 0xd6fd0, 4, 1))
            if (category() != target.category || target.index >= count || first + target.index != target.ordinal ||
                cursor.index !in 0 until count || (requireSelected && cursor.index != target.index))
                throw DiagnosticException("Open the original " + target.categoryName + " model list first")
            if (readB1MenuCursor() != cursor || category() != target.category)
                throw DiagnosticException("Character selection changed during verification")
            return cursor
        }
        val weapon = target.kind == B1StudioKind.WEAPON
        val windows = if (weapon) listOf(
            CodeWindow(0x541a4, 24, "c6b73e38df5e2ebe0e96a89e0d87a8e4a093b8681037b465179f1f80ec1293c3"),
            CodeWindow(0x56b67, 68, "91535b56b76217bff946e4e7b1122ae0a55daa09d12c2a3d7ea080351a2c7d1b"),
            CodeWindow(0x56808, 42, "bd7814d9578a292ea6b221b5e9714c87e06b85fa4f1f6f6104762212429f5031")
        ) else listOf(
            CodeWindow(0x54131, 16, "186bad6755801a685d41ea3c94309bcd97ff79b9e45c73bbd9bcb965473b893d"),
            CodeWindow(0x56e5b, 76, "54785144253b4a7abc095db5feb929773686bfd7bd535e95140ac6e38312f10f"),
            CodeWindow(0x57620, 31, "a2ec7e402a1e8be2e7f84bd742d78899e1137bc4d077131ca81545fdd3affaa1"),
            CodeWindow(0x56eac, 60, "636e5b240df8ed2f47a28f3cdce5b4216a34416bad5a4ebdc0b1e69fc3cd0398")
        )
        fun checked(window: CodeWindow, protection: Int): ByteArray {
            val bytes = b1SettingBytes(cursor.identity, ranges, window.offset, window.size, protection)
            if (sha256(bytes) != window.sha256) throw DiagnosticException("Studio fingerprint mismatch")
            return bytes
        }
        windows.forEach { checked(it, 5) }
        val categoryAddress = if (weapon) 0xd3c24 else 0xd3c20
        fun category() = u32Of(b1SettingBytes(cursor.identity, ranges, categoryAddress, 4, 1))
        if (category() != target.category) throw DiagnosticException("Wrong category. Open " + target.categoryName)
        val classes = checked(if (weapon)
            CodeWindow(0x93480, 168, "2ea26f3044e1baabb94d9a98aa09856b7e6bbf59cc21ad65794b7cc84e8cc2c9")
            else CodeWindow(0x8bbb0, 288, "ac4dd42eb52965df9cbef3be416de1c836979e2a735bf55dfc3ec501c5aa9b74"), 1)
        val entries = checked(if (weapon)
            CodeWindow(0x8a450, 3108, "c910fe29694e669b7edb3f492b3e935409b3a230cca00c83288c02b6e77f88d4")
            else CodeWindow(0x88fe0, 5232, "929799b90f41b3bc6b671a28e9219ae0280726a1182f1b5afb72884f9c8fcc67"), 1)
        val labels = checked(if (weapon)
            CodeWindow(0x8d8e0, 1696, "6b167c5a1d47e1a97dbf7a2f9f5912ab484806226734e6060153aa390ae7ad8a")
            else CodeWindow(0x8cce0, 786, "81e7fcc92033281112ac6afa4d9d1def2c776d9147bfdfb633c3f0b7a2bf6edb"), 1)
        validateB1StudioResource(target, classes, entries, labels)
        val c = ByteBuffer.wrap(classes).order(ByteOrder.LITTLE_ENDIAN)
        val count = c.getShort(target.category * 12 + 2).toInt() and 65535
        if (cursor.index !in 0 until count || (requireSelected && cursor.index != target.index))
            throw DiagnosticException("Original studio selection does not match")
        if (category() != target.category || readB1MenuCursor() != cursor)
            throw DiagnosticException("Studio selection changed during verification")
        return cursor
    }

    /** Read only the bounded vehicle-name cache populated by the original menu. */
    fun readB1VehicleNames(): Map<Int, String> {
        val cursor = readB1MenuCursor()
        val ranges = maps(cursor.identity.pid)
        fun read(offset: Int, size: Int, protection: Int = 1) =
            b1SettingBytes(cursor.identity, ranges, offset, size, protection)
        if (sha256(read(0x57620, 31, 5)) != "a2ec7e402a1e8be2e7f84bd742d78899e1137bc4d077131ca81545fdd3affaa1" ||
            sha256(read(0x88fe0, 5232)) != "929799b90f41b3bc6b671a28e9219ae0280726a1182f1b5afb72884f9c8fcc67")
            throw DiagnosticException("Vehicle cache fingerprint mismatch")
        val flags = read(0xa9bb0, 327)
        val names = read(0xa9d00, 327 * 28)
        if (foreground() != cursor.identity) throw DiagnosticException("Session changed during name lookup")
        return (0 until 327).mapNotNull { i ->
            if (flags[i].toInt() == 0) return@mapNotNull null
            val raw = names.copyOfRange(i * 28, (i+1) * 28)
            val end = raw.indexOf(0)
            if (end <= 0) return@mapNotNull null
            val name = String(raw, 0, end, Charsets.UTF_8)
            if (name.isBlank() || name.any { it.isISOControl() || it == '\uFFFD' }) null else i to name
        }.toMap()
    }

    private fun verifyAnimationCode(cursor: B1MenuCursor, ranges: List<MapRange>) {
        for (window in listOf(
            CodeWindow(0x18d2d, 142, "40f3987bfe9587e5f7b67dda59d8f518ce737e866f1d71734c11ac9b313a471a"),
            CodeWindow(0x586e4, 63, "384fc890635f7484d2ac178eefffb18609a02020b0413c0404a15ed29a4471ad"),
            CodeWindow(0x32801, 89, "f17b4b4ce507b2d420dee2ab65ff6a6be24978f6a3f617d95de8f33ff3ef83a2"),
            CodeWindow(0x55c44, 49, "85915f1360de4c775111e632011073c18f937af1002db327ffcda6b309eda5d9"),
            CodeWindow(0x185e6, 128, "7547a24421236029a92711cddf1765e86b6a0886c56c82849cc97c160ca5bedf")
        )) if (sha256(b1SettingBytes(cursor.identity, ranges, window.offset, window.size, 5)) != window.sha256)
            throw DiagnosticException("Animation menu fingerprint mismatch")
    }
    /** Original menu's asynchronous dictionary browser. Missing cache entries must never be activated. */
    fun readB1AnimationBranch(parent: B1AnimationNode, child: B1AnimationNode, selected: Boolean): B1MenuCursor {
        val cursor = readB1MenuCursor()
        if (!cursor.interactive || cursor.page != 70 || parent.count <= 0 ||
            child.id !in parent.first until parent.first+parent.count ||
            cursor.index !in 0 until parent.count || (selected && cursor.index != child.id-parent.first))
            throw DiagnosticException("Animation branch cursor mismatch")
        val ranges = maps(cursor.identity.pid)
        verifyAnimationCode(cursor, ranges)
        fun field(offset: Int) = u32Of(b1SettingBytes(cursor.identity, ranges, offset, 4, 1))
        if (field(0x9c14c) != parent.id || field(0x9c150) != parent.first || field(0x9c154) != parent.count ||
            field(0x9c180) != -1) throw DiagnosticException("Original animation branch not ready")
        if (selected) {
            val start = field(0x9c158)
            val count = field(0x9c15c)
            val index = child.id-parent.first
            if (field(0x9c160) != parent.id || start < 0 || count !in 1..64 || index !in start until start+count)
                throw DiagnosticException("Waiting for original animation row cache")
            val raw = b1SettingBytes(cursor.identity, ranges, 0xcbe20+(index-start)*32, 32, 1)
            val node = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            val label = String(raw,8,raw.copyOfRange(8,32).indexOf(0).let { if (it < 0) 24 else it },Charsets.UTF_8)
            if (node.int != child.first || node.int != child.count || label != child.label)
                throw DiagnosticException("Original animation node identity mismatch")
        }
        if (readB1MenuCursor() != cursor || field(0x9c14c) != parent.id)
            throw DiagnosticException("Animation branch changed")
        return cursor
    }

    fun readB1AnimationClips(dictionary: B1AnimationNode): B1ClipSnapshot {
        require(dictionary.count == 0)
        val cursor = readB1MenuCursor()
        if (!cursor.interactive || cursor.page != 71) throw DiagnosticException("Open selected animation dictionary first")
        val ranges = maps(cursor.identity.pid)
        verifyAnimationCode(cursor, ranges)
        fun field(offset: Int) = u32Of(b1SettingBytes(cursor.identity, ranges, offset, 4, 1))
        val hash = field(0x9c268)
        val count = field(0x9c26c)
        if (hash != dictionary.first || field(0x9c27c) != 2 || count !in 1..256)
            throw DiagnosticException("Original animation clip list not ready or empty")
        val hashes = ByteBuffer.wrap(b1SettingBytes(cursor.identity, ranges, 0x9c2a0, count*4, 1)).order(ByteOrder.LITTLE_ENDIAN)
        val names = b1SettingBytes(cursor.identity, ranges, 0xc9e20, count*32, 1)
        val clips = (0 until count).map { i ->
            val h = hashes.int
            val raw = names.copyOfRange(i*32,(i+1)*32)
            val end = raw.indexOf(0).let { if (it < 0) 32 else it }
            val name = String(raw,0,end,Charsets.UTF_8).takeIf { it.isNotBlank() && it.none { c -> c.isISOControl() || c == '\uFFFD' } }
                ?: "Clip 0x%08X".format(h)
            B1AnimationClip(i+1,h,name)
        }
        if (cursor.index !in 0..count || readB1MenuCursor() != cursor || field(0x9c268) != hash ||
            field(0x9c26c) != count || field(0x9c27c) != 2) throw DiagnosticException("Animation clip list changed")
        return B1ClipSnapshot(cursor,hash,clips)
    }


    /** Original wardrobe rows, with runtime identity checked again before input. */
    fun readB1OutfitSnapshot(): B1OutfitSnapshot {
        val cursor = readB1MenuCursor()
        if (!cursor.interactive || cursor.page !in listOf(20,22,23,24,25,26,27))
            throw DiagnosticException("Open a supported wardrobe list")
        val ranges = maps(cursor.identity.pid)
        fun read(offset: Int, size: Int, protection: Int = 1) =
            b1SettingBytes(cursor.identity, ranges, offset, size, protection)
        fun field(offset: Int) = u32Of(read(offset,4))
        fun checked(offset: Int, size: Int, hash: String, protection: Int = 5): ByteArray {
            val bytes = read(offset,size,protection)
            if (sha256(bytes) != hash) throw DiagnosticException("Wardrobe fingerprint mismatch")
            return bytes
        }
        checked(0x56d08,67,"3492d5360f83564d73f52e107d6adb2d2e25db30ed29a476767f466a081a3658")
        val fields = mutableListOf<Int>()
        val rows = when (cursor.page) {
            22 -> outfitRootRows()
            25 -> {
                checked(0x5698d,111,"99136e0ad9c3f3b08a65258ac6f047b2d47dfedce62a1649f1aa43b81d7110ea")
                val cat = field(0xd725c); val first = field(0xd7008); val count = field(0xd6fe8)
                require(cat in 0..9 && first in 0..514 && count in 1..515-first)
                fields.addAll(listOf(cat,first,count))
                val data = checked(0x83440,10300,"386f6c619dfd93a6962e7f4cefeab9f91a8fce06140fb2c100507c431fe558cf",1)
                val labels = checked(0x85c80,8085,"c9caff6bd4173213e439a2fea42b9e0dcd20917fddc137a3353768c1180cc53d",1)
                val table = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
                (0 until count).map { i ->
                    val at=(first+i)*20
                    require(data[at+18].toInt() == cat)
                    val offset=table.getInt(at+8)
                    require(offset in labels.indices)
                    val end=(offset until labels.size).firstOrNull { labels[it] == 0.toByte() } ?: labels.size
                    val name=String(labels,offset,end-offset,Charsets.UTF_8).replace("&amp;","&")
                    B1OutfitRow(i,name,MenuPad.CROSS,first+i)
                }
            }
            24 -> {
                checked(0x56aa4,93,"257cf5d62593bb44a38bf6ee13f646797db092eecb1609ae6a07d347f6ddd1a7")
                val sub=field(0xd7260); require(sub in 0..530)
                fields.add(sub)
                listOf("Male","Female","Other").mapIndexed { i,name ->
                    val count=field(0xd6fd8+i*4); require(count in 0..2999)
                    fields.add(count)
                    B1OutfitRow(i,"$name ($count)",MenuPad.CROSS,i)
                }
            }
            23 -> {
                checked(0x56832,90,"63e2fab3bf50e697969597c76e866973015ec15b9b709f4a86175ea21ba70d6e")
                val sub=field(0xd7260); val gender=field(0xd6fe4); require(sub in 0..530 && gender in 0..2)
                val first=field(0xd700c+gender*4); val count=field(0xd6fd8+gender*4)
                // b4e30 is the fixed original wardrobe item array; bound reads to its allocation.
                require(first in 0..2560 && count in 0..2560-first)
                fields.addAll(listOf(sub,gender,first,count))
                val data=if(count>0) ByteBuffer.wrap(read(0xb4e30+first*8,count*8)).order(ByteOrder.LITTLE_ENDIAN) else null
                listOf(B1OutfitRow(0,"Undo / restore original",MenuPad.CROSS)) + (0 until count).map { i ->
                    val hash=data!!.getInt(i*8)
                    B1OutfitRow(i+1,"Item ${i+1} · %08X".format(hash),MenuPad.CROSS,hash)
                }
            }
            26 -> {
                checked(0x56770,112,"bcbb385f2c4fabecca82a908f702478cf0749e981a3b8e3d5525033782ce813a")
                val count=field(0x9f718); require(count in 0..24)
                fields.add(count)
                if (count==0) emptyList() else {
                    val data=ByteBuffer.wrap(read(0x9f7e0,count*40)).order(ByteOrder.LITTLE_ENDIAN)
                    val labels=read(0xa10b0,count*96)
                    (0 until count).mapNotNull { i ->
                        val id=data.getInt(i*40); val variants=data.getInt(i*40+36)
                        require(variants in 0..8)
                        fields.add(id); fields.add(variants)
                        if(variants<2) null else {
                            val start=i*96
                            val end=(start until start+96).firstOrNull { labels[it]==0.toByte() } ?: start+96
                            val name=String(labels,start,end-start,Charsets.UTF_8).takeIf { it.isNotBlank() && it.none { c -> c.isISOControl() } } ?: "Garment ${i+1}"
                            B1OutfitRow(i,"$name · $variants variants",MenuPad.RIGHT,id)
                        }
                    }
                }
            }
            27 -> {
                checked(0x56cb8,34,"46f17a6e6e53ae21091a57d0f71223f94440a96d8d07d3f3d7944a6b43aab204")
                checked(0x57694,66,"ef32f37dc2c7b9d203967ca0386435769e39b290f08865fa2355ddf628afb887")
                val counts=ByteBuffer.wrap(read(0xa5a90,39*4)).order(ByteOrder.LITTLE_ENDIAN)
                val pointers=ByteBuffer.wrap(read(0xa9650,39*8)).order(ByteOrder.LITTLE_ENDIAN)
                (0 until 39).mapNotNull { i ->
                    val count=counts.getInt(i*4); require(count in 0..4096); fields.add(count)
                    val ptr=pointers.getLong(i*8).toULong()
                    if (count<2) null else {
                        val fixed=when(i) { 0 -> "Build"; 1 -> "Muscle"; else -> null }
                        val range=ranges.firstOrNull { ptr>=it.start && ptr<it.end && it.prot and 1 == 1 }
                        val name=if(fixed!=null) fixed else if(ptr>0uL && range!=null) {
                            val size=minOf(96uL,range.end-ptr).toInt()
                            request(LeonidaBuild.MEM_READ,packRead(cursor.identity.pid,ptr,size)); status()
                            val raw=pipe.recvExact(size)
                            val end=raw.indexOf(0).let { if(it<0) raw.size else it }
                            String(raw,0,end,Charsets.UTF_8).takeIf { it.isNotBlank() && it.none { c -> c.isISOControl() || c=='\uFFFD' } } ?: "Body adjustment ${i+1}"
                        } else "Body adjustment ${i+1}"
                        B1OutfitRow(i,"$name · $count options",MenuPad.RIGHT,i)
                    }
                }
            }
            else -> {
                checked(0x56dec,90,"5cca1be4093d8f1357063a913c28532e3b8b352fb34098b4e05e993732397217")
                val count=field(0xd6fd4); require(count in 0..2000)
                fields.add(count)
                if(count==0) emptyList() else {
                    val ptr=ByteBuffer.wrap(read(0xd7000,8)).order(ByteOrder.LITTLE_ENDIAN).long.toULong()
                    val bytes=count*32
                    require(ptr>0uL && ptr+bytes.toULong()>ptr && ranges.any { it.start<=ptr && ptr+bytes.toULong()<=it.end && it.prot and 1 == 1 })
                    request(LeonidaBuild.MEM_READ,packRead(cursor.identity.pid,ptr,bytes)); status()
                    val data=ByteBuffer.wrap(pipe.recvExact(bytes)).order(ByteOrder.LITTLE_ENDIAN)
                    fields.add(ptr.toInt()); fields.add((ptr shr 32).toInt())
                    (0 until count).map { i ->
                        val hash=data.getInt(i*32)
                        B1OutfitRow(i,"Ready outfit ${i+1} · %08X".format(hash),MenuPad.CROSS,hash)
                    }
                }
            }
        }
        if (readB1MenuCursor()!=cursor || (rows.isNotEmpty() && cursor.page !in listOf(26,27) && cursor.index !in rows.indices))
            throw DiagnosticException("Wardrobe list changed during read")
        return B1OutfitSnapshot(cursor,fields,rows)
    }


    /** Direct command session: verifies the exact menu and a progressing original script tick.
     * Does not open the menu, alter its cursor, install code or require PBS. */
    private fun directSession(allowed: () -> Boolean): Pair<ForegroundIdentity,List<MapRange>> {
        requireCompatibility("command.direct")
        if(!allowed()) throw DiagnosticException("Confirm offline story mode")
        version()
        val identity=foreground()
        if(identity.title!=LeonidaBuild.TITLE || identity.appVersion!=LeonidaBuild.APP_VERSION || identity.pid<=0)
            throw DiagnosticException("Unsupported foreground game")
        val ranges=maps(identity.pid)
        val signatures=LeonidaBuild.v04b1Signatures + listOf(
            CodeWindow(0x8e,72,"157e7c71dc323fc5a1c1803478f232b0b9ead7c1dda7afea9ffcc6cd8884c75e"),
            CodeWindow(0x103,24,"ff4083702618e4d8933920aef3ce7414a5f67096df4297ee387e040a329f4c1e"),
            CodeWindow(0x54552,1365,"e1465ff00e4da624e80c3b804a773dd6e6953d10630220c6d7a0e8cf7e136d25"))
        for(window in signatures) verifyDirectWindow(identity,ranges,window,5)
        fun tick()=u32Of(b1SettingBytes(identity,ranges,0x9cd38,4,1))
        val before=tick()
        var progressed=false
        repeat(10) {
            if(!progressed) {
                Thread.sleep(100)
                if(!allowed()) throw DiagnosticException("Authorization withdrawn")
                progressed=tick()!=before
            }
        }
        if(!progressed) throw DiagnosticException("Original script tick is not active")
        directGuard(identity,ranges,allowed)
        return identity to ranges
    }

    private fun requireCompatibility(feature: String) {
        // This adapter is compiled for b1 only. Live code windows below independently verify
        // the foreground executable before any write; an imported file is never live proof.
        dev.leonidaremote.compatibility.CapabilityRegistry(
            dev.leonidaremote.compatibility.CompatibilityProfiles.detect(LeonidaBuild.V04B1_LOADER_SHA256)
        ).requireCommand(feature, LeonidaBuild.V04B1_LOADER_SHA256)
    }

    private fun verifyDirectWindow(identity: ForegroundIdentity,ranges: List<MapRange>,window: CodeWindow,protection: Int): ByteArray {
        val data=b1SettingBytes(identity,ranges,window.offset,window.size,protection)
        if(sha256(data)!=window.sha256) throw DiagnosticException("Direct command profile mismatch")
        return data
    }
    private fun directGuard(identity: ForegroundIdentity,ranges: List<MapRange>,allowed: () -> Boolean) {
        if(!allowed() || foreground()!=identity ||
            u32Of(b1SettingBytes(identity,ranges,0x9efb0,4,1))!=0 ||
            u32Of(b1SettingBytes(identity,ranges,0x9eff0,4,1))!=0 ||
            u32Of(b1SettingBytes(identity,ranges,0x9efb4,4,1))!=0)
            throw DiagnosticException("Game blocked or original menu open; close menu and resume story mode")
    }
    private fun directWord(identity: ForegroundIdentity,ranges: List<MapRange>,offset: Int): Int =
        u32Of(b1SettingBytes(identity,ranges,offset,4,1))

    private fun directPublish(identity: ForegroundIdentity,ranges: List<MapRange>,offset: Int,
                              value: Int,idle: Int,label: String,allowed: () -> Boolean,verifyArgument: (() -> Boolean)? = null,effect:B1Effect?=null,location:B1Location?=null,catalogObject:B1CatalogObject?=null): B1DirectReceipt {
        directGuard(identity,ranges,allowed)
        if(directWord(identity,ranges,offset)!=idle) throw DiagnosticException("Previous original command still pending")
        val address=LeonidaBuild.imageBase+offset.toULong()
        if(ranges.none { it.start<=address && address+4uL<=it.end && it.prot and 3==3 })
            throw DiagnosticException("Command word not mapped writable")
        directGuard(identity,ranges,allowed)
        if(verifyArgument!=null && !verifyArgument()) throw DiagnosticException("Selected argument changed before command")
        if(directWord(identity,ranges,offset)!=idle) throw DiagnosticException("Command mailbox changed")
        if(effect!=null) {
            require(offset==0xb3808 && value==effect.hash)
            sendB1Effect(pipe,identity,effect,allowed)
        } else if(location!=null) {
            require(offset==0x9f07c && value==location.kind.command)
            sendB1LocationRequest(pipe,identity,location,allowed)
        } else if(catalogObject!=null) {
            require(offset==0xb9e30 && value==0x100000+catalogObject.index)
            sendB1CatalogObject(pipe,identity,catalogObject,allowed)
        } else sendB1DirectWord(pipe,identity,offset,value,allowed)
        // Never retry a one-shot command after sending it, even when readback is inconclusive.
        repeat(25) {
            Thread.sleep(120)
            if(!allowed() || foreground()!=identity) return B1DirectReceipt(label,B1DirectOutcome.UNCONFIRMED)
            val observed=directWord(identity,ranges,offset)
            if(observed==idle) return B1DirectReceipt(label,B1DirectOutcome.CONSUMED)
            if(observed!=value) return B1DirectReceipt(label,B1DirectOutcome.UNCONFIRMED)
        }
        return B1DirectReceipt(label,B1DirectOutcome.UNCONFIRMED)
    }

    fun executeB1DirectAction(action: B1DirectAction,allowed: () -> Boolean): B1DirectReceipt {
        val (identity,ranges)=directSession(allowed)
        verifyDirectWindow(identity,ranges,action.consumer,5)
        val descriptor=ByteBuffer.wrap(b1SettingBytes(identity,ranges,action.row,16,1)).order(ByteOrder.LITTLE_ENDIAN)
        if(descriptor.long!=action.header || descriptor.long.toULong()!=LeonidaBuild.imageBase+action.labelRva.toULong())
            throw DiagnosticException("Original action descriptor mismatch")
        return directPublish(identity,ranges,action.mailbox,action.value,0,action.label,allowed)
    }

    fun executeB1QuickAnimation(animation: B1QuickAnimation,allowed: () -> Boolean): B1DirectReceipt {
        val (identity,ranges)=directSession(allowed)
        verifyDirectWindow(identity,ranges,B1DirectAction.STOP_ANIMATION.consumer,5)
        verifyDirectWindow(identity,ranges,CodeWindow(0x45f0a,128,"cdf18ac1ca4c282507031148f9924513f0fe69cf96afda096cf55f9ee492dcc0"),5)
        val table=b1SettingBytes(identity,ranges,0x62010,67*16,1)
        val fixed=ByteArray(67*8)
        for(i in 0 until 67) table.copyInto(fixed,i*8,i*16,i*16+8)
        if(sha256(fixed)!="e051b585ebb4d949eedf54dd4aaad918e20e60fd60f23e1740925713420d0169")
            throw DiagnosticException("Original quick animation table mismatch")
        return directPublish(identity,ranges,0xc9cd8,animation.command,0,animation.label,allowed)
    }

    fun executeB1DirectStudio(target: B1StudioTarget,allowed: () -> Boolean): B1DirectReceipt {
        val (identity,ranges)=directSession(allowed)
        fun checked(window: CodeWindow,protection: Int=1)=verifyDirectWindow(identity,ranges,window,protection)
        if(target.kind==B1StudioKind.CHARACTER) {
            checked(CodeWindow(0x1dd0a,224,"3ce6e09d4a0e82a57cc5fb3942f1d76138ca9c42e627e2760b2a05e3da8cb42c"),5)
            checked(CodeWindow(0x1df81,70,"0f64c42c16a66c0fb45c4135f73097c7e1b41fce3eff11d554949e9a39fe7110"),5)
            val classes=ByteBuffer.wrap(checked(CodeWindow(0x8c690,204,"be045128097d0de6a8cc52b6f54eef2e2d0908c5b8ddff11f1a4f07156739d96"))).order(ByteOrder.LITTLE_ENDIAN)
            checked(CodeWindow(0x7e640,19968,"77ef46f5ee9aca04fed4034ddf9bd941b3e8d94459c09223fcbececd34aafca2"))
            require(target.category in 0..16 && target.index>=0 && target.ordinal in 0..1663)
            val first=classes.getShort(target.category*12+4).toInt() and 65535
            val count=classes.getShort(target.category*12+6).toInt() and 65535
            require(target.index<count && first+target.index==target.ordinal)
            directGuard(identity,ranges,allowed)
            if(directWord(identity,ranges,0x9f148)!=0 || directWord(identity,ranges,0x9f0c0)!=0)
                throw DiagnosticException("Original model change still running")
            val arg=LeonidaBuild.imageBase+0x9f14cuL
            if(ranges.none { it.start<=arg && arg+4uL<=it.end && it.prot and 3==3 })
                throw DiagnosticException("Model argument not writable")
            sendB1DirectWord(pipe,identity,0x9f14c,target.ordinal,allowed)
            if(directWord(identity,ranges,0x9f14c)!=target.ordinal || directWord(identity,ranges,0x9f0c0)!=0)
                throw DiagnosticException("Model argument changed before publish")
            return directPublish(identity,ranges,0x9f148,2,0,target.name,allowed)
        }
        val weapon=target.kind==B1StudioKind.WEAPON
        val classes=checked(if(weapon) CodeWindow(0x93480,168,"2ea26f3044e1baabb94d9a98aa09856b7e6bbf59cc21ad65794b7cc84e8cc2c9")
            else CodeWindow(0x8bbb0,288,"ac4dd42eb52965df9cbef3be416de1c836979e2a735bf55dfc3ec501c5aa9b74"))
        val rows=checked(if(weapon) CodeWindow(0x8a450,3108,"c910fe29694e669b7edb3f492b3e935409b3a230cca00c83288c02b6e77f88d4")
            else CodeWindow(0x88fe0,5232,"929799b90f41b3bc6b671a28e9219ae0280726a1182f1b5afb72884f9c8fcc67"))
        val labels=checked(if(weapon) CodeWindow(0x8d8e0,1696,"6b167c5a1d47e1a97dbf7a2f9f5912ab484806226734e6060153aa390ae7ad8a")
            else CodeWindow(0x8cce0,786,"81e7fcc92033281112ac6afa4d9d1def2c776d9147bfdfb633c3f0b7a2bf6edb"))
        validateB1StudioResource(target,classes,rows,labels)
        checked(if(weapon) CodeWindow(0x12882,160,"ec87994629cd846543a35a42fc2d5734e80db54ea4141cc9ee45210224c2a0dc")
            else CodeWindow(0x2883,96,"7bfede7a84a9268aa92109e617d332834d8491bdada7e1e6d786ac360faccd4e"),5)
        return directPublish(identity,ranges,if(weapon) 0xc7450 else 0x9c0f0,
            if(weapon) target.ordinal+1 else target.ordinal,if(weapon) 0 else -1,target.name,allowed)
    }


    /** The wardrobe consumer resolves the original catalog hash against the current actor.
     * It refuses invalid items itself; a consumed request is not an applied garment. */
    fun executeB1DirectWardrobe(entry: B1WardrobeEntry,allowed: () -> Boolean): B1DirectReceipt {
        val (identity,ranges)=directSession(allowed)
        val garment=entry.kind==B1WardrobeKind.GARMENT
        verifyDirectWindow(identity,ranges,if(garment)
            CodeWindow(0x1c961,120,"77695da1d71b2fb25402fea01c3b261e64acad86926c39488ac02bc1bbd923e3")
            else CodeWindow(0x1c7ad,43,"96a2794e917be3df0b2a4573a97886ea8ea17a2a3c471efda164d9decdeb5c03"),5)
        verifyDirectWindow(identity,ranges,if(garment)
            CodeWindow(0x547c3,55,"c17425ce29bf3498aea50658cff19b28888531f74d8107502d57c37806679458")
            else CodeWindow(0x54757,56,"a4976c4f2b57b948e396b19a1dbe738a1f3117ef5751976be16d073ab83aef83"),5)
        val offset=if(garment) 0x9f1b8 else 0x9f178
        val address=LeonidaBuild.imageBase+offset.toULong()
        if(ranges.none { it.start<=address && address+4uL<=it.end && it.prot and 3==3 })
            throw DiagnosticException("Wardrobe request is not writable")
        fun idle()=listOf(0x9f178,0x9f1b8,0x9f1bc,0x9f1c0,0x9f190,0x9f0f0,0x9f0c0,0x9f148)
            .all { directWord(identity,ranges,it)==0 }
        directGuard(identity,ranges,allowed)
        if(!idle()) throw DiagnosticException("Wait for the original wardrobe/model operation to finish")
        directGuard(identity,ranges,allowed)
        if(!idle()) throw DiagnosticException("Wardrobe state changed")
        sendB1Wardrobe(pipe,identity,entry,allowed)
        repeat(40) {
            Thread.sleep(120)
            if(!allowed() || foreground()!=identity) return B1DirectReceipt(entry.label,B1DirectOutcome.UNCONFIRMED)
            val current=directWord(identity,ranges,offset)
            if(current==0) return B1DirectReceipt(entry.label,B1DirectOutcome.CONSUMED)
            if(current!=entry.hash) return B1DirectReceipt(entry.label,B1DirectOutcome.UNCONFIRMED)
        }
        return B1DirectReceipt(entry.label,B1DirectOutcome.UNCONFIRMED)
    }

    private fun verifyDictionaryDispatch(identity: ForegroundIdentity,ranges: List<MapRange>) {
        for(window in listOf(
            CodeWindow(0x3285b,70,"02f177768ee74c97608a25438929784692ff0ad4fe220ae18d707952d3ff2e47"),
            CodeWindow(0x18ae6,418,"9013c6c29952ad47b35a892a0f9e7d208f79b4b13e4b610d4c6d856825b2d6f8"),
            CodeWindow(0x185cc,156,"e784a47927564a991873e71c400cc93302115eba8425da373dba2972a1babfb5"),
            CodeWindow(0x197a0,146,"154d1d858331fa35c4e6d092e22092141ad74d10320074bf7d7bcbbe787ecb77")
        )) verifyDirectWindow(identity,ranges,window,5)
    }
    private fun directClipList(identity: ForegroundIdentity,ranges: List<MapRange>,dictionary: Int): B1DirectClipList {
        fun field(offset: Int)=directWord(identity,ranges,offset)
        if(field(0x9c268)!=dictionary || field(0x9c27c)!=2)
            throw DiagnosticException("Original dictionary is not ready")
        val count=field(0x9c26c)
        require(count in 0..256)
        if(count==0) return B1DirectClipList(identity,dictionary,emptyList())
        val hashes=ByteBuffer.wrap(b1SettingBytes(identity,ranges,0x9c2a0,count*4,1)).order(ByteOrder.LITTLE_ENDIAN)
        val names=b1SettingBytes(identity,ranges,0xc9e20,count*32,1)
        val clips=(0 until count).map { i ->
            val hash=hashes.int
            val raw=names.copyOfRange(i*32,(i+1)*32)
            val length=raw.indexOf(0).let { if(it<0) 32 else it }
            val label=String(raw,0,length,Charsets.UTF_8).takeIf {
                it.isNotBlank() && it.none { c -> c.isISOControl() || c=='\uFFFD' }
            } ?: "Clip 0x%08X".format(hash)
            B1DirectClip(i,hash,label)
        }
        if(foreground()!=identity || field(0x9c268)!=dictionary || field(0x9c27c)!=2 || field(0x9c26c)!=count)
            throw DiagnosticException("Dictionary changed while reading clips")
        return B1DirectClipList(identity,dictionary,clips)
    }

    /** Closed-overlay dictionary load: temporarily select the original script's enumeration gate.
     * No rendered menu, cursor movement, input pulses, executable patch or injected call.
     * The page selector is returned to root in finally if the original session still owns it. */
    fun loadB1DirectDictionary(route: List<B1AnimationNode>,allowed: () -> Boolean): B1DirectClipList {
        require(validB1AnimationRoute(route) && route.last().first!=0)
        val dictionary=route.last().first
        val (identity,ranges)=directSession(allowed)
        verifyDictionaryDispatch(identity,ranges)
        fun field(offset: Int)=directWord(identity,ranges,offset)
        if(field(0x9c268)==dictionary && field(0x9c27c)==2)
            return directClipList(identity,ranges,dictionary)
        if(field(0x9f004)!=0 || field(0x9c27c)==1 || field(0x9c168)!=0 || field(0xc9cd8)!=0)
            throw DiagnosticException("Original animation browser is busy or not at its closed root")
        fun writable(f: B1DictionaryField) {
            val address=LeonidaBuild.imageBase+f.offset.toULong()
            if(ranges.none { it.start<=address && address+4uL<=it.end && it.prot and 3==3 })
                throw DiagnosticException("Original dictionary field not writable")
        }
        B1DictionaryField.values().forEach { writable(it) }
        fun put(f: B1DictionaryField,v: Int) {
            directGuard(identity,ranges,allowed)
            sendB1DictionaryField(pipe,identity,f,v,allowed)
            if(field(f.offset)!=v) throw DiagnosticException("Dictionary request state changed")
        }
        // Stage all request fields before enabling the original script's page gate.
        var stagedState=false
        var attemptedLease=false
        try {
            put(B1DictionaryField.HASH,dictionary)
            put(B1DictionaryField.COUNT,0)
            put(B1DictionaryField.NAME_PROGRESS,0)
            put(B1DictionaryField.NAME_BATCH,0)
            put(B1DictionaryField.TICKS,0)
            stagedState=true
            put(B1DictionaryField.STATE,1)
            if(field(0x9f004)!=0) throw DiagnosticException("Original page changed before dictionary load")
            attemptedLease=true
            // Script advances its state immediately, so the page need not remain unchanged after publish.
            directGuard(identity,ranges,allowed)
            sendB1DictionaryField(pipe,identity,B1DictionaryField.HIDDEN_PAGE,71,allowed)
            repeat(90) {
                Thread.sleep(120)
                directGuard(identity,ranges,allowed)
                if(field(0x9f004)!=71 || field(0x9c268)!=dictionary)
                    throw DiagnosticException("Original dictionary session changed")
                when(field(0x9c27c)) {
                    2 -> {
                        val count=field(0x9c26c)
                        if(count==0 || field(0x9c270)>=count)
                            return directClipList(identity,ranges,dictionary)
                    }
                    -1,-2 -> throw DiagnosticException("Original game could not load this dictionary")
                }
            }
            throw DiagnosticException("Dictionary did not finish loading")
        } finally {
            // Only release a selector we still own, even if UI authorization was withdrawn.
            fun ownsDictionary()=foreground()==identity && field(0x9efb4)==0 && field(0x9c268)==dictionary
            if(attemptedLease && ownsDictionary() && field(0x9f004)==71) {
                // Ownership was checked above. Never issue nested debugger requests inside a write handshake.
                sendB1DictionaryField(pipe,identity,B1DictionaryField.HIDDEN_PAGE,0) { true }
                if(field(0x9f004)!=0) throw DiagnosticException("Dictionary page cleanup not confirmed")
            }
            if(stagedState && ownsDictionary() && field(0x9f004)==0 && field(0x9c27c)==1) {
                sendB1DictionaryField(pipe,identity,B1DictionaryField.STATE,0) { true }
                if(field(0x9c27c)!=0) throw DiagnosticException("Pending dictionary cleanup not confirmed")
            }
        }
    }

    fun executeB1DirectClip(expected: B1DirectClipList,clip: B1DirectClip,allowed: () -> Boolean): B1DirectReceipt {
        val (identity,ranges)=directSession(allowed)
        verifyDictionaryDispatch(identity,ranges)
        require(expected.identity==identity && clip in expected.clips && clip.index in 0..255)
        val current=directClipList(identity,ranges,expected.dictionary)
        if(current.clips.getOrNull(clip.index)?.hash!=clip.hash ||
            current.clips.map { it.hash }!=expected.clips.map { it.hash })
            throw DiagnosticException("Original dictionary changed; reload it before playing")
        return directPublish(identity,ranges,0xc9cd8,0x1000+clip.index,0,clip.label,allowed)
    }


    private fun wardrobeIdle(identity: ForegroundIdentity,ranges: List<MapRange>): Boolean =
        listOf(0x9f178,0x9f1b8,0x9f1bc,0x9f1c0,0x9f190,0x9f0f0,0x9f0c0,0x9f148)
            .all { directWord(identity,ranges,it)==0 }

    private fun wardrobeActorMarker(identity: ForegroundIdentity,ranges: List<MapRange>): List<Int> {
        val bytes=ByteBuffer.wrap(b1SettingBytes(identity,ranges,0x9f108,16,1)).order(ByteOrder.LITTLE_ENDIAN)
        return List(4) { bytes.int }
    }

    private fun wardrobeField(identity: ForegroundIdentity,ranges: List<MapRange>,field: B1WardrobeField,value: Int,allowed: () -> Boolean) {
        directGuard(identity,ranges,allowed)
        val address=LeonidaBuild.imageBase+field.offset.toULong()
        if(ranges.none { it.start<=address && address+4uL<=it.end && it.prot and 3==3 })
            throw DiagnosticException("Original wardrobe field not writable")
        sendB1WardrobeField(pipe,identity,field,value,allowed)
    }

    private fun refreshWardrobe(identity: ForegroundIdentity,ranges: List<MapRange>,field: B1WardrobeField,allowed: () -> Boolean) {
        require(field==B1WardrobeField.REFRESH_BODY || field==B1WardrobeField.REFRESH_WORN)
        directGuard(identity,ranges,allowed)
        if(!wardrobeIdle(identity,ranges) || directWord(identity,ranges,field.offset)!=0)
            throw DiagnosticException("Wardrobe or model request is busy")
        val before=directWord(identity,ranges,0x9eff4)
        wardrobeField(identity,ranges,field,1,allowed)
        repeat(65) {
            Thread.sleep(100)
            directGuard(identity,ranges,allowed)
            if(directWord(identity,ranges,field.offset)==0 && directWord(identity,ranges,0x9eff4)!=before) return
        }
        throw DiagnosticException("Original wardrobe refresh not confirmed")
    }

    private fun verifyBodyProfile(identity: ForegroundIdentity,ranges: List<MapRange>) {
        for(window in listOf(
            CodeWindow(0x1d59d,103,"b32c782a4612402079df40287224672938602f33d6362d1415f5c1529b9e3cca"),
            CodeWindow(0x1d68c,1017,"6a3673b92e069f8d76b09f21b0cfd6e67fd81fc1351b4f60f1ba305407b35b49"),
            CodeWindow(0x1dc35,31,"4ff72ca8bd5cfefd0fec3e914595941fbd5caee6bf9eecf1d814464727b3503f")
        )) verifyDirectWindow(identity,ranges,window,5)
    }

    private fun readBodySnapshot(identity: ForegroundIdentity,ranges: List<MapRange>): B1BodySnapshot {
        val actor=wardrobeActorMarker(identity,ranges)
        fun ints(offset: Int,count: Int): List<Int> {
            val buffer=ByteBuffer.wrap(b1SettingBytes(identity,ranges,offset,count*4,1)).order(ByteOrder.LITTLE_ENDIAN)
            return List(count) { buffer.int }
        }
        val keys=ByteBuffer.wrap(verifyDirectWindow(identity,ranges,
            CodeWindow(0x88f40,156,"d15d45bedebbc077ca3e7d6b2d2122b172d76b9868d9a4ec7921f4212a82e8c2"),1)).order(ByteOrder.LITTLE_ENDIAN)
        val table=ByteBuffer.wrap(verifyDirectWindow(identity,ranges,
            CodeWindow(0x83440,10300,"386f6c619dfd93a6962e7f4cefeab9f91a8fce06140fb2c100507c431fe558cf"),1)).order(ByteOrder.LITTLE_ENDIAN)
        val names=verifyDirectWindow(identity,ranges,
            CodeWindow(0x85c80,8085,"c9caff6bd4173213e439a2fea42b9e0dcd20917fddc137a3353768c1180cc53d"),1)
        val counts=ints(0xa5a90,39)
        val selected=ints(0xa5950,39)
        val hashes=ints(0xa5b30,39*32)
        val categories=(0 until 39).mapNotNull { i ->
            val count=counts[i]
            require(count in 0..32)
            if(count<=1) null else {
                val key=keys.getInt(i*4)
                val row=(0 until 515).lastOrNull { table.getInt(it*20)==key }
                    ?: throw DiagnosticException("Original body label missing")
                val at=table.getInt(row*20+8)
                require(at in names.indices)
                val end=(at until names.size).firstOrNull { names[it]==0.toByte() } ?: error("Body label is not terminated")
                val name=String(names,at,end-at,Charsets.UTF_8).replace("&amp;","&")
                val options=(0 until count).map { j -> B1BodyOption(i,j,hashes[i*32+j]) }
                require(options.all { it.hash!=0 })
                B1BodyCategory(i,name,selected[i]-(if(i==0) 1 else 0),options)
            }
        }
        if(foreground()!=identity || actor!=wardrobeActorMarker(identity,ranges) ||
            counts!=ints(0xa5a90,39) || hashes!=ints(0xa5b30,39*32) ||
            selected!=ints(0xa5950,39)) throw DiagnosticException("Body options changed during read")
        return B1BodySnapshot(identity,actor,categories)
    }

    fun refreshB1BodyOptions(allowed: () -> Boolean): B1BodySnapshot {
        val (identity,ranges)=directSession(allowed)
        verifyBodyProfile(identity,ranges)
        refreshWardrobe(identity,ranges,B1WardrobeField.REFRESH_BODY,allowed)
        return readBodySnapshot(identity,ranges)
    }

    private fun publishWardrobeVariant(identity: ForegroundIdentity,ranges: List<MapRange>,item: Int,variant: Int,
                                       label: String,allowed: () -> Boolean): B1DirectReceipt {
        require(item!=0 && variant!=0)
        verifyDirectWindow(identity,ranges,CodeWindow(0x1c961,120,"77695da1d71b2fb25402fea01c3b261e64acad86926c39488ac02bc1bbd923e3"),5)
        directGuard(identity,ranges,allowed)
        if(!wardrobeIdle(identity,ranges)) throw DiagnosticException("Wardrobe is busy")
        // Original script stages variant first and publishes the item last.
        wardrobeField(identity,ranges,B1WardrobeField.VARIANT,variant,allowed)
        if(directWord(identity,ranges,0x9f1c0)!=variant || directWord(identity,ranges,0x9f1b8)!=0 ||
            directWord(identity,ranges,0x9f1bc)!=0) throw DiagnosticException("Wardrobe argument changed before publish")
        wardrobeField(identity,ranges,B1WardrobeField.ITEM,item,allowed)
        repeat(40) {
            Thread.sleep(120)
            if(!allowed() || foreground()!=identity) return B1DirectReceipt(label,B1DirectOutcome.UNCONFIRMED)
            if(directWord(identity,ranges,0x9f1b8)==0) return B1DirectReceipt(label,B1DirectOutcome.CONSUMED)
        }
        return B1DirectReceipt(label,B1DirectOutcome.UNCONFIRMED)
    }

    fun applyB1BodyOption(expected: B1BodySnapshot,option: B1BodyOption,allowed: () -> Boolean): B1DirectReceipt {
        require(expected.categories.any { option in it.options })
        val (identity,ranges)=directSession(allowed)
        require(identity==expected.identity)
        verifyBodyProfile(identity,ranges)
        refreshWardrobe(identity,ranges,B1WardrobeField.REFRESH_BODY,allowed)
        val fresh=readBodySnapshot(identity,ranges)
        if(fresh.actor!=expected.actor || fresh.categories.none { option in it.options })
            throw DiagnosticException("Current model options changed. Refresh before applying.")
        return publishWardrobeVariant(identity,ranges,option.hash,0x44e21c90,
            fresh.categories.first { option in it.options }.label,allowed)
    }

    private fun verifyWornProfile(identity: ForegroundIdentity,ranges: List<MapRange>) {
        for(window in listOf(
            CodeWindow(0x1d051,127,"c19b4923a893613638015074b1864f3d25d41747a69792bf4e0d34289b25248f"),
            CodeWindow(0x1e144,35,"c095015f4c919f4d73e48898cfc2c9da947338906cfe16878ea49c0e5acb8c53"),
            CodeWindow(0x1d537,124,"4db7c223904b5ab346820ddbdf717ddf7ae87bafa4b0edbf4e17f926dad15da8")
        )) verifyDirectWindow(identity,ranges,window,5)
    }

    private fun readWornSnapshot(identity: ForegroundIdentity,ranges: List<MapRange>): B1WornSnapshot {
        val actor=wardrobeActorMarker(identity,ranges)
        val count=directWord(identity,ranges,0x9f718)
        require(count in 0..24)
        if(count==0) return B1WornSnapshot(identity,actor,emptyList())
        val raw=b1SettingBytes(identity,ranges,0x9f7e0,count*40,1)
        val table=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val labels=b1SettingBytes(identity,ranges,0xa10b0,count*96,1)
        val items=(0 until count).map { i ->
            val at=i*40
            val id=table.getInt(at)
            val n=table.getInt(at+36)
            require(id!=0 && n in 2..8)
            val variants=(0 until n).map { j -> table.getInt(at+4+j*4) }
            val start=i*96
            val end=(start until start+96).firstOrNull { labels[it]==0.toByte() } ?: start+96
            val label=String(labels,start,end-start,Charsets.UTF_8).takeIf { it.isNotBlank() && it.none { c -> c.isISOControl() } }
                ?: "Garment 0x%08X".format(id)
            B1WornVariant(id,label,variants)
        }
        if(foreground()!=identity || wardrobeActorMarker(identity,ranges)!=actor ||
            directWord(identity,ranges,0x9f718)!=count ||
            !raw.contentEquals(b1SettingBytes(identity,ranges,0x9f7e0,count*40,1)))
            throw DiagnosticException("Worn variant list changed")
        return B1WornSnapshot(identity,actor,items)
    }

    fun refreshB1WornOptions(allowed: () -> Boolean): B1WornSnapshot {
        val (identity,ranges)=directSession(allowed)
        verifyWornProfile(identity,ranges)
        refreshWardrobe(identity,ranges,B1WardrobeField.REFRESH_WORN,allowed)
        return readWornSnapshot(identity,ranges)
    }

    fun applyB1WornVariant(expected: B1WornSnapshot,garment: Int,variant: Int,allowed: () -> Boolean): B1DirectReceipt {
        require(expected.garments.any { it.garment==garment && variant in it.variants })
        val (identity,ranges)=directSession(allowed)
        require(identity==expected.identity)
        verifyWornProfile(identity,ranges)
        refreshWardrobe(identity,ranges,B1WardrobeField.REFRESH_WORN,allowed)
        val fresh=readWornSnapshot(identity,ranges)
        val item=fresh.garments.singleOrNull { it.garment==garment && variant in it.variants }
            ?: throw DiagnosticException("Garment variant no longer available")
        if(fresh.actor!=expected.actor) throw DiagnosticException("Character context changed")
        return publishWardrobeVariant(identity,ranges,garment,variant,item.label,allowed)
    }


    private fun readDirectValue(identity:ForegroundIdentity,ranges:List<MapRange>,spec:B1DirectValue):Int {
        require(spec in B1DirectValue.all)
        verifyDirectWindow(identity,ranges,spec.consumer,5)
        if(!validB1DirectValueDescriptor(spec,b1SettingBytes(identity,ranges,spec.row,64,1)))
            throw DiagnosticException("Original value descriptor mismatch")
        spec.readyOffset?.let { ready ->
            if(directWord(identity,ranges,ready) !in spec.min..spec.max)
                throw DiagnosticException("Original game has not initialized this stat. This control is unavailable until the stat is initialized.")
        }
        val value=directWord(identity,ranges,spec.offset)
        if(value !in spec.min..spec.max) throw DiagnosticException("Original value outside expected range")
        return value
    }
    fun readB1DirectValue(spec:B1DirectValue,allowed:()->Boolean):B1DirectValueSnapshot {
        val (identity,ranges)=directSession(allowed)
        val value=readDirectValue(identity,ranges,spec)
        directGuard(identity,ranges,allowed)
        return B1DirectValueSnapshot(identity,spec,value)
    }
    fun changeB1DirectValue(expected:B1DirectValueSnapshot,value:Int,allowed:()->Boolean):B1DirectValueSnapshot {
        val spec=expected.control
        require(spec.accepts(value))
        val (identity,ranges)=directSession(allowed)
        if(identity!=expected.identity || readDirectValue(identity,ranges,spec)!=expected.value)
            throw DiagnosticException("Original setting changed; refresh")
        val trigger=spec.trigger
        val mailbox=spec.triggerMailbox
        if(mailbox!=null && directWord(identity,ranges,mailbox)!=0) throw DiagnosticException("Previous original action still pending")
        val address=LeonidaBuild.imageBase+spec.offset.toULong()
        if(ranges.none { it.start<=address && address+4uL<=it.end && it.prot and 3==3 })
            throw DiagnosticException("Original setting is not writable")
        directGuard(identity,ranges,allowed)
        spec.readyOffset?.let { if(directWord(identity,ranges,it) !in spec.min..spec.max) throw DiagnosticException("Original stat is no longer initialized") }
        if(directWord(identity,ranges,spec.offset)!=expected.value) throw DiagnosticException("Setting changed before write")
        if(value!=expected.value) sendB1DirectValue(pipe,identity,spec,value,allowed)
        Thread.sleep(250)
        directGuard(identity,ranges,allowed)
        val observed=readDirectValue(identity,ranges,spec)
        if(observed!=value) throw DiagnosticException("Write not confirmed; refresh before retrying")
        val receipt=trigger?.let {
            directPublish(identity,ranges,requireNotNull(mailbox),it,0,spec.label,allowed,
                verifyArgument={ directWord(identity,ranges,spec.offset)==value })
        }
        return B1DirectValueSnapshot(identity,spec,observed,receipt)
    }

    fun executeB1Effect(effect:B1Effect,allowed:()->Boolean):B1DirectReceipt {
        val (identity,ranges)=directSession(allowed)
        verifyDirectWindow(identity,ranges,CodeWindow(0x225e,136,"5160644741c5ad65214e41c9ed335548484779f5b6ead911064de7a62f6b0c09"),5)
        verifyDirectWindow(identity,ranges,CodeWindow(0x549a7,37,"6701c44f1c4939ff5c7c4931c1ea1d2f7b0e36d8b4996e7600ae79878d74a6d0"),5)
        val cat=effect.category
        val rows=verifyDirectWindow(identity,ranges,CodeWindow(cat.rva,cat.count*8,cat.sha),1)
        if(!matchesB1Effect(effect,rows)) throw DiagnosticException("Original effect table mismatch")
        return directPublish(identity,ranges,0xb3808,effect.hash,0,effect.label,allowed,effect=effect)
    }

    fun executeB1FavoriteObject(target:B1FavoriteObject,allowed:()->Boolean):B1DirectReceipt {
        val (identity,ranges)=directSession(allowed)
        for(window in listOf(
            CodeWindow(0x567e0,40,"17f9fe1ca33c828bfdd8e7f2c0fd9fd2c0383c44f9e1323bb781d8b7c734dcad"),
            CodeWindow(0x54960,16,"fbb2ce59f20f25ba06c48ee6e4ffb887b40186c34b89aa76eb56c950a987ae76"),
            CodeWindow(0x2a01,48,"46f1545042967e086e99226b6abd7063dd4c311f8c331df03617f080d2f8c648"),
            CodeWindow(0x3e1f,48,"99c9a8227406a7c7e30ec2c31d392e85f7fe5fe5563f36282905287f709fd67a")
        )) verifyDirectWindow(identity,ranges,window,5)
        val rows=verifyDirectWindow(identity,ranges,CodeWindow(B1ObjectLibrary.TABLE,B1ObjectLibrary.COUNT*16,B1ObjectLibrary.TABLE_SHA),1)
        val labels=verifyDirectWindow(identity,ranges,CodeWindow(B1ObjectLibrary.LABELS,583,B1ObjectLibrary.LABELS_SHA),1)
        if(!B1ObjectLibrary.matches(target,rows,labels)) throw DiagnosticException("Original favorite object mismatch")
        return directPublish(identity,ranges,0xb9e34,target.index+1,0,target.label,allowed,
            verifyArgument={directWord(identity,ranges,0xb9e30)==0})
    }


    /** Set the original custom bodyguard selection, not the player's model-change mailbox.
     * This configures future guard spawning. Readback does not prove a guard can spawn. */
    fun configureB1GuardModel(target:B1StudioTarget,allowed:()->Boolean) {
        require(target.kind==B1StudioKind.CHARACTER && target.category in 0..16 && target.ordinal in 0..1663 && target.index>=0)
        val (identity,ranges)=directSession(allowed)
        verifyDirectWindow(identity,ranges,CodeWindow(0x422f4,16,"5f0225f18bc4d77a27ce13f2d408d021c95af9658c2758b1a8243d016f6f2153"),5)
        verifyDirectWindow(identity,ranges,CodeWindow(0x41543,159,"bbab23e0977af6db13a69f4c3f57a2707166c3b88b3fd475eeffecbe2b8ee61c"),5)
        val classes=ByteBuffer.wrap(verifyDirectWindow(identity,ranges,CodeWindow(0x8c690,204,"be045128097d0de6a8cc52b6f54eef2e2d0908c5b8ddff11f1a4f07156739d96"),1)).order(ByteOrder.LITTLE_ENDIAN)
        verifyDirectWindow(identity,ranges,CodeWindow(0x7e640,19968,"77ef46f5ee9aca04fed4034ddf9bd941b3e8d94459c09223fcbececd34aafca2"),1)
        val first=classes.getShort(target.category*12+4).toInt() and 65535
        val count=classes.getShort(target.category*12+6).toInt() and 65535
        require(target.index<count && first+target.index==target.ordinal)
        for(offset in listOf(0x9c928,0x9c92c)) {
            val address=LeonidaBuild.imageBase+offset.toULong()
            if(ranges.none { it.start<=address && address+4uL<=it.end && it.prot and 3==3 })
                throw DiagnosticException("Original guard configuration not writable")
        }
        directGuard(identity,ranges,allowed)
        if(directWord(identity,ranges,0xc2134)!=0 || directWord(identity,ranges,0xc2cc0)!=0)
            throw DiagnosticException("Original actor spawning is busy")
        sendB1DirectWord(pipe,identity,0x9c928,target.ordinal,allowed)
        directGuard(identity,ranges,allowed)
        if(directWord(identity,ranges,0x9c928)!=target.ordinal ||
            directWord(identity,ranges,0xc2134)!=0 || directWord(identity,ranges,0xc2cc0)!=0)
            throw DiagnosticException("Guard selection changed or spawn is busy")
        sendB1DirectWord(pipe,identity,0x9c92c,6,allowed)
        directGuard(identity,ranges,allowed)
        if(directWord(identity,ranges,0x9c928)!=target.ordinal || directWord(identity,ranges,0x9c92c)!=6)
            throw DiagnosticException("Guard selection readback not confirmed")
    }

    fun executeB1GuardWeapon(target:B1StudioTarget,allowed:()->Boolean):B1DirectReceipt {
        require(target.kind==B1StudioKind.WEAPON && target.ordinal in 0..110)
        val (identity,ranges)=directSession(allowed)
        verifyDirectWindow(identity,ranges,CodeWindow(0x188a7,18,"b059765ff8d55f3532f5ef77dbe877ce184454e8aeed7a9c098d3ef5b2a4f1e2"),5)
        verifyDirectWindow(identity,ranges,CodeWindow(0x21aed,116,"46b025449399ab8328a626db09087aeb085e6d864ba00083f51680dc4565b16a"),5)
        val classes=verifyDirectWindow(identity,ranges,CodeWindow(0x93480,168,"2ea26f3044e1baabb94d9a98aa09856b7e6bbf59cc21ad65794b7cc84e8cc2c9"),1)
        val rows=verifyDirectWindow(identity,ranges,CodeWindow(0x8a450,3108,"c910fe29694e669b7edb3f492b3e935409b3a230cca00c83288c02b6e77f88d4"),1)
        val labels=verifyDirectWindow(identity,ranges,CodeWindow(0x8d8e0,1696,"6b167c5a1d47e1a97dbf7a2f9f5912ab484806226734e6060153aa390ae7ad8a"),1)
        validateB1StudioResource(target,classes,rows,labels)
        return directPublish(identity,ranges,0xc2154,target.ordinal+1,0,target.name,allowed)
    }

    fun executeB1Location(target:B1Location,allowed:()->Boolean):B1DirectReceipt {
        require(target.valid())
        val (identity,ranges)=directSession(allowed)
        for(window in listOf(
            CodeWindow(0x54610,108,"ba3a34426d66faeadf80962da1447bf727e420085bc56c9167de9365082d4904"),
            CodeWindow(0x1ecf6,70,"4c132822c9be6ff94c259b43bed4c12cc2ad25ce94eb5077a7c3901a63a0e489"),
            CodeWindow(0x1f069,71,"e3ebd70993c4350258c305bfe11ed89be82721dcb7c7bd2565a43789cfcd29cf"),
            CodeWindow(0x1f27d,51,"d5588ceacf0f5b587ee4a3d4957033fd915067b50560d4f832d6f18724c8910b")
        )) verifyDirectWindow(identity,ranges,window,5)
        verifyDirectWindow(identity,ranges,CodeWindow(0x88ed0,90,"3ecabe0018dfffb7d097cefc9095d039509ba29a7b7af6c47d293994b0f13655"),1)
        verifyDirectWindow(identity,ranges,CodeWindow(0x8878c,932,"46fb60d110a309f65c12da941cd975c55c305185814d21595d4c8fd09c16d59c"),1)
        for(field in B1LocationField.values()) {
            val address=LeonidaBuild.imageBase+field.offset.toULong()
            if(ranges.none { it.start<=address && address+4uL<=it.end && it.prot and 3==3 })
                throw DiagnosticException("Original destination argument is not writable")
        }
        for(field in B1LocationField.values()) {
            directGuard(identity,ranges,allowed)
            if(directWord(identity,ranges,0x9f07c)!=0) throw DiagnosticException("Another teleport is pending")
            sendB1LocationField(pipe,identity,target,field,allowed)
        }
        return directPublish(identity,ranges,0x9f07c,target.kind.command,0,target.label,allowed,
            verifyArgument={B1LocationField.values().all { directWord(identity,ranges,it.offset)==target.word(it) }},
            location=target)
    }


    private fun verifyB1EntityTables(identity:ForegroundIdentity,ranges:List<MapRange>) {
        for(window in listOf(
            CodeWindow(0x3dd85,80,"4e342bba1b92c5b118d2a878da8b0ecf9def111ad9831078f343e73c6c1d1a18"),
            CodeWindow(0x54d39,268,"c3d7f44ab30174e54f65a099d5421aed89c0236dcf36039d9deb167968c419ed"),
            CodeWindow(0x5875e,109,"58f4abb1642ca2f91adad9ee42d8ca479be08bc2155a302755eb1a08443710cb")
        )) verifyDirectWindow(identity,ranges,window,5)
    }

    fun readB1Entities(allowed:()->Boolean):List<B1EntitySlot> {
        val (identity,ranges)=directSession(allowed)
        verifyB1EntityTables(identity,ranges)
        val entries=B1EntityKind.values().flatMap { kind ->
            val rows=b1SettingBytes(identity,ranges,kind.base,kind.capacity*kind.stride,1)
            val labels=if(kind==B1EntityKind.PROP) b1SettingBytes(identity,ranges,0xbdb30,kind.capacity*28,1) else null
            readB1EntityTable(identity,kind,rows,labels)
        }
        directGuard(identity,ranges,allowed)
        // A record can disappear or be replaced while the game is running.
        return entries.filter { entry ->
            entry.matches(b1SettingBytes(identity,ranges,entry.kind.base+entry.index*entry.kind.stride,16,1))
        }
    }

    fun executeB1EntityAction(target:B1EntitySlot,action:B1EntityAction,allowed:()->Boolean):B1DirectReceipt {
        require(action.supports(target.kind) && target.matches(target.record))
        val (identity,ranges)=directSession(allowed)
        require(identity==target.identity)
        verifyB1EntityTables(identity,ranges)
        for(window in listOf(
            CodeWindow(0x5641e,56,"6fdbd2009bc6d3eb4f22c05dda6a167d8125a9bce7de802c78c48c7a5be4b450"),
            CodeWindow(0x5469f,14,"a8f73c137ea99dee547df0aa651c598ac72986d6e1deffd16395e2c01a95411c"),
            CodeWindow(0x2a01,48,"46f1545042967e086e99226b6abd7063dd4c311f8c331df03617f080d2f8c648"),
            CodeWindow(0x3f33,90,"6368ca2c92e51ec87c4cbac8e7f42c19db61a1f275d02153a3afaf2f774ed572"),
            CodeWindow(0x4101,56,"737d31b585a9795282a30dcd004e808f041259ddcb4bb90f9b0d068c1fde90e5"),
            CodeWindow(0x4139,72,"8f4b9f0124a613ead8bfff4cb89691c8e7a91c67739925a215a281b36e768b97"),
            CodeWindow(0x448f,30,"11c0fe61cb95c4be9f500e4c10ce14c5ec8dcf1b36380b4aa67933986e7324b7"),
            CodeWindow(0x44ad,48,"c819b503e366b9ca2b92bc3ac8697b04543bf4f0177d568c72602409ead800ae"),
            CodeWindow(0x475c,124,"8a38ef92c2dfe3f7894f1c21ffbb08be5ecc86c8c5e858470df0caed72f15254"),
            CodeWindow(0x47d4,133,"9dce1570bf40d6bba1b23daa3fc2884e1a1c1a9337cb195ac8b793f04c67ed21"),
            CodeWindow(0x485e,64,"d6d9c883eed7d71012b748da6197365e543f6e3eb652f9eb89e6da0230ac2cfd"),
            CodeWindow(0x5485,34,"7bef4b0c15e5cb69fc024875a61156aa910fc5cb67ed19c5742152d590e3e3af"),
            CodeWindow(0x329a6,12,"78361255ed5864bf8fcd033e2af968242ea97e2ad409b3388b5d380d2cbd9ce5")
        )) verifyDirectWindow(identity,ranges,window,5)
        fun sameRecord()=target.matches(b1SettingBytes(identity,ranges,target.kind.base+target.index*target.kind.stride,16,1))
        fun ready()=listOf(0xb9e30,0xb9e34,0xba1f4,0xba1f8,0xbe1b0,0xbe220).all { directWord(identity,ranges,it)==0 } &&
            directWord(identity,ranges,0x9c6b0)==100 && sameRecord()
        for(offset in listOf(0xba1a0,0xba1a4)) {
            val address=LeonidaBuild.imageBase+offset.toULong()
            if(ranges.none { it.start<=address && address+4uL<=it.end && it.prot and 3==3 })
                throw DiagnosticException("Entity selector not writable")
        }
        directGuard(identity,ranges,allowed)
        if(!ready()) throw DiagnosticException("Original entity changed or an edit is already active; refresh")
        sendB1EntitySelection(pipe,identity,target,false,allowed)
        directGuard(identity,ranges,allowed)
        if(!ready()) throw DiagnosticException("Original entity changed during selection")
        sendB1EntitySelection(pipe,identity,target,true,allowed)
        return directPublish(identity,ranges,0xb9e30,action.command,0,action.label+" · "+target.label,allowed,
            verifyArgument={ready() && directWord(identity,ranges,0xba1a0)==target.kind.code &&
                directWord(identity,ranges,0xba1a4)==target.index})
    }

    fun executeB1SpawnPed(target:B1StudioTarget,allowed:()->Boolean):B1DirectReceipt {
        require(target.kind==B1StudioKind.CHARACTER && target.category in 0..16 && target.ordinal in 0..1663 && target.index>=0)
        val (identity,ranges)=directSession(allowed)
        for(window in listOf(
            CodeWindow(0x55dad,65,"f79f3b18c5d15063250c85dabedf35c4cb45ccf4bce8080ccffc0ab00b095087"),
            CodeWindow(0x5469f,14,"a8f73c137ea99dee547df0aa651c598ac72986d6e1deffd16395e2c01a95411c"),
            CodeWindow(0x2a01,48,"46f1545042967e086e99226b6abd7063dd4c311f8c331df03617f080d2f8c648"),
            CodeWindow(0x586a,58,"58da87a0b6c083f9dc13c6a295b5fc48c0bb1d870d19e96c5b38bfadb5235806"),
            CodeWindow(0x3ed1b,64,"bb0c84b346c623b1649c2aed5398ba7fa1ec74c71d7ba75203a73ef568ab2381")
        )) verifyDirectWindow(identity,ranges,window,5)
        val classes=ByteBuffer.wrap(verifyDirectWindow(identity,ranges,CodeWindow(0x8c690,204,"be045128097d0de6a8cc52b6f54eef2e2d0908c5b8ddff11f1a4f07156739d96"),1)).order(ByteOrder.LITTLE_ENDIAN)
        verifyDirectWindow(identity,ranges,CodeWindow(0x7e640,19968,"77ef46f5ee9aca04fed4034ddf9bd941b3e8d94459c09223fcbececd34aafca2"),1)
        val first=classes.getShort(target.category*12+4).toInt() and 65535
        val count=classes.getShort(target.category*12+6).toInt() and 65535
        require(target.index<count && first+target.index==target.ordinal)
        return directPublish(identity,ranges,0xb9e30,0x200000+target.ordinal,0,target.name,allowed,
            verifyArgument={listOf(0xb9e34,0xba1f4,0xba1f8).all { directWord(identity,ranges,it)==0 }})
    }

    /** Initialize the original editor before changing one bounded axis. Never write entity pointers. */
    fun executeB1EntityNudge(target:B1EntitySlot,axis:B1EntityNudge,allowed:()->Boolean):B1DirectReceipt {
        require(axis.supports(target.kind) && target.matches(target.record))
        val (identity,ranges)=directSession(allowed)
        require(identity==target.identity)
        verifyB1EntityTables(identity,ranges)
        for(window in listOf(
            CodeWindow(0x3f33,306,"1c2ea276fbd7cb576c9292936d3d3a9e80c748f831486b75fd7bcc49a4a48755"),
            CodeWindow(0x4065,156,"d443e0b1663764dcf97f378fbf0d36c1ab79a675bf167a6bcd7e1652a8038d6e"),
            CodeWindow(0x4311,382,"3649489e8dcbf403a3b87e4e58efae83ddb82a79f26688b84a5cb6c2425f9d82"),
            CodeWindow(0x62cd,213,"193562c5d35cf1f65ed6d5deaab93c099c7259cf6b93b7f08bb5a0b8f6f98439"),
            CodeWindow(0x69b3,252,"49bd908ac944cce2eae90e11ede6c12554c334e45c25abd4c828c2e8499f57e8")
        )) verifyDirectWindow(identity,ranges,window,5)
        fun word(offset:Int)=directWord(identity,ranges,offset)
        fun sameRecord()=target.matches(b1SettingBytes(identity,ranges,target.kind.base+target.index*target.kind.stride,16,1))
        fun idle()=listOf(0xb9e30,0xb9e34,0xba1f4,0xba1f8,0xbe220,0xbe214).all {word(it)==0} &&
            word(0x9c6b0)==100 && word(0x9c138)==100 && word(0x9f004)==0 && sameRecord()
        fun selected()=word(0xba1a0)==target.kind.code && word(0xba1a4)==target.index
        for(offset in listOf(0xba1a0,0xba1a4,0xbe1b0,axis.field)) {
            val address=LeonidaBuild.imageBase+offset.toULong()
            if(ranges.none {it.start<=address && address+4uL<=it.end && it.prot and 3==3})
                throw DiagnosticException("Original editor field is not writable")
        }
        directGuard(identity,ranges,allowed)
        if(!idle() || word(0xbe1b0)!=0) throw DiagnosticException("Original entity editor is busy")
        // Refuse to displace a different selected entity. Initialize the same slot or an empty editor only.
        if(word(0xba1a0)!=0 && !selected()) throw DiagnosticException("Original editor has another entity selected")
        var leased=false
        try {
            if(selected()) sendB1EntityEditorControl(pipe,identity,target,false,allowed)
            if(word(0xba1a0)!=0) throw DiagnosticException("Could not release previous selection")
            sendB1EntitySelection(pipe,identity,target,false,allowed)
            directGuard(identity,ranges,allowed)
            if(!idle() || word(0xba1a0)!=0 || word(0xba1a4)!=target.index || word(0xbe1b0)!=0)
                throw DiagnosticException("Entity initialization state changed")
            sendB1EntityEditorControl(pipe,identity,target,true,allowed)
            leased=true
            sendB1EntitySelection(pipe,identity,target,true,allowed)
            var initialized=false
            repeat(25) {
                if(!initialized) {
                    Thread.sleep(120)
                    directGuard(identity,ranges,allowed)
                    if(!idle() || !selected()) throw DiagnosticException("Entity selection changed")
                    initialized=word(0xbe1b0)==0
                }
            }
            if(!initialized) throw DiagnosticException("Original editor initialization not confirmed")
            val current=word(axis.field)
            if(word(axis.shadow)!=current || !idle() || !selected()) throw DiagnosticException("Original transform is not settled")
            val next=axis.next(current)
            directGuard(identity,ranges,allowed)
            if(!idle() || !selected() || word(axis.field)!=current || word(axis.shadow)!=current)
                throw DiagnosticException("Original transform changed before edit")
            sendB1EntityNudge(pipe,identity,target,axis,current,allowed)
            repeat(25) {
                Thread.sleep(120)
                if(!allowed() || foreground()!=identity) return B1DirectReceipt(axis.label,B1DirectOutcome.UNCONFIRMED)
                directGuard(identity,ranges,allowed)
                if(!idle() || !selected() || word(axis.field)!=next)
                    return B1DirectReceipt(axis.label,B1DirectOutcome.UNCONFIRMED)
                if(word(axis.shadow)==next) return B1DirectReceipt(axis.label,B1DirectOutcome.CONSUMED)
            }
            return B1DirectReceipt(axis.label,B1DirectOutcome.UNCONFIRMED)
        } finally {
            // Release only a selection we still own. Never resume an interrupted transform.
            if(leased && allowed() && foreground()==identity && word(0x9efb4)==0 &&
                selected() && word(0xbe1b0)==0) {
                sendB1EntityEditorControl(pipe,identity,target,false,allowed)
            }
        }
    }


    /** Borrow only the original database page selector, with the visible overlay closed.
     * Spawn only after the original loader returns the exact imported 48-byte record. */
    fun executeB1CatalogObject(target:B1CatalogObject,allowed:()->Boolean):B1DirectReceipt {
        require(target.valid())
        val (identity,ranges)=directSession(allowed)
        for(window in listOf(
            CodeWindow(0x2a74,314,"11ca793f099b48e77ec345e25636b7d6fbae41ff73fab2d1f532437b3c2b3128"),
            CodeWindow(0x2cf0,131,"beae92b9b6141ddd197fbfd848b8cd561114fa603cad4dc17aeb5e50d7f0423c"),
            CodeWindow(0x2e22,327,"4713b2c8ab4fc6fc848d320c0263d6a506096bbfa4acfd4d9590a0ec1aeb85e8"),
            CodeWindow(0x3139,40,"958a0c41ececba0a2ab2a7ccf0e7392bd287924252c366b554ee125c847906a5"),
            CodeWindow(0x32458,26,"68f1de74530de83eb5a5aeadf484ed615772945d26cd4b4105414ca88793ea81"),
            CodeWindow(0x3295f,24,"40c093382ff328aedb5267b3153af9aa8441b05c917d4e0f799ed92355480276"),
            CodeWindow(0x6044,139,"0f208db85ec3c0ced5fcd4b020cc6dc5311611963ba728ca9cb7a0b573c89473"),
            CodeWindow(0x554b9,141,"0f55c68d479dd47ca557c746ca074b3f247bc09f7647a8b25d22f4d34bb48eb2")
        )) verifyDirectWindow(identity,ranges,window,5)
        fun word(offset:Int)=directWord(identity,ranges,offset)
        fun pending()=b1SettingBytes(identity,ranges,0xba6e8,1,1)[0].toInt()!=0
        fun idle()=listOf(0xb9e30,0xb9e34,0xba1f4,0xba1f8).all{word(it)==0}
        fun categoryMatches()=word(0xba6e4)==2 && word(0xbb370)==103 && word(0xbb378)==13412 &&
            b1SettingBytes(identity,ranges,0xbb3a0+target.category*32,32,1).contentEquals(target.group)
        fun matches():Boolean {
            if(pending() || !categoryMatches() || word(0xba6f4)!=target.category || word(0x9c13c)!=target.category) return false
            val start=word(0xba6f8);val count=word(0xba6fc)
            if(start !in 0..802 || count !in 1..64 || target.index !in start until start+count) return false
            return b1SettingBytes(identity,ranges,0xba710+(target.index-start)*48,48,1).contentEquals(target.record)
        }
        for(field in B1ObjectField.values()) {
            val address=LeonidaBuild.imageBase+field.offset.toULong()
            if(ranges.none{it.start<=address && address+4uL<=it.end && it.prot and 3==3})
                throw DiagnosticException("Object database field not writable")
        }
        fun put(field:B1ObjectField,value:Int) {
            directGuard(identity,ranges,allowed)
            sendB1ObjectField(pipe,identity,field,value,allowed)
        }
        if(word(0x9f004)!=0 || pending() || !idle() || word(0x9c168)!=0)
            throw DiagnosticException("Original object database is busy")
        var lease=0
        try {
            if(!matches()) {
                if(!categoryMatches()) {
                    if(word(0xba6e4)==-2) throw DiagnosticException("Original loader rejected object database")
                    put(B1ObjectField.STATUS,0)
                    lease=72
                    put(B1ObjectField.PAGE,72)
                    var ready=false
                    repeat(90){
                        if(!ready){
                            Thread.sleep(120)
                            directGuard(identity,ranges,allowed)
                            if(word(0x9f004)!=72 || !idle()) throw DiagnosticException("Object database page changed")
                            if(word(0xba6e4) in listOf(-2,-3)) throw DiagnosticException("Original loader could not load object database")
                            ready=!pending() && categoryMatches()
                        }
                    }
                    if(!ready) throw DiagnosticException("Original object categories not ready")
                }
                if(pending() || !idle() || !categoryMatches() || word(0x9f004)!=lease)
                    throw DiagnosticException("Original object category changed")
                put(B1ObjectField.CATEGORY,target.category)
                put(B1ObjectField.CACHE_CATEGORY,-1)
                put(B1ObjectField.CURSOR,target.index)
                lease=73
                put(B1ObjectField.PAGE,73)
                var ready=false
                repeat(90){
                    if(!ready){
                        Thread.sleep(120)
                        directGuard(identity,ranges,allowed)
                        if(word(0x9f004)!=73 || !idle() || word(0xba6f4)!=target.category)
                            throw DiagnosticException("Object cache selection changed")
                        ready=matches()
                    }
                }
                if(!ready) throw DiagnosticException("Original object record not confirmed")
            }
        } finally {
            // Restore only our page, not the user's overlay or unrelated request fields.
            if(lease!=0 && foreground()==identity && word(0x9efb4)==0 && word(0x9f004)==lease){
                sendB1ObjectField(pipe,identity,B1ObjectField.PAGE,0){true}
                if(word(0x9f004)!=0) throw DiagnosticException("Object database page cleanup not confirmed")
            }
        }
        return directPublish(identity,ranges,0xb9e30,0x100000+target.index,0,target.label,allowed,
            verifyArgument={word(0x9f004)==0 && idle() && matches()},catalogObject=target)
    }

    /** Reproduce the original editor-scoped prop scale preview for five seconds.
     * No persistent model mutation, code patch or pointer writes from Android. */
    fun previewB1PropScale(target:B1EntitySlot,preview:B1ScalePreview,allowed:()->Boolean):B1DirectReceipt {
        require(target.kind==B1EntityKind.PROP && target.matches(target.record))
        val (identity,ranges)=directSession(allowed)
        require(identity==target.identity)
        verifyB1EntityTables(identity,ranges)
        for(window in listOf(
            CodeWindow(0x3f89,127,"cd7c9bb55f18806b05e57ac8a53205930b31ee592f97dc941576212d2307e6fd"),
            CodeWindow(0x41cd,262,"18246cd14bd6f500c79fa1c9247e6afdf65e904201fa91f22d006e80b77d1f76"),
            CodeWindow(0x5207,280,"f3f8ea2d6ec62345d387961def923519a5994eeedfe997b43b9dca5b2291c2d4"),
            CodeWindow(0x53c7,116,"13cdf67da31706be4d9e1439defe02c93639fa1addcfd278da4beace6fa593fd"),
            CodeWindow(0x3f39f,134,"8313de4fd1b7092d6c088f52fba1e659ce847d30ba42e03bcc5dcf42603f1429"),
            CodeWindow(0x57417,65,"c43a253713a14d8d7e173c11da0fccd1760f4f28a4700e3a0e788bd08496bad3")
        )) verifyDirectWindow(identity,ranges,window,5)
        fun word(offset:Int)=directWord(identity,ranges,offset)
        fun bytes(offset:Int,size:Int)=b1SettingBytes(identity,ranges,offset,size,1)
        fun sameRecord()=target.matches(bytes(target.kind.base+target.index*target.kind.stride,16))
        fun selected()=word(0xba1a0)==target.kind.code && word(0xba1a4)==target.index
        fun active()=bytes(0xbdfc0,8).any{it!=0.toByte()}
        fun ownsScale()=bytes(0xbdfb0,16).contentEquals(target.record)
        fun idle()=listOf(0xb9e30,0xb9e34,0xba1f4,0xba1f8,0xbe1b0,0xbe220,0xbe214).all{word(it)==0}
        for(offset in listOf(0xba1a0,0xba1a4,0xbe1b0,0x9f004,0x9c6b0)) {
            val address=LeonidaBuild.imageBase+offset.toULong()
            if(ranges.none{it.start<=address && address+4uL<=it.end && it.prot and 3==3})
                throw DiagnosticException("Original scale field not writable")
        }
        directGuard(identity,ranges,allowed)
        if(!sameRecord() || !idle() || active() || word(0x9f004)!=0 || word(0xba1a0)!=0 ||
            word(0x9c6b0)!=100 || word(0x9c138)!=100)
            throw DiagnosticException("Original prop editor busy; refresh and close other editors")
        var leased=false
        try {
            sendB1EntitySelection(pipe,identity,target,false,allowed)
            directGuard(identity,ranges,allowed)
            if(!idle() || !sameRecord() || word(0xba1a0)!=0 || word(0xba1a4)!=target.index)
                throw DiagnosticException("Original selection changed")
            sendB1EntityEditorControl(pipe,identity,target,true,allowed)
            sendB1EntitySelection(pipe,identity,target,true,allowed)
            leased=true
            sendB1ScaleField(pipe,identity,target,B1ScaleField.PAGE,77,allowed)
            var initialized=false
            repeat(25) {
                if(!initialized){
                    Thread.sleep(120)
                    directGuard(identity,ranges,allowed)
                    if(!sameRecord() || !selected() || word(0x9f004)!=77) throw DiagnosticException("Original scale selection changed")
                    initialized=word(0xbe1b0)==0 && word(0x9c6b0)==100 && word(0x9c138)==100
                }
            }
            if(!initialized || !idle() || active()) throw DiagnosticException("Original scale initialization not confirmed")
            directGuard(identity,ranges,allowed)
            sendB1ScaleField(pipe,identity,target,B1ScaleField.PERCENT,preview.percent,allowed)
            var applied=false
            repeat(25){
                if(!applied){
                    Thread.sleep(120)
                    directGuard(identity,ranges,allowed)
                    if(!sameRecord() || !selected() || word(0x9f004)!=77) throw DiagnosticException("Original scale selection changed")
                    applied=active() && ownsScale() && word(0xbdfd0)==preview.percent
                }
            }
            if(!applied) throw DiagnosticException("Original prop did not accept scale preview")
            repeat(25){
                Thread.sleep(200)
                directGuard(identity,ranges,allowed)
                if(!sameRecord() || !selected() || word(0x9f004)!=77 || !active() || !ownsScale() ||
                    word(0x9c6b0)!=preview.percent) throw DiagnosticException("Scale preview interrupted")
            }
            return B1DirectReceipt(preview.label,B1DirectOutcome.CONSUMED)
        } finally {
            // If the transport breaks, report failure; do not assert that restoration succeeded.
            if(leased){
                if(foreground()!=identity || word(0x9efb4)!=0 || !selected() || word(0x9f004) !in listOf(0,77))
                    throw DiagnosticException("Scale cleanup not confirmed; close original editor and restart game if needed")
                if(word(0x9f004)==77) {
                    sendB1ScaleField(pipe,identity,target,B1ScaleField.PERCENT,100){true}
                    sendB1ScaleField(pipe,identity,target,B1ScaleField.PAGE,0){true}
                }
                var restored=false
                repeat(25){
                    if(!restored){
                        Thread.sleep(120)
                        restored=foreground()==identity && !active() && word(0x9f004)==0
                    }
                }
                if(!restored) throw DiagnosticException("Original scale restoration not confirmed")
                if(foreground()==identity && word(0x9efb4)==0 && selected() && word(0xbe1b0)==0)
                    sendB1EntityEditorControl(pipe,identity,target,false){true}
            }
        }
    }

    /** Set the original wheel toggle directly; does not select a station or claim receiver availability. */
    fun configureB1RadioWheel(setting:B1RadioWheel,allowed:()->Boolean):B1DirectReceipt {
        val (identity,ranges)=directSession(allowed)
        verifyDirectWindow(identity,ranges,CodeWindow(0x579f1,30,"0f60d4ba3ce95517f5872bd4509714ef3a14522023f9613d09d7f78b000de37a"),5)
        verifyDirectWindow(identity,ranges,CodeWindow(0x16c40,313,"63aebd307ae3ac33663469b8a013916c305885d86d998126f3f3baa7b1a902b2"),5)
        val address=LeonidaBuild.imageBase+0xc8874uL
        if(ranges.none{it.start<=address && address+4uL<=it.end && it.prot and 3==3})
            throw DiagnosticException("Original radio field not writable")
        directGuard(identity,ranges,allowed)
        if(directWord(identity,ranges,0xc8874) !in 0..1) throw DiagnosticException("Unexpected original radio state")
        sendB1RadioWheel(pipe,identity,setting,allowed)
        directGuard(identity,ranges,allowed)
        return B1DirectReceipt(setting.label,if(directWord(identity,ranges,0xc8874)==setting.value)
            B1DirectOutcome.CONSUMED else B1DirectOutcome.UNCONFIRMED)
    }

    fun readinessSample(): HookSample {
        version()
        val ident = foreground()
        if (ident.title != LeonidaBuild.TITLE || ident.appVersion != LeonidaBuild.APP_VERSION || ident.pid <= 0) {
            throw DiagnosticException("Unsupported foreground game")
        }
        val ranges = maps(ident.pid)
        val initial = verifyMenu(ident, ranges)
        if (initial != "menu_identified") throw DiagnosticException("Menu identity not verified: $initial")
        val values = LinkedHashMap<String, Long>()
        for ((name, off) in LeonidaBuild.readinessFields) {
            val addr = LeonidaBuild.imageBase + off.toULong()
            val readable = ranges.any { it.start <= addr && addr + 4uL <= it.end && it.prot and 1 == 1 }
            if (!readable) throw DiagnosticException("Readiness field not mapped readable")
            request(LeonidaBuild.MEM_READ, packRead(ident.pid, addr, 4))
            status()
            values[name] = u32Of(pipe.recvExact(4)).toLong() and 0xffffffffL
        }
        if (foreground() != ident) throw DiagnosticException("Session changed during sample")
        if (verifyMenu(ident, maps(ident.pid)) != "menu_identified") {
            throw DiagnosticException("Menu identity changed during sample")
        }
        return HookSample(
            identity = ident,
            frame = values.getValue("frame"),
            scriptFrame = values.getValue("script_frame"),
            scriptCalls = values.getValue("script_calls"),
            guard = values.getValue("guard"),
            hookOk = values.getValue("hook_ok"),
        )
    }

    private fun readWindow(pid: Int, base: ULong, window: CodeWindow): ByteArray {
        if (windows.none { it.offset == window.offset && it.size == window.size }) {
            throw IllegalArgumentException("Not a profile field")
        }
        return readFixed(pid, base, window.offset, window.size)
    }

    private fun readFixed(pid: Int, base: ULong, offset: Int, size: Int): ByteArray {
        val allowed = windows.map { it.offset to it.size }.toSet() + setOf(
            LeonidaBuild.godRequested,
            LeonidaBuild.godTracked,
            LeonidaBuild.godOverride,
        )
        if ((offset to size) !in allowed && LeonidaBuild.readinessFields.none { it.value == offset && size == 4 }) {
            throw IllegalArgumentException("Not a profile field")
        }
        request(LeonidaBuild.MEM_READ, packRead(pid, base + offset.toULong(), size))
        status()
        return pipe.recvExact(size)
    }

    private fun status() {
        val word = ByteBuffer.wrap(pipe.recvExact(4)).order(ByteOrder.LITTLE_ENDIAN).int
        if (word != DebugCommands.WIRE_SUCCESS) throw DiagnosticException("Debugger rejected request")
    }

    private fun exactU32(): Long =
        ByteBuffer.wrap(pipe.recvExact(4)).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and MASK

    private fun packRead(pid: Int, address: ULong, size: Int): ByteArray =
        ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(pid)
            .putLong(address.toLong())
            .putInt(size)
            .array()

    private fun u32Of(bytes: ByteArray): Int =
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).int

    private fun ascii(body: ByteArray, at: Int, len: Int): String {
        val raw = body.copyOfRange(at, at + len)
        val end = raw.indexOf(0).let { if (it < 0) raw.size else it }
        val slice = raw.copyOfRange(0, end)
        if (slice.any { it < 0 }) throw DiagnosticException("Non-ASCII debugger string")
        return slice.toString(Charsets.US_ASCII)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

