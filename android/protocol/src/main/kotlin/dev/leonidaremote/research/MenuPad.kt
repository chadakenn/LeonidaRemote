package dev.leonidaremote.research

/** Standard ScePad bit values, passed through by PBS's virtual controller. */
enum class MenuPad(val mask: Int) {
    UP(0x10), RIGHT(0x20), DOWN(0x40), LEFT(0x80),
    CROSS(0x4000), CIRCLE(0x2000), SQUARE(0x8000), TRIANGLE(0x1000),
    MENU(0x04 or 0x20)
}

fun menuPadPacket(sequence: Long, button: MenuPad?): String {
    require(sequence in 0..0xffffffffL)
    return "$sequence,${button?.mask ?: 0},128,128,128,128,0,0"
}


/** Original menu coordinates, not independent game-native command IDs. */
data class B1MenuCursor(val identity: ForegroundIdentity, val interactive: Boolean, val page: Int, val index: Int)
data class B1MenuStep(val page: Int, val index: Int, val descriptorRva: Int, val header: Long, val labelRva: Int, val label: String) {
    init {
        require(page in 0..181 && index in 0..2000)
        require(descriptorRva in 0x633f0..0x6fe30 && labelRva in 0x719e0 until 0x9ad34)
        require((header and 255L) in 0..6)
    }
    val kind: Int get() = (header and 255L).toInt()
    val submenu: Int? get() = if (kind == 1) ((header ushr 8) and 255L).toInt() else null
}


fun validB1ActionRoute(route: List<B1MenuStep>): Boolean = validB1ControlRoute(route) && route.last().kind == 0

fun validB1ControlRoute(route: List<B1MenuStep>): Boolean =
    route.isNotEmpty() && route.size <= 16 && route.first().page == 0 &&
        route.last().kind in listOf(0,2,3,4) && route.none { it.page == 51 } &&
        route.map { it.page }.distinct().size == route.size &&
        route.zipWithNext().all { (current, next) ->
            current.kind == 1 && current.submenu == next.page &&
                current.header == (1L or (next.page.toLong() shl 8))
        }

fun b1MoveConfirmed(before: B1MenuCursor, after: B1MenuCursor, target: B1MenuStep): Boolean =
    before.interactive && after.interactive && before.identity == after.identity &&
        before.page == target.page && after.page == target.page &&
        when {
            before.index < target.index -> after.index in (before.index + 1)..target.index
            before.index > target.index -> after.index in target.index until before.index
            else -> false
        }


/** A pinned studio item uses a category-local menu index, never a native invocation ID. */
enum class B1StudioKind(val page: Int, val categories: Int, val entries: Int) {
    WEAPON(48, 14, 111), VEHICLE(39, 24, 327), CHARACTER(18, 17, 1664)
}
data class B1StudioTarget(val kind: B1StudioKind, val category: Int, val index: Int,
    val ordinal: Int, val name: String, val categoryName: String, val modelHash: Int? = null) {
    init {
        require(category in 0 until kind.categories && index in 0 until kind.entries &&
            ordinal in 0 until kind.entries && name.isNotBlank() && categoryName.isNotBlank())
    }
}
fun b1StudioMoveConfirmed(before: B1MenuCursor, after: B1MenuCursor, target: B1StudioTarget): Boolean =
    before.interactive && after.interactive && before.identity == after.identity &&
        before.page == target.kind.page && after.page == before.page &&
        when {
            before.index < target.index -> after.index in (before.index + 1)..target.index
            before.index > target.index -> after.index in target.index until before.index
            else -> false
        }


internal fun validateB1StudioResource(target: B1StudioTarget, classes: ByteArray, entries: ByteArray, labels: ByteArray) {
    require(target.kind != B1StudioKind.CHARACTER)
    val weapon = target.kind == B1StudioKind.WEAPON
    val stride = if (weapon) 28 else 16
    require(classes.size == target.kind.categories * 12 && entries.size == target.kind.entries * stride)
    val c = java.nio.ByteBuffer.wrap(classes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    val e = java.nio.ByteBuffer.wrap(entries).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    fun label(offset: Int): String {
        require(offset in 1 until labels.size)
        var end = offset
        while (end < labels.size && labels[end] != 0.toByte()) end++
        require(end < labels.size && end > offset)
        return String(labels, offset, end-offset, Charsets.UTF_8).replace("&amp;", "&")
    }
    val at = target.category * 12
    val first = c.getShort(at).toInt() and 65535
    val count = c.getShort(at+2).toInt() and 65535
    require(target.index < count && first + target.index == target.ordinal)
    require(label(c.getInt(at+4)) == target.categoryName)
    val offset = e.getShort(target.ordinal * stride + if (weapon) 22 else 14).toInt() and 65535
    if (offset == 0 && !weapon) {
        require(target.modelHash != null && e.getInt(target.ordinal * stride + 8) == target.modelHash)
    } else require(label(offset) == target.name)
}


/** Exact static paths from the supplied v0.4b1 ELF into the original generated category lists. */
fun B1StudioKind.categoryRoute(): List<B1MenuStep> = when (this) {
    B1StudioKind.CHARACTER -> listOf(
        B1MenuStep(0, 1, 0x63430, 0x1301L, 0x7aa22, "Player Model Menu"),
        B1MenuStep(19, 0, 0x64270, 0x1101L, 0x74c0f, "Model Changer"))
    B1StudioKind.VEHICLE -> listOf(
        B1MenuStep(0, 4, 0x634f0, 0x2501L, 0x78b98, "Vehicle Menu"),
        B1MenuStep(37, 0, 0x65f30, 0x2601L, 0x7d879, "Spawn Vehicle"))
    B1StudioKind.WEAPON -> listOf(
        B1MenuStep(0, 6, 0x63570, 0x2e01L, 0x76088, "Weapon Menu"),
        B1MenuStep(46, 0, 0x67220, 0x2f01L, 0x7d8a1, "Give weapon"))
}
val B1StudioKind.categoryPage: Int get() = page - 1
val B1StudioTarget.categoryIndex: Int get() = category + if (kind == B1StudioKind.CHARACTER) 1 else 0

fun cursorProgress(before: B1MenuCursor, after: B1MenuCursor, page: Int, index: Int): Boolean =
    before.interactive && after.interactive && before.identity == after.identity &&
        before.page == page && after.page == page &&
        when {
            before.index < index -> after.index in (before.index + 1)..index
            before.index > index -> after.index in index until before.index
            else -> false
        }


/** LAN1 tree data; leaf first is the dictionary hash, not a native function address. */
data class B1AnimationNode(val id: Int, val first: Int, val count: Int, val label: String) {
    init {
        require(id in 0 until 108114 && count in 0..2599 && label.isNotBlank())
        if (count > 0) require(first > id && first <= 108114 - count)
    }
}
data class B1AnimationClip(val index: Int, val hash: Int, val name: String)
data class B1ClipSnapshot(val cursor: B1MenuCursor, val dictionaryHash: Int, val clips: List<B1AnimationClip>)
fun validB1AnimationRoute(route: List<B1AnimationNode>): Boolean =
    route.size in 2..24 && route.first().id in 0..13 && route.last().count == 0 &&
        route.zipWithNext().all { (p, c) -> p.count > 0 && c.id in p.first until p.first + p.count }
fun animationMenuRoute(root: Int): List<B1MenuStep> {
    require(root in 0..13)
    val labels = listOf("Facial (182)", "Dances (1362)", "Workout (288)", "Phone &amp; selfies (2018)",
        "Smoking &amp; drinking (4393)", "Gestures &amp; reactions (7972)", "Animals (4276)", "Vehicles (12065)",
        "Combat (9311)", "Sitting &amp; lying (5127)", "Movement (6925)", "Ambient &amp; scenarios (3319)",
        "Cutscenes &amp; missions (7220)", "Other (5661)")
    val pointers = listOf(0x7675a,0x7d429,0x75d5b,0x7debd,0x761d1,0x7a55a,0x73cac,0x7b1fe,0x77bfd,0x796a1,0x73cbb,0x790d2,0x736cc,0x7ded8)
    return listOf(B1MenuStep(0,11,0x636b0,0x3f01,0x7d81f,"Animations Menu"),
        B1MenuStep(63,9+root,0x69da0+root*64,0x4601L or (root.toLong() shl 32),pointers[root],labels[root]))
}


/** Original wardrobe menu uses the current model's runtime-generated lists. */
data class B1OutfitRow(val index: Int, val label: String, val button: MenuPad, val id: Int = 0)
data class B1OutfitSnapshot(val cursor: B1MenuCursor, val identityFields: List<Int>, val rows: List<B1OutfitRow>)
fun outfitMenuRoute(presets: Boolean = false) = listOf(
    B1MenuStep(0,1,0x63430,0x1301,0x7aa22,"Player Model Menu"),
    if (presets) B1MenuStep(19,2,0x642f0,0x3e01,0x79565,"Outfit presets")
    else B1MenuStep(19,1,0x642b0,0x1601,0x7b0fa,"Outfit Changer")
)
val outfitCategoryNames = listOf("Hair","Face","Head & Eyes","Tops","Bottoms","Feet","Accessories","Tattoos","Body Hair","Effects")
fun outfitRootRows(): List<B1OutfitRow> = listOf(
    B1OutfitRow(0,"Wardrobe camera",MenuPad.CROSS),
    B1OutfitRow(1,"Ready outfits",MenuPad.CROSS),
    B1OutfitRow(2,"Variants of worn items",MenuPad.CROSS),
    B1OutfitRow(3,"Body shape",MenuPad.CROSS)
) + outfitCategoryNames.mapIndexed { i, label -> B1OutfitRow(i+4,label,MenuPad.CROSS,i) }
