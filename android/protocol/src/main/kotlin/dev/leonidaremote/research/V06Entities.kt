package dev.leonidaremote.research

import dev.leonidaremote.compatibility.UniversalCatalog
import dev.leonidaremote.compatibility.UniversalCatalogEntry
import dev.leonidaremote.compatibility.VerifiedRelease
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reviewed v0.6 entity interfaces. The original script, not Android, calls game natives. */
internal object V06EntityLayout {
    const val MENU = 0x4fe5d0 + 0x1000
    const val MODEL_REQUEST = 0x128978
    const val MODEL_ARGUMENT = 0x12897c
    const val MODEL_BUSY = 0x1288e8
    const val VEHICLE_REQUEST = 0x118fe0
    const val OBJECT_REQUEST = 0x146b90
    const val OBJECT_SECONDARY = 0x146b94
    const val OBJECT_EDITOR_REQUEST = 0x146e34
    const val OBJECT_PED_REQUEST = 0x146e38
    const val PAGE = 0x128760
    const val OBJECT_STATUS = 0x13d8b0
    const val OBJECT_PENDING = 0x13d8b4
    const val OBJECT_CATEGORY = 0x13d8c0
    const val CACHE_CATEGORY = 0x1188d0
    const val CURSOR = 0x1188d4
    const val CACHE_START = 0x13d8c4
    const val CACHE_COUNT = 0x13d8c8
    const val CACHE = 0x146f30
    const val GROUPS = 0x147bc0
    val characters = CodeWindow(0xea750, 19968, "77ef46f5ee9aca04fed4034ddf9bd941b3e8d94459c09223fcbececd34aafca2")
    val characterClasses = CodeWindow(0xfb5e0, 204, "be045128097d0de6a8cc52b6f54eef2e2d0908c5b8ddff11f1a4f07156739d96")
    val vehicles = CodeWindow(0xf1e30, 5232, "929799b90f41b3bc6b671a28e9219ae0280726a1182f1b5afb72884f9c8fcc67")
    val vehicleClasses = CodeWindow(0xfa130, 288, "ac4dd42eb52965df9cbef3be416de1c836979e2a735bf55dfc3ec501c5aa9b74")
    val vehicleLabels = CodeWindow(0xf32a0, 786, "81e7fcc92033281112ac6afa4d9d1def2c776d9147bfdfb633c3f0b7a2bf6edb")
    val modelCode = listOf(
        CodeWindow(0x27c0d, 1700, "61d58e731df9e9d9c09489d5d6c2de97de6eb5981bcfa924b4f65325e61e1116"),
        CodeWindow(0x1d5bf, 16, "ce42c47159244e4807a7a9128ebb7f8e6e08ccb766a2348f324c9ff9ae03be62"),
        CodeWindow(0xac028, 41, "cfb34025edebffc2a67eac207bd11c3c261234b8d30e3552a6fee77f792ee6c5"),
        CodeWindow(0x5ba9e, 74, "2a082d637aaef114bf9eba59986c25b60c023c7481e702ec2163454fca55261f"),
    )
    val vehicleCode = listOf(
        CodeWindow(0x57f4, 109, "3a4c1e27b6586c38eb1f6afac330bdc9729a847f82e8bb4fabbc799848ef3663"),
        CodeWindow(0xac064, 30, "1f7aeac4e83c6ecd23e27affa2a271f36de9ad8988b640a972af2ee2779f7eff"),
    )
    val objectCode = listOf(
        CodeWindow(0x6ab2, 693, "1d9146b7c005c802d5d038862ef880f99038c84881d7bdc5d90b6b89f06e5429"),
        CodeWindow(0x70d2, 264, "f09aa357dbaf894981a4cb2fd9e00a6e58451639ba62594061247765a0fccb14"),
        CodeWindow(0x723f, 48, "a68ef6350d6a5255b3bb959d1c7a270916df09164fbf30e8888321668594a1a3"),
        CodeWindow(0x9025, 170, "f51b0db9600e09604bb23672ad37518c34414a5e7aecfa01f322a13822c53062"),
        CodeWindow(0xab958, 9, "7c65d23888ee18f5bf2b60bddfbc9ed024d638dc3969eda523a2479f57360a4c"),
        CodeWindow(0x649b1, 187, "8bd5a23fdf379012add1936a134695b575c432692d17415db328ed9faaab348a"),
    )
}

/** Every permitted entity write is a bounded original request or a leased selector. */
internal fun v06EntityWordAllowed(offset: Int, value: Int): Boolean = when (offset) {
    V06EntityLayout.MODEL_REQUEST -> value == 2
    V06EntityLayout.MODEL_ARGUMENT -> value in 0..1663
    V06EntityLayout.VEHICLE_REQUEST -> value in 0..326
    V06EntityLayout.OBJECT_REQUEST -> value in 0x100000..0x100322
    V06EntityLayout.PAGE -> value in listOf(0, 72, 73)
    V06EntityLayout.OBJECT_STATUS -> value == 0
    V06EntityLayout.OBJECT_CATEGORY -> value in 0..102
    V06EntityLayout.CACHE_CATEGORY -> value == -1
    V06EntityLayout.CURSOR -> value in 0..802
    else -> false
}

internal fun V06ModCommands.model(ordinal: Int, label: String, allowed: () -> Boolean): B1DirectReceipt {
    require(ordinal in 0..1663)
    val canonical = UniversalCatalog.read(release, "data").single { it.id == "table:4:$ordinal" }
    require(canonical.label == label) { "Character selection changed" }
    val s = session("command.model", V06EntityLayout.modelCode,
        listOf(V06EntityLayout.characters, V06EntityLayout.characterClasses), allowed)
    fun idle() = s.word(V06EntityLayout.MODEL_REQUEST) == 0 && s.word(V06EntityLayout.MODEL_BUSY) == 0
    s.guard()
    check(idle()) { "Original model change still running" }
    s.stage(V06EntityLayout.MODEL_ARGUMENT, ordinal)
    return s.publish(V06EntityLayout.MODEL_REQUEST, 2, 0, canonical.label) {
        idle() && s.word(V06EntityLayout.MODEL_ARGUMENT) == ordinal
    }
}

/** Labels and indices come from this release's exact original table, retaining vehicle favorites. */
internal fun v06VehicleCatalog(release: VerifiedRelease): List<UniversalCatalogEntry> {
    require(release.profile.loaderSha256 == LeonidaBuild.V06_LOADER_SHA256 && release.profile.reviewed)
    fun read(w: CodeWindow): ByteArray = release.slice(V06EntityLayout.MENU + w.offset, w.size).also {
        require(dev.leonidaremote.loader.sha256Hex(it) == w.sha256) { "Original vehicle table changed" }
    }
    val records = ByteBuffer.wrap(read(V06EntityLayout.vehicles)).order(ByteOrder.LITTLE_ENDIAN)
    val classes = ByteBuffer.wrap(read(V06EntityLayout.vehicleClasses)).order(ByteOrder.LITTLE_ENDIAN)
    val names = read(V06EntityLayout.vehicleLabels)
    fun name(offset: Int): String {
        require(offset in 1 until names.size)
        val stop = (offset until names.size).firstOrNull { names[it] == 0.toByte() } ?: error("Invalid vehicle label")
        return String(names, offset, stop - offset, Charsets.UTF_8).replace("&amp;", "&")
    }
    var cursor = 0
    val result = ArrayList<UniversalCatalogEntry>(327)
    repeat(24) { category ->
        val first = classes.getShort(category * 12).toInt() and 65535
        val count = classes.getShort(category * 12 + 2).toInt() and 65535
        require(first == cursor && count > 0 && first + count <= 327)
        val categoryName = name(classes.getInt(category * 12 + 4))
        repeat(count) { index ->
            val ordinal = first + index
            val offset = records.getShort(ordinal * 16 + 14).toInt() and 65535
            val label = if (offset == 0) B1VehicleModelKeys.label(records.getInt(ordinal * 16 + 8)) else name(offset)
            result.add(UniversalCatalogEntry("vehicle:$ordinal", label, categoryName))
        }
        cursor += count
    }
    require(cursor == 327)
    return result
}

internal fun V06ModCommands.vehicle(ordinal: Int, label: String, allowed: () -> Boolean): B1DirectReceipt {
    require(ordinal in 0..326)
    val row = v06VehicleCatalog(release)[ordinal]
    require(row.label == label) { "Vehicle selection changed" }
    val s = session("command.vehicle_spawn", V06EntityLayout.vehicleCode,
        listOf(V06EntityLayout.vehicles, V06EntityLayout.vehicleClasses, V06EntityLayout.vehicleLabels), allowed)
    return s.publish(V06EntityLayout.VEHICLE_REQUEST, ordinal, -1, row.label)
}

internal fun V06ModCommands.objectSpawn(category: Int, index: Int, label: String, allowed: () -> Boolean): B1DirectReceipt {
    require(category in 0..102 && index in 0..802)
    val rows = UniversalCatalog.read(release, "objects")
    val canonical = rows.single { it.id == "catalog:$category:$index" }
    require(canonical.label == label) { "Object selection changed" }
    val resource = release.resource("objects")
    val b = ByteBuffer.wrap(resource).order(ByteOrder.LITTLE_ENDIAN)
    val groupAt = 64 + category * 32
    val first = b.getInt(groupAt)
    val count = b.getInt(groupAt + 4)
    require(index < count)
    val group = resource.copyOfRange(groupAt, groupAt + 32)
    val at = 3360 + (first + index) * 48
    val record = resource.copyOfRange(at, at + 48)
    val s = session("command.object", V06EntityLayout.objectCode, allowed = allowed)
    fun pending() = s.bytes(V06EntityLayout.OBJECT_PENDING, 1).single() != 0.toByte()
    fun idle() = listOf(V06EntityLayout.OBJECT_REQUEST, V06EntityLayout.OBJECT_SECONDARY,
        V06EntityLayout.OBJECT_EDITOR_REQUEST, V06EntityLayout.OBJECT_PED_REQUEST).all { s.word(it) == 0 }
    fun categoryMatches() = s.word(V06EntityLayout.OBJECT_STATUS) == 2 && s.word(0x147b90) == 103 &&
        s.word(0x147b98) == 13412 && s.bytes(V06EntityLayout.GROUPS + category * 32, 32).contentEquals(group)
    fun matches(): Boolean {
        if (pending() || !categoryMatches() || s.word(V06EntityLayout.OBJECT_CATEGORY) != category ||
            s.word(V06EntityLayout.CACHE_CATEGORY) != category) return false
        val start = s.word(V06EntityLayout.CACHE_START)
        val size = s.word(V06EntityLayout.CACHE_COUNT)
        if (start !in 0..802 || size !in 1..64 || index !in start until start + size) return false
        return s.bytes(V06EntityLayout.CACHE + (index - start) * 48, 48).contentEquals(record)
    }
    s.guard()
    check(s.word(V06EntityLayout.PAGE) == 0 && !pending() && idle()) { "Original object database is busy" }
    var lease = 0
    try {
        if (!matches()) {
            if (!categoryMatches()) {
                check(s.word(V06EntityLayout.OBJECT_STATUS) != -2) { "Original loader rejected object database" }
                s.stage(V06EntityLayout.OBJECT_STATUS, 0)
                lease = 72
                s.put(V06EntityLayout.PAGE, lease)
                var ready = false
                repeat(90) {
                    if (!ready) {
                        s.pause(); s.guard()
                        check(s.word(V06EntityLayout.PAGE) == 72 && idle()) { "Original object database page changed" }
                        check(s.word(V06EntityLayout.OBJECT_STATUS) !in listOf(-2, -3)) { "Original loader could not load object database" }
                        ready = !pending() && categoryMatches()
                    }
                }
                check(ready) { "Original object categories not ready" }
            }
            check(!pending() && idle() && categoryMatches() && s.word(V06EntityLayout.PAGE) == lease) { "Original object category changed" }
            s.stage(V06EntityLayout.OBJECT_CATEGORY, category)
            s.stage(V06EntityLayout.CACHE_CATEGORY, -1)
            s.stage(V06EntityLayout.CURSOR, index)
            lease = 73
            s.put(V06EntityLayout.PAGE, lease)
            var ready = false
            repeat(90) {
                if (!ready) {
                    s.pause(); s.guard()
                    check(s.word(V06EntityLayout.PAGE) == 73 && idle() && s.word(V06EntityLayout.OBJECT_CATEGORY) == category) {
                        "Original object cache selection changed"
                    }
                    ready = matches()
                }
            }
            check(ready) { "Original object record not confirmed" }
        }
    } finally {
        if (lease != 0) s.cleanup(V06EntityLayout.PAGE, lease, 0) {
            s.word(V06EntityLayout.OBJECT_CATEGORY) == category || lease == 72
        }
    }
    return s.publish(V06EntityLayout.OBJECT_REQUEST, 0x100000 + index, 0, canonical.label) {
        s.word(V06EntityLayout.PAGE) == 0 && idle() && matches()
    }
}
