package dev.leonidaremote.research

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.loader.DebugCommands
import dev.leonidaremote.loader.sha256Hex
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Same debugger transport and original-script mailbox contract as the B1 direct adapter.
 * The compiled v0.6 implementations own addresses; a catalog ID never supplies an address. */
interface V06ModIO {
    fun version()
    fun foreground(): ForegroundIdentity
    fun maps(pid: Int): List<MapRange>
    fun read(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int): ByteArray
    fun write(identity: ForegroundIdentity, offset: Int, value: Int, allowed: () -> Boolean)
    fun pause() = Thread.sleep(120)
}

class V06ModCommands(internal val release: VerifiedRelease, private val io: V06ModIO) {
    companion object {
        internal const val MENU = 0x4fe5d0
        internal fun feature(resource: String, id: String): String? = when {
            resource == "vehicles" && id.matches(Regex("vehicle:[0-9]+")) -> "command.vehicle_spawn"
            resource == "objects" && id.matches(Regex("catalog:[0-9]+:[0-9]+")) -> "command.object"
            resource == "animations" && id.matches(Regex("dict:[0-9]+")) -> "command.animation"
            resource == "data" && (id.startsWith("GARMENT:") || id.startsWith("OUTFIT:")) -> "command.wardrobe"
            resource == "data" && id.matches(Regex("table:4:[0-9]+")) -> "command.model"
            resource == "data" && id.matches(Regex("table:[23]:[0-9]+")) -> "command.teleport"
            else -> null
        }
        fun supports(release: VerifiedRelease, resource: String, entryId: String): Boolean = runCatching {
            require(release.profile.loaderSha256 == LeonidaBuild.V06_LOADER_SHA256)
            val feature = requireNotNull(feature(resource, entryId))
            CapabilityRegistry(release.profile).requireCommand(feature, release.profile.loaderSha256)
            val rows = if (resource == "vehicles") vehicles(release) else UniversalCatalog.read(release, resource)
            require(rows.any { it.id == entryId })
            true
        }.getOrDefault(false)

        fun vehicles(release: VerifiedRelease): List<UniversalCatalogEntry> = v06VehicleCatalog(release)
    }

    internal fun session(feature: String, windows: List<CodeWindow>, data: List<CodeWindow> = emptyList(),
                         allowed: () -> Boolean, observe: (V06ModSession) -> Unit = {}): V06ModSession {
        require(release.profile.loaderSha256 == LeonidaBuild.V06_LOADER_SHA256)
        CapabilityRegistry(release.profile).requireCommand(feature, release.profile.loaderSha256)
        check(allowed()) { "Confirm offline story mode with no ViceOnline session" }
        io.version()
        val identity = io.foreground()
        check(identity.pid > 0 && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION) {
            "Unsupported foreground game"
        }
        val session = V06ModSession(identity, io.maps(identity.pid), io, allowed)
        (LeonidaBuild.v06Signatures + V06Settings.root + windows).distinct().forEach { session.verify(it, 5) }
        data.distinct().forEach { session.verify(it, 1) }
        session.guard()
        // Sample pending mailboxes before the liveness wait. That wait can let the script consume them.
        observe(session)
        val before = session.word(V06Settings.TICK)
        var moving = false
        repeat(10) {
            if (!moving) {
                session.pause(); session.guard()
                moving = session.word(V06Settings.TICK) != before
            }
        }
        check(moving) { "Original script tick is not active" }
        return session
    }

    fun execute(resource: String, entryId: String, allowed: () -> Boolean): B1DirectReceipt {
        require(supports(release, resource, entryId)) { "No validated v0.6 command for this selection" }
        val row = (if (resource == "vehicles") vehicles(release) else UniversalCatalog.read(release, resource)).single { it.id == entryId }
        return when (feature(resource, entryId)) {
            "command.model" -> model(entryId.substringAfterLast(':').toInt(), row.label, allowed)
            "command.vehicle_spawn" -> vehicle(entryId.substringAfter(':').toInt(), row.label, allowed)
            "command.object" -> {
                val parts = entryId.split(':')
                objectSpawn(parts[1].toInt(), parts[2].toInt(), row.label, allowed)
            }
            "command.wardrobe" -> applyWardrobe(V05Resources.wardrobe(release).single { it.identity == entryId }, allowed)
            "command.teleport" -> teleport(entryId, row.label, allowed)
            else -> error("Load the animation dictionary and select an original clip")
        }
    }

    fun loadDictionary(entryId: String, allowed: () -> Boolean): B1DirectClipList {
        require(supports(release, "animations", entryId))
        return loadV06Dictionary(entryId, allowed)
    }
    fun playClip(expected: B1DirectClipList, clip: B1DirectClip, allowed: () -> Boolean): B1DirectReceipt =
        playV06Clip(expected, clip, allowed)
}

/** Reuses B1's staged-argument / final-trigger / read-only acknowledgement lifecycle.
 * Every mutation rechecks foreground, offline guards, authorization and mapped protections. */
internal class V06ModSession(val identity: ForegroundIdentity, val ranges: List<MapRange>,
                             private val io: V06ModIO, private val allowed: () -> Boolean) {
    fun bytes(offset: Int, size: Int, protection: Int = 1): ByteArray {
        require(offset >= 0 && size in 1..(1024 * 1024) && offset.toLong() + size <= 0x1914d8)
        val address = LeonidaBuild.imageBase + offset.toULong()
        check(ranges.any { it.start <= address && address + size.toULong() <= it.end && it.prot and protection == protection }) {
            "Expected v0.6 runtime mapping missing"
        }
        return io.read(identity, ranges, offset, size, protection).also { check(it.size == size) }
    }
    fun word(offset: Int): Int = ByteBuffer.wrap(bytes(offset, 4)).order(ByteOrder.LITTLE_ENDIAN).int
    fun verify(window: CodeWindow, protection: Int = 5) {
        check(sha256Hex(bytes(window.offset, window.size, protection)) == window.sha256) { "v0.6 runtime fingerprint mismatch" }
    }
    fun guard() = guard(true)
    private fun guard(checkAuthorization: Boolean) {
        check((!checkAuthorization || allowed()) && io.foreground() == identity) { "Console session or authorization changed" }
        check(V06Settings.guards.all { word(it) == 0 }) { "Close the original menu and resume offline story mode" }
        check(!checkAuthorization || allowed()) { "Authorization withdrawn" }
    }
    fun pause() = io.pause()
    private fun writable(offset: Int) {
        val address = LeonidaBuild.imageBase + offset.toULong()
        check(ranges.any { it.start <= address && address + 4uL <= it.end && it.prot and 3 == 3 }) { "Original command field is not writable" }
    }
    fun put(offset: Int, value: Int) {
        require(v06ModWordAllowed(offset, value)) { "Unreviewed v0.6 command field or value" }
        guard(); writable(offset); guard()
        io.write(identity, offset, value, allowed)
    }
    fun stage(offset: Int, value: Int) {
        put(offset, value)
        check(word(offset) == value) { "Original staged argument changed" }
        guard()
    }
    fun publish(offset: Int, value: Int, idle: Int, label: String, verifyArgument: () -> Boolean = { true }): B1DirectReceipt {
        guard(); check(word(offset) == idle) { "Previous original command is still pending" }
        writable(offset)
        guard(); check(verifyArgument()) { "Selected original argument changed" }
        check(word(offset) == idle) { "Original command mailbox changed" }
        val tick = word(V06Settings.TICK)
        put(offset, value)
        repeat(40) {
            pause()
            guard()
            val current = word(offset)
            if (current == idle && word(V06Settings.TICK) != tick) return B1DirectReceipt(label, B1DirectOutcome.CONSUMED)
            if (current != value && current != idle) return B1DirectReceipt(label, B1DirectOutcome.UNCONFIRMED)
        }
        return B1DirectReceipt(label, B1DirectOutcome.UNCONFIRMED)
    }
    /** Restore only an owned enumeration selector. Never a gameplay request or arbitrary rollback. */
    fun cleanup(offset: Int, expected: Int, value: Int, owns: () -> Boolean) {
        require(offset in setOf(0x128760, 0x118a08) && value == 0)
        guard(false)
        if (word(offset) != expected || !owns()) return
        writable(offset); guard(false)
        check(v06ModWordAllowed(offset, value))
        io.write(identity, offset, value) { true }
        check(word(offset) == value) { "Original enumeration cleanup unconfirmed" }
    }
}

internal fun v06TeleportWordAllowed(offset: Int, value: Int): Boolean = false

/** Saved-place coordinates and waypoint triggers do not yet have a closed v0.6 apply contract. */
internal fun V06ModCommands.teleport(entryId: String, label: String, allowed: () -> Boolean): B1DirectReceipt {
    check(allowed()) { "Confirm offline story mode with no ViceOnline session" }
    error("No validated v0.6 teleport contract for $label")
}

internal fun v06ModWordAllowed(offset: Int, value: Int): Boolean =
    v06EntityWordAllowed(offset, value) || v06WardrobeAnimationWordAllowed(offset, value) || v06TeleportWordAllowed(offset, value)

internal fun sendV06ModWord(pipe: BytePipe, identity: ForegroundIdentity, offset: Int, value: Int, allowed: () -> Boolean) {
    require(identity.pid > 0 && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION)
    require(v06ModWordAllowed(offset, value))
    fun status() = check(ByteBuffer.wrap(pipe.recvExact(4)).order(ByteOrder.LITTLE_ENDIAN).int == DebugCommands.WIRE_SUCCESS) {
        "Debugger rejected original mod request"
    }
    check(allowed()) { "Authorization withdrawn" }
    pipe.send(ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN).putInt(DebugCommands.MAGIC)
        .putInt(0xBDAA0003.toInt()).putInt(16).putInt(identity.pid)
        .putLong((LeonidaBuild.imageBase + offset.toULong()).toLong()).putInt(4).array())
    status()
    check(allowed()) { "Authorization withdrawn before value" }
    pipe.send(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
    status()
}
