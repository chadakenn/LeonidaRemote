package dev.leonidaremote.research

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.loader.sha256Hex
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** First v0.6 operation, independently decoded from the exact original embedded ELF.
 * Only the original script-owned boolean is written; code and tracked fields are never patched.
 * Static/protocol validation is not physical gameplay validation. */
enum class V06Setting(val feature: String, val label: String, val category: String,
    internal val offset: Int, internal val row: Int, internal val labelRva: Int, internal val consumer: CodeWindow) {
    NO_RAGDOLL("command.player.no_ragdoll", "No ragdoll", "Player", 0x14e9e4, 0xcd830, 0xe2052,
        CodeWindow(0x97d4, 556, "cc850d2209371b4336b5976eda802fca6f38bdc5c4ff05954707a924a9d5229e"));

    fun accepts(value: Int) = value == 0 || value == 1
    internal fun descriptorMatches(bytes: ByteArray): Boolean {
        if (bytes.size != 32) return false
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return b.long == 2L && b.long.toULong() == LeonidaBuild.imageBase + labelRva.toULong() &&
            b.long.toULong() == LeonidaBuild.imageBase + offset.toULong() && b.int == 0 && b.int == 0
    }
}

data class V06SettingsSnapshot(val identity: ForegroundIdentity, val values: Map<V06Setting, Int>)

/** Read/write boundary permits deterministic protocol tests without opening a console connection. */
interface V06SettingsIO {
    fun version()
    fun foreground(): ForegroundIdentity
    fun maps(pid: Int): List<MapRange>
    fun read(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int): ByteArray
    fun write(identity: ForegroundIdentity, setting: V06Setting, value: Int, allowed: () -> Boolean)
    fun pause() = Thread.sleep(100)
}

class V06Settings internal constructor(private val profile: CompatibilityProfile, private val observedHash: String,
                                      private val io: V06SettingsIO) {
    constructor(release: VerifiedRelease, io: V06SettingsIO): this(release.profile, release.profile.loaderSha256, io)
    companion object {
        internal val root = CodeWindow(0x50, 1036, "f5e5f22a2168ba92acf7017c1482483f9cd8ef2d34f109009a980b34ca975261")
        // The original has a second no-ragdoll consumer in its native helper path.
        internal val helpers = listOf(
            CodeWindow(0x95b0, 32, "0e1a6f78dd3839848df406c4f580763d2a0d309e26fb81c7a365aec50e0b058c"),
            CodeWindow(0x5c54f, 73, "de6a5b237435f46ea6c6147b7a3b484d2c7729ef0fd1a3f70406aea2cffd5642"),
            CodeWindow(0x5b9cf, 129, "e9ccf7a0e32ad4a0caad1a64cb71140e3f3115c24f1c834d0e50640a921a784a"),
            CodeWindow(0x9a16d, 38, "4c6be6364c1e9a803ce4551dc7c8f1a1dffbf0ce13b7794a98f388a172d22cdc"),
            CodeWindow(0x9a0df, 70, "b77932269f8008c3c2c03e93701c04070c1362556f8f78a19ea82c19e2272559"),
            CodeWindow(0x5c160, 42, "f8d64c73a7f25374ff96f734f5082a5c66ee44cb02f73bbb0a20e286c363c5ab"),
        )
        internal const val TRACKED = 0x14e9cc
        internal const val TICK = 0x11a388
        internal val guards = listOf(0x128730, 0x128734, 0x11a360)
    }
    private fun word(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int): Int =
        ByteBuffer.wrap(io.read(identity, ranges, offset, 4, 1)).order(ByteOrder.LITTLE_ENDIAN).int
    private fun guard(identity: ForegroundIdentity, ranges: List<MapRange>, allowed: () -> Boolean) {
        check(allowed() && io.foreground() == identity) { "Console session changed" }
        check(guards.all { word(identity, ranges, it) == 0 }) { "Close the original menu and resume offline story mode" }
        check(allowed()) { "Authorization withdrawn" }
    }
    fun read(settings: List<V06Setting>, allowed: () -> Boolean): V06SettingsSnapshot {
        require(settings.isNotEmpty() && settings.size <= V06Setting.entries.size && settings.distinct().size == settings.size)
        require(profile.commandAdapter == "v06-settings" && observedHash == CompatibilityProfile.V06_HASH)
        settings.forEach { CapabilityRegistry(profile).requireCommand(it.feature, observedHash) }
        check(allowed()) { "Confirm offline story mode" }
        io.version()
        val identity = io.foreground()
        check(identity.pid > 0 && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION) {
            "Unsupported foreground game"
        }
        val ranges = io.maps(identity.pid)
        for (window in (LeonidaBuild.v06Signatures + root + helpers + settings.map { it.consumer }).distinct()) {
            check(sha256Hex(io.read(identity, ranges, window.offset, window.size, 5)) == window.sha256) {
                "v0.6 runtime fingerprint mismatch"
            }
        }
        settings.forEach {
            check(it.descriptorMatches(io.read(identity, ranges, it.row, 32, 1))) { "Original setting descriptor mismatch" }
        }
        guard(identity, ranges, allowed)
        val tick = word(identity, ranges, TICK)
        var active = false
        repeat(10) {
            if (!active) {
                io.pause()
                guard(identity, ranges, allowed)
                active = word(identity, ranges, TICK) != tick
            }
        }
        check(active) { "Original script tick is not active" }
        val values = settings.associateWith {
            word(identity, ranges, it.offset).also { value -> check(it.accepts(value)) { "Unexpected original setting value" } }
        }
        // Desired-field echo is insufficient: wait for the ORIGINAL consumer's tracked byte.
        // A missing ped can leave the request unconsumed. Poll reads only; never retry a write.
        var consumed = false
        repeat(10) {
            if (!consumed) {
                guard(identity, ranges, allowed)
                check(word(identity, ranges, V06Setting.NO_RAGDOLL.offset) == values[V06Setting.NO_RAGDOLL]) {
                    "Original setting changed during readback"
                }
                val tracked = io.read(identity, ranges, TRACKED, 1, 1).single().toInt() and 255
                check(tracked in 0..1) { "Unexpected original tracked state" }
                consumed = tracked == values[V06Setting.NO_RAGDOLL]
                if (!consumed) io.pause()
            }
        }
        check(consumed) { "Original script has not confirmed the setting. Check the game before retrying." }
        guard(identity, ranges, allowed)
        return V06SettingsSnapshot(identity, values)
    }
    fun change(expected: V06SettingsSnapshot, setting: V06Setting, value: Int, allowed: () -> Boolean): V06SettingsSnapshot {
        require(setting.accepts(value) && expected.values.containsKey(setting))
        val before = read(listOf(setting), allowed)
        check(before.identity == expected.identity && before.values[setting] == expected.values[setting]) {
            "Original setting changed; refresh before editing"
        }
        if (before.values[setting] == value) return before
        val ranges = io.maps(before.identity.pid)
        val address = LeonidaBuild.imageBase + setting.offset.toULong()
        check(ranges.any { it.start <= address && address + 4uL <= it.end && it.prot and 3 == 3 }) { "Setting is not writable" }
        guard(before.identity, ranges, allowed)
        check(word(before.identity, ranges, setting.offset) == before.values[setting]) { "Original setting changed before write" }
        check((io.read(before.identity, ranges, TRACKED, 1, 1).single().toInt() and 255) == before.values[setting]) {
            "Original script state changed before write"
        }
        guard(before.identity, ranges, allowed)
        io.write(before.identity, setting, value, allowed)
        // Exactly one write. Failed or lost readback never causes an automatic retry.
        val after = read(listOf(setting), allowed)
        check(after.identity == before.identity && after.values[setting] == value) { "Write sent; readback unconfirmed. Check the game." }
        return after
    }
}

internal fun sendV06Setting(pipe: BytePipe, identity: ForegroundIdentity, setting: V06Setting, value: Int, allowed: () -> Boolean) {
    require(identity.pid > 0 && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION)
    require(setting.accepts(value))
    fun status() {
        check(ByteBuffer.wrap(pipe.recvExact(4)).order(ByteOrder.LITTLE_ENDIAN).int == dev.leonidaremote.loader.DebugCommands.WIRE_SUCCESS) {
            "Debugger rejected setting write"
        }
    }
    check(allowed()) { "Authorization withdrawn" }
    pipe.send(ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(dev.leonidaremote.loader.DebugCommands.MAGIC).putInt(0xBDAA0003.toInt()).putInt(16)
        .putInt(identity.pid).putLong((LeonidaBuild.imageBase + setting.offset.toULong()).toLong()).putInt(4).array())
    status()
    check(allowed()) { "Authorization withdrawn before value" }
    pipe.send(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
    status()
}
