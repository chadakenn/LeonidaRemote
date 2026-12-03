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


fun validB1ActionRoute(route: List<B1MenuStep>): Boolean =
    route.isNotEmpty() && route.size <= 16 && route.first().page == 0 &&
        route.last().kind == 0 && route.none { it.page == 51 } &&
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
    WEAPON(48, 14, 111), VEHICLE(39, 24, 327)
}
data class B1StudioTarget(val kind: B1StudioKind, val category: Int, val index: Int,
    val ordinal: Int, val name: String, val categoryName: String) {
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
