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
