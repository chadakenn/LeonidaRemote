package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Exact original v0.4b1 pending-action words. No virtual pad, arbitrary addresses or remote calls.
 * The original game's script tick performs the actual action. An idle word after dispatch is
 * an acknowledgement of consumption only, not proof of the resulting game effect. */
enum class B1DirectAction(val row: Int, val header: Long, val labelRva: Int, val label: String,
                         internal val mailbox: Int, internal val value: Int,
                         internal val consumer: CodeWindow) {
    SAVE_POSITION(0x641d0,0x60000,0x77079,"Save current position",0x9f07c,6,teleportWindow),
    SAVED_POSITION(0x64210,0x70000,0x7b6db,"Teleport to saved position",0x9f07c,7,teleportWindow),
    WAYPOINT(0x63ed0,0xb0000,0x76bb8,"Teleport to waypoint",0x9f07c,11,teleportWindow),
    OBJECTIVE(0x63f50,0xc0000,0x7a4db,"Teleport to objective",0x9f07c,12,teleportWindow),
    REPAIR(0x660b0,0x1f0000,0x760f9,"Repair vehicle",0xc6230,1,vehicleActionWindow),
    ENGINE(0x66130,0x200000,0x7c934,"Fix engine",0xc6230,2,vehicleActionWindow),
    FUEL(0x66170,0x210000,0x73c56,"Refill fuel & charger",0xc6230,3,vehicleActionWindow),
    UPRIGHT(0x661b0,0x270000,0x76108,"Flip upright",0xc6230,9,vehicleActionWindow),
    HEAL(0x67ca0,0x1002b0000,0x741bd,"Full heal",0xbfcf4,1,healWindow),
    ARMOUR(0x67ce0,0x5002b0000,0x7d8bd,"Refill armour",0xbfcf4,5,healWindow),
    ALL_WEAPONS(0x672a0,0x300290000,0x75324,"Give all weapons",0xc7454,3,ammoWindow),
    MAX_AMMO(0x67320,0x100290000,0x7614f,"Max ammo",0xc7454,1,ammoWindow),
    REFILL_CLIP(0x67360,0x200290000,0x7de3c,"Refill clip",0xc7454,2,ammoWindow),
    STOP_ANIMATION(0x69ce0,0x500350000,0x7674b,"Stop animation",0xc9cd8,5,animationWindow);
    companion object {
        fun forDescriptor(row: Int, header: Long, labelRva: Int): B1DirectAction? =
            values().singleOrNull { it.row == row && it.header == header && it.labelRva == labelRva }
    }
}
private val teleportWindow = CodeWindow(0x1ecf6,70,"4c132822c9be6ff94c259b43bed4c12cc2ad25ce94eb5077a7c3901a63a0e489")
private val vehicleActionWindow = CodeWindow(0xf59a,152,"fba3081444e8228f3ccedf6f187a623111e7d3eeee986ec906da08be2622f71d")
private val healWindow = CodeWindow(0x7408,304,"5cd0161dea5716e34883b35d764be0ab6dac7ea933a51f3b7c5bdcedc4cb48e3")
private val ammoWindow = CodeWindow(0x12bf0,149,"9a8cbea1cba6189f05dd12b6e75403d44a0fd3cc148e99510eaf50ade32f4c55")
private val animationWindow = CodeWindow(0x185cc,248,"415eca76fb41cba3370b29df5e053ad09bd668dee112e081f547d2c5f38def7a")

enum class B1DirectOutcome { CONSUMED, UNCONFIRMED }
data class B1DirectReceipt(val label: String, val outcome: B1DirectOutcome)

/** Narrow write capability used by the typed direct dispatcher. No public raw write method. */
internal fun sendB1DirectWord(pipe: BytePipe, identity: ForegroundIdentity, offset: Int, value: Int, allowed: () -> Boolean) {
    require(identity.pid > 0 && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION)
    val valid = B1DirectAction.values().any { it.mailbox == offset && it.value == value } ||
        when(offset) {
            0x9c0f0 -> value in 0..326
            0xc7450 -> value in 1..111
            0x9f14c -> value in 0..1663
            0x9f148 -> value == 2
            else -> false
        }
    require(valid) { "Not a supported original command word" }
    fun status() {
        if (ByteBuffer.wrap(pipe.recvExact(4)).order(ByteOrder.LITTLE_ENDIAN).int != DebugCommands.WIRE_SUCCESS)
            throw DiagnosticException("Debugger rejected direct command")
    }
    if(!allowed()) throw DiagnosticException("Story-mode authorization withdrawn")
    pipe.send(ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(DebugCommands.MAGIC).putInt(0xBDAA0003.toInt()).putInt(16)
        .putInt(identity.pid).putLong((LeonidaBuild.imageBase + offset.toULong()).toLong()).putInt(4).array())
    status()
    if(!allowed()) throw DiagnosticException("Authorization withdrawn before command")
    pipe.send(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
    status()
}
