package dev.leonidaremote.research

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.loader.sha256Hex
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Compiled, original-specific boolean settings. No address comes from a downloaded profile. */
enum class V05Setting(val feature: String, val label: String, val category: String,
    internal val offset: Int, internal val row: Int, internal val labelRva: Int, internal val consumer: CodeWindow) {
    INFINITE_HEALTH("command.player.infinite_health", "Infinite health (ragdoll)", "Player", 0xc7bc0, 0x6be90, 0x78fae, CodeWindow(0x7ca3, 415, "0be1b836f8c1aef300e1b958fef790ccab0e5b257f43a227ec64377d99a54089")),
    NO_RAGDOLL("command.player.no_ragdoll", "No ragdoll", "Player", 0xc7ba4, 0x6bed0, 0x78055, CodeWindow(0x7bed, 182, "8b5dd2e133a1e1dd5a8df5b36a9e9e80a3ec5d16f9404d25142c884a04ea3aea")),
    INFINITE_BREATH("command.player.infinite_breath", "Infinite breath", "Player", 0xc7c20, 0x6bf10, 0x7b22f, CodeWindow(0x89c2, 227, "9878a80724b8d9a366f31713616d61f7c3b0b114fdb137d22e4220bdcce69720")),
    NEVER_WANTED("command.player.never_wanted", "Never wanted", "Player", 0xc88a4, 0x66e90, 0x73c59, CodeWindow(0xb8ee, 796, "10a1b71ff524ea777c002455cb3344de9641842272d703474d148e8b87429347")),
    VEHICLE_GOD("command.vehicle.god_mode", "Vehicle god mode", "Vehicle", 0xcf4e4, 0x654f0, 0x79acd, CodeWindow(0x10e4b, 41, "39bc9f8a00ca5f3fdb9dd0cf41ddfcb51b90003972dce3af08fa2fbb3f4b0a80")),
    NO_VISUAL_DAMAGE("command.vehicle.no_visual_damage", "No visual damage", "Vehicle", 0xcf480, 0x65530, 0x795b2, CodeWindow(0xf9c9, 296, "4242e35dd3241d7475ac3fb206080bdc05383c4f72daa9ccb8af183b72e02010")),
    INFINITE_FUEL("command.vehicle.infinite_fuel", "Infinite fuel", "Vehicle", 0xda004, 0x655f0, 0x788ee, CodeWindow(0x27f94, 53, "ca5a10659c6f4151d0d907ea6689ddc44c3194fa88364959f71527a1bfbd0d40"));

    fun accepts(value: Int) = value == 0 || value == 1
    internal fun descriptorMatches(bytes: ByteArray): Boolean {
        if (bytes.size != 32) return false
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return b.long == 2L && b.long.toULong() == LeonidaBuild.imageBase + labelRva.toULong() &&
            b.long.toULong() == LeonidaBuild.imageBase + offset.toULong() && b.int == 0 && b.int == 0
    }
}

data class V05SettingsSnapshot(val identity: ForegroundIdentity, val values: Map<V05Setting, Int>)

/** Read/write boundary permits deterministic protocol tests without opening a console connection. */
interface V05SettingsIO {
    fun version()
    fun foreground(): ForegroundIdentity
    fun maps(pid: Int): List<MapRange>
    fun read(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int): ByteArray
    fun write(identity: ForegroundIdentity, setting: V05Setting, value: Int, allowed: () -> Boolean)
    fun pause() = Thread.sleep(100)
}

class V05Settings internal constructor(private val profile: CompatibilityProfile, private val observedHash: String,
                                      private val io: V05SettingsIO) {
    constructor(release: VerifiedRelease, io: V05SettingsIO): this(release.profile, release.profile.loaderSha256, io)
    companion object {
        internal val root = CodeWindow(0x50, 959, "35eef361994bed4f1eeceeeb9ef1c4726bf28bf8f42d8364f40335f75830b275")
        internal const val TICK = 0x9fcf8
        internal val guards = listOf(0xa2080, 0xa2084, 0xa20c0)
    }
    private fun word(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int): Int =
        ByteBuffer.wrap(io.read(identity, ranges, offset, 4, 1)).order(ByteOrder.LITTLE_ENDIAN).int
    private fun guard(identity: ForegroundIdentity, ranges: List<MapRange>, allowed: () -> Boolean) {
        check(allowed() && io.foreground() == identity) { "Console session changed" }
        check(guards.all { word(identity, ranges, it) == 0 }) { "Close the original menu and resume offline story mode" }
        check(allowed()) { "Authorization withdrawn" }
    }
    fun read(settings: List<V05Setting>, allowed: () -> Boolean): V05SettingsSnapshot {
        require(settings.isNotEmpty() && settings.size <= V05Setting.entries.size && settings.distinct().size == settings.size)
        require(profile.commandAdapter == "v05-basic" && observedHash == CompatibilityProfile.V05_HASH)
        settings.forEach { CapabilityRegistry(profile).requireCommand(it.feature, observedHash) }
        check(allowed()) { "Confirm offline story mode" }
        io.version()
        val identity = io.foreground()
        check(identity.pid > 0 && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION) {
            "Unsupported foreground game"
        }
        val ranges = io.maps(identity.pid)
        for (window in (LeonidaBuild.v05Signatures + root + settings.map { it.consumer }).distinct()) {
            check(sha256Hex(io.read(identity, ranges, window.offset, window.size, 5)) == window.sha256) {
                "v0.5b runtime fingerprint mismatch"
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
        guard(identity, ranges, allowed)
        return V05SettingsSnapshot(identity, values)
    }
    fun change(expected: V05SettingsSnapshot, setting: V05Setting, value: Int, allowed: () -> Boolean): V05SettingsSnapshot {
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
        guard(before.identity, ranges, allowed)
        io.write(before.identity, setting, value, allowed)
        // Exactly one write. Failed or lost readback never causes an automatic retry.
        val after = read(listOf(setting), allowed)
        check(after.identity == before.identity && after.values[setting] == value) { "Write sent; readback unconfirmed. Check the game." }
        return after
    }
}

internal fun sendV05Setting(pipe: BytePipe, identity: ForegroundIdentity, setting: V05Setting, value: Int, allowed: () -> Boolean) {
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
