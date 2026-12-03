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
    ARMOUR(0x67ce0,0x5002b0000,0x7d8bd,"Refill armour",0xbfcf4,5,CodeWindow(0x80d1,168,"c7cb160fd7c7cc52004b5fcc97f4a4f8b2b7b75203999014889a893ab91da2a3")),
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
            0xc9cd8 -> value in 16..82 || value in 0x1000..0x10ff
            0x9c0f0 -> value in 0..326
            0xc7450 -> value in 1..111
            0x9f14c -> value in 0..1663
            0x9f148 -> value == 2
            else -> false
        }
    require(valid) { "Not a supported original command word" }
    writeB1Word(pipe,identity,offset,value,allowed)
}

private fun writeB1Word(pipe: BytePipe,identity: ForegroundIdentity,offset: Int,value: Int,allowed: () -> Boolean) {
    require(identity.pid > 0 && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION)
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

/** Original 67 quick animation entries, in the table's exact order. */
enum class B1QuickAnimation(val label: String) {
    P0("Techno (male)"),
    P1("Hip hop (male)"),
    P2("Twerk"),
    P3("Push-ups"),
    P4("Sit-ups"),
    P5("Yoga"),
    P6("Meditate"),
    P7("Cheer"),
    P8("Selfie"),
    P9("Drunk (vomit)"),
    P10("Techno (female)"),
    P11("Techno max (male)"),
    P12("Techno max (female)"),
    P13("Hip hop (female)"),
    P14("Hip hop chill (male)"),
    P15("Hip hop cringe"),
    P16("Latin (female)"),
    P17("Latin (male)"),
    P18("Rock (male)"),
    P19("Rock (female)"),
    P20("Rock max (male)"),
    P21("Rock + drink"),
    P22("Drunk dance"),
    P23("Railing techno"),
    P24("Pole dance (front)"),
    P25("Pole dance (back)"),
    P26("Pole look (loop)"),
    P27("Pole idle (low)"),
    P28("Pole idle (med)"),
    P29("Pole enter"),
    P30("Stripper idle 1"),
    P31("Stripper idle 2"),
    P32("Stripper walk"),
    P33("Club dance (Jason)"),
    P34("Club head bob (Jason)"),
    P35("Club paired (Jason)"),
    P36("Twerk 2"),
    P37("Twerk (stage)"),
    P38("Twerk (booth)"),
    P39("Twerk (railing)"),
    P40("Sexy hip hop"),
    P41("Sexy hip hop max"),
    P42("Sexy latin"),
    P43("Sexy latin, hands up"),
    P44("Sexy rock max"),
    P45("Sexy techno max"),
    P46("Sexy techno"),
    P47("Dancer waiting A"),
    P48("Dancer waiting B"),
    P49("Dancer waiting C"),
    P50("Sexy (railing)"),
    P51("Talk (male)"),
    P52("Talk (female)"),
    P53("Angry (male)"),
    P54("Angry (female)"),
    P55("Annoyed"),
    P56("Shocked"),
    P57("Karen shouting"),
    P58("Cheer (female)"),
    P59("Smoke (railing)"),
    P60("Drunk smoke (railing)"),
    P61("Sunbathe"),
    P62("Cower"),
    P63("Music, upbeat"),
    P64("Sleep (Jason)"),
    P65("Sleep (Lucia)"),
    P66("Selfie (kneel)");
    val command: Int get() = 16 + ordinal
}

/** Only an imported wardrobe record can select one of these two original script mailboxes. */
internal fun sendB1Wardrobe(pipe: BytePipe,identity: ForegroundIdentity,entry: B1WardrobeEntry,allowed: () -> Boolean) {
    require(entry.hash!=0)
    writeB1Word(pipe,identity,if(entry.kind==B1WardrobeKind.GARMENT) 0x9f1b8 else 0x9f178,entry.hash,allowed)
}

internal enum class B1DictionaryField(val offset: Int) {
    HASH(0x9c268), COUNT(0x9c26c), NAME_PROGRESS(0x9c270), NAME_BATCH(0x9c274),
    STATE(0x9c27c), TICKS(0x9c280), HIDDEN_PAGE(0x9f004)
}
internal fun sendB1DictionaryField(pipe: BytePipe,identity: ForegroundIdentity,field: B1DictionaryField,value: Int,allowed: () -> Boolean) {
    require(when(field) {
        B1DictionaryField.HASH -> value!=0
        B1DictionaryField.STATE -> value==1
        B1DictionaryField.HIDDEN_PAGE -> value==0 || value==71
        else -> value==0
    })
    writeB1Word(pipe,identity,field.offset,value,allowed)
}
data class B1DirectClip(val index: Int,val hash: Int,val label: String)
data class B1DirectClipList(val identity: ForegroundIdentity,val dictionary: Int,val clips: List<B1DirectClip>)

data class B1BodyOption(val category: Int,val index: Int,val hash: Int)
data class B1BodyCategory(val index: Int,val label: String,val current: Int,val options: List<B1BodyOption>)
data class B1BodySnapshot(val identity: ForegroundIdentity,val actor: List<Int>,val categories: List<B1BodyCategory>)
data class B1WornVariant(val garment: Int,val label: String,val variants: List<Int>)
data class B1WornSnapshot(val identity: ForegroundIdentity,val actor: List<Int>,val garments: List<B1WornVariant>)

internal enum class B1WardrobeField(val offset: Int) {
    REFRESH_BODY(0xa5944), REFRESH_WORN(0x9f714), VARIANT(0x9f1c0), ITEM(0x9f1b8)
}
internal fun sendB1WardrobeField(pipe: BytePipe,identity: ForegroundIdentity,field: B1WardrobeField,value: Int,allowed: () -> Boolean) {
    require(when(field) {
        B1WardrobeField.REFRESH_BODY,B1WardrobeField.REFRESH_WORN -> value==1
        B1WardrobeField.VARIANT,B1WardrobeField.ITEM -> value!=0
    })
    writeB1Word(pipe,identity,field.offset,value,allowed)
}
