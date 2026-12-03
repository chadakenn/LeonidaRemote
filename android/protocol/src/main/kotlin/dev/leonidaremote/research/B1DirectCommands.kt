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
    STOP_ANIMATION(0x69ce0,0x500350000,0x7674b,"Stop animation",0xc9cd8,5,animationWindow),
    NATURAL_WEATHER(0x652b0,0x150000L,0x7ce43,"Natural weather",0xb2bfc,1,weatherDirectWindow),
    WEATHER_0(0x653f0,0x140000L,0x73b5e,"Sunny",0xb2bfc,1632247697,weatherDirectWindow),
    WEATHER_1(0x65430,0x100140000L,0x7c1b7,"Clear",0xb2bfc,916995460,weatherDirectWindow),
    WEATHER_2(0x65470,0x200140000L,0x7b500,"Clouds",0xb2bfc,821931868,weatherDirectWindow),
    WEATHER_3(0x654b0,0x300140000L,0x765fd,"Overcast",0xb2bfc,0xbb898d2dL.toInt(),weatherDirectWindow),
    WEATHER_4(0x654f0,0x400140000L,0x7b507,"Dark overcast",0xb2bfc,433385945,weatherDirectWindow),
    WEATHER_5(0x65530,0x500140000L,0x76b4f,"Misty",0xb2bfc,1500834021,weatherDirectWindow),
    WEATHER_6(0x65570,0x600140000L,0x7cd36,"Fog",0xb2bfc,0xd61bde01L.toInt(),weatherDirectWindow),
    WEATHER_7(0x655b0,0x700140000L,0x751bc,"Drizzle",0xb2bfc,0x995c7f44L.toInt(),weatherDirectWindow),
    WEATHER_8(0x655f0,0x800140000L,0x7c1bd,"Shower",0xb2bfc,0xe72679d5L.toInt(),weatherDirectWindow),
    WEATHER_9(0x65630,0x900140000L,0x7a336,"Rain",0xb2bfc,1420204096,weatherDirectWindow),
    WEATHER_10(0x65670,0xa00140000L,0x7c74b,"Thunder",0xb2bfc,0xb677829fL.toInt(),weatherDirectWindow),
    WEATHER_11(0x656b0,0xb00140000L,0x7a33b,"Thunderstorm",0xb2bfc,2082228755,weatherDirectWindow),
    WEATHER_12(0x656f0,0xc00140000L,0x73516,"Hurricane",0xb2bfc,839715153,weatherDirectWindow),
    WEATHER_13(0x65730,0xd00140000L,0x77017,"Sandstorm",0xb2bfc,0xb17f6111L.toInt(),weatherDirectWindow),
    TIME_0(0x658b0,0x6400160000L,0x7aaa6,"+1 hour",0xb381c,100,timeDirectWindow),
    TIME_1(0x658f0,0x6500160000L,0x7bd64,"-1 hour",0xb381c,101,timeDirectWindow),
    TIME_2(0x65970,0x100160000L,0x7c925,"Midnight 00:00",0xb381c,1,timeDirectWindow),
    TIME_3(0x659b0,0x600160000L,0x7416e,"Dawn 05:00",0xb381c,6,timeDirectWindow),
    TIME_4(0x659f0,0x900160000L,0x7365d,"Morning 08:00",0xb381c,9,timeDirectWindow),
    TIME_5(0x65a30,0xd00160000L,0x7c318,"Noon 12:00",0xb381c,13,timeDirectWindow),
    TIME_6(0x65a70,0x1100160000L,0x7a504,"Afternoon 16:00",0xb381c,17,timeDirectWindow),
    TIME_7(0x65ab0,0x1400160000L,0x760d3,"Sunset 19:00",0xb381c,20,timeDirectWindow),
    TIME_8(0x65af0,0x1700160000L,0x78156,"Night 22:00",0xb381c,23,timeDirectWindow),
    CLEAN_PLAYER(0x67ea0,0x2002b0000L,0x7474d,"Clean player",0xbfcf4,2,healWindow),
    TELEPORT_FORWARD(0x6d410,0x80000L,0x79b61,"Teleport forward",0x9f07c,8,teleportWindow),
    WASH(0x661f0,0x1b0000L,0x7bd6c,"Wash",0xc6238,1,washDirectWindow),
    REMOVE_TRACKERS(0x66430,0x3c0000L,0x7de04,"Remove trackers on nearby cars",0xc622c,1,trackerDirectWindow),
    BOOST(0x66570,0x1d0000L,0x7aad3,"Boost now",0xc6200,1,boostDirectWindow),
    CLEAR_WANTED(0x68e80,0x2002e0000L,0x7c35b,"Clear wanted level",0xbfea0,2,wantedDirectWindow),
    DELETE_LAST_VEHICLE(0x6d690,0x1a0000L,0x75ddd,"Delete last spawned",0xb48c4,1,deleteDirectWindow),
    POSSESS_NEAREST(0x68460,0x100320000L,0x79a78,"Possess nearest ped",0xc2134,1,pedDirectWindow),
    RETURN_CHARACTER(0x684a0,0x200320000L,0x75350,"Return to my character",0xc2134,2,pedDirectWindow),
    CLONE_CHARACTER(0x68560,0x300320000L,0x7369b,"Clone yourself",0xc2134,3,pedDirectWindow),
    DELETE_CLONES(0x685a0,0x400320000L,0x7ab46,"Delete clones",0xc2134,4,pedDirectWindow),
    SPAWN_BODYGUARDS(0x6a5b0,0x600320000L,0x76773,"Spawn bodyguard(s)",0xc2134,6,pedDirectWindow),
    DELETE_BODYGUARDS(0x6a5f0,0x700320000L,0x76786,"Delete all bodyguards",0xc2134,7,pedDirectWindow),
    GUARD_WEAPON(0x6a7f0,0x800320000L,0x786ea,"Give weapon to guards",0xc2134,8,pedDirectWindow),
    REVIVE_PED(0x6a8b0,0xb00320000L,0x781b5,"Revive dead ped next to me",0xc2134,11,pedDirectWindow),
    RANDOM_OUTFIT(0x699d0,0x600340000L,0x7cef8,"Random outfit",0xafd58,6,outfitDirectWindow),
    UNDO_OUTFIT(0x69a10,0x500340000L,0x7b79f,"Undo last change",0xafd58,5,outfitDirectWindow),
    RAGDOLL_NOW(0x6b7d0,0x101003a0000L,0x7d96d,"Ragdoll now",0x9cd54,257,extraDirectWindow),
    REPAIR_DOORS(0x660f0,0x211003a0000L,0x776b6,"Repair car (doors, glass)",0x9cd54,529,extraDirectWindow),
    SAVE_LOADOUT(0x673a0,0x306003a0000L,0x776e3,"Save loadout",0x9cd54,774,extraDirectWindow),
    RESTORE_LOADOUT(0x673e0,0x307003a0000L,0x75335,"Restore loadout",0x9cd54,775,extraDirectWindow),
    GIVE_PARACHUTE(0x67420,0x302003a0000L,0x77105,"Give parachute",0x9cd54,770,extraDirectWindow),
    NEXT_SEAT(0x6c0b0,0x202003a0000L,0x7820a,"Next seat",0x9cd54,514,extraDirectWindow),
    SHUFFLE_SEAT(0x6c0f0,0x204003a0000L,0x73d53,"Shuffle seat (animated)",0x9cd54,516,extraDirectWindow),
    LAST_CAR_COME(0x6c1b0,0x216003a0000L,0x7df03,"Last car: come to me",0x9cd54,534,extraDirectWindow),
    CLONE_LAST_CAR(0x6c1f0,0x215003a0000L,0x75d83,"Clone last car (model)",0x9cd54,533,extraDirectWindow),
    STOP_FACE_CLIP(0x6ce50,0x507003a0000L,0x7b818,"Stop face clip",0x9cd54,1287,extraDirectWindow),
    STOP_SCENARIO(0x6ced0,0x504003a0000L,0x7abce,"Stop scenario",0x9cd54,1284,extraDirectWindow),
    CLEAR_BLOOD(0x6f600,0x103003a0000L,0x7ac6d,"Clear blood",0x9cd54,259,extraDirectWindow),
    CLEAR_AREA(0x6d110,0x3002d0000L,0x7c30d,"Clear area",0xc2fc4,3,worldDirectWindow),
    TELEPORT_UP(0x6d490,0x4002d0000L,0x7ca71,"Teleport up",0xc2fc4,4,worldDirectWindow),
    CONSUMABLE_0(0x6e0b0,0x3d0000L,0x75410,"Hors d'Oeuvres",0xbfdac,1,consumableDirectWindow),
    CONSUMABLE_1(0x6e0f0,0x1003d0000L,0x73750,"Bam's Buns",0xbfdac,2,consumableDirectWindow),
    CONSUMABLE_2(0x6e130,0x2003d0000L,0x73dbe,"Granola Bar",0xbfdac,3,consumableDirectWindow),
    CONSUMABLE_3(0x6e170,0x3003d0000L,0x76cc7,"Candybox Milk Chocolate",0xbfdac,4,consumableDirectWindow),
    CONSUMABLE_4(0x6e1b0,0x4003d0000L,0x79b90,"Meteorite Bar",0xbfdac,5,consumableDirectWindow),
    CONSUMABLE_5(0x6e1f0,0x5003d0000L,0x79183,"Angel-Os",0xbfdac,6,consumableDirectWindow),
    CONSUMABLE_6(0x6e230,0x6003d0000L,0x7cf90,"Muesli",0xbfdac,7,consumableDirectWindow),
    CONSUMABLE_7(0x6e270,0x7003d0000L,0x747ce,"Bocadillos Chips",0xbfdac,8,consumableDirectWindow),
    CONSUMABLE_8(0x6e2b0,0x8003d0000L,0x7b26e,"Flaming O's Chili Chips",0xbfdac,9,consumableDirectWindow),
    CONSUMABLE_9(0x6e2f0,0x9003d0000L,0x7df4b,"Maize Balls",0xbfdac,10,consumableDirectWindow),
    CONSUMABLE_10(0x6e330,0xa003d0000L,0x7a0b2,"Phat Chips",0xbfdac,11,consumableDirectWindow),
    CONSUMABLE_11(0x6e370,0xb003d0000L,0x7375b,"Quads Chips",0xbfdac,12,consumableDirectWindow),
    CONSUMABLE_12(0x6e3b0,0xc003d0000L,0x777c7,"Belial Hot Sauce (inventory)",0xbfdac,13,consumableDirectWindow),
    CONSUMABLE_13(0x6e3f0,0xd003d0000L,0x777e4,"Glazed Donut",0xbfdac,14,consumableDirectWindow),
    CONSUMABLE_14(0x6e430,0xe003d0000L,0x76cdf,"Empanada",0xbfdac,15,consumableDirectWindow),
    CONSUMABLE_15(0x6e470,0xf003d0000L,0x767f5,"Fuel Tank Protein Bar",0xbfdac,16,consumableDirectWindow),
    CONSUMABLE_16(0x6e4b0,0x10003d0000L,0x747df,"Throb Protein Bar",0xbfdac,17,consumableDirectWindow),
    CONSUMABLE_17(0x6e4f0,0x11003d0000L,0x7a628,"Apple",0xbfdac,18,consumableDirectWindow),
    CONSUMABLE_18(0x6e530,0x12003d0000L,0x7a62e,"Hot Dog",0xbfdac,19,consumableDirectWindow),
    CONSUMABLE_19(0x6e570,0x13003d0000L,0x7c3ff,"Mac and Cheese",0xbfdac,20,consumableDirectWindow),
    CONSUMABLE_20(0x6e5b0,0x14003d0000L,0x79716,"Cheese Pasta",0xbfdac,21,consumableDirectWindow),
    CONSUMABLE_21(0x6e5f0,0x15003d0000L,0x7a0bd,"Sandwich",0xbfdac,22,consumableDirectWindow),
    CONSUMABLE_22(0x6e630,0x16003d0000L,0x74da9,"Barracho Beer",0xbfdac,23,consumableDirectWindow),
    CONSUMABLE_23(0x6e670,0x17003d0000L,0x7d9b6,"Dreich Pilsner",0xbfdac,24,consumableDirectWindow),
    CONSUMABLE_24(0x6e6b0,0x18003d0000L,0x76ce8,"Lavazas Beer",0xbfdac,25,consumableDirectWindow),
    CONSUMABLE_25(0x6e6f0,0x19003d0000L,0x73dca,"Logger Beer",0xbfdac,26,consumableDirectWindow),
    CONSUMABLE_26(0x6e730,0x1a003d0000L,0x7d9c5,"Patriot Beer",0xbfdac,27,consumableDirectWindow),
    CONSUMABLE_27(0x6e770,0x1b003d0000L,0x771ff,"Pindayho Beer",0xbfdac,28,consumableDirectWindow),
    CONSUMABLE_28(0x6e7b0,0x1c003d0000L,0x79b9e,"Pisswasser Pilsner",0xbfdac,29,consumableDirectWindow),
    CONSUMABLE_29(0x6e7f0,0x1d003d0000L,0x7918c,"Stronzo Beer",0xbfdac,30,consumableDirectWindow),
    CONSUMABLE_30(0x6e830,0x1e003d0000L,0x7720d,"Pisswasser Can",0xbfdac,31,consumableDirectWindow),
    CONSUMABLE_31(0x6e870,0x1f003d0000L,0x777f1,"Pisswasser 6-Pack",0xbfdac,32,consumableDirectWindow),
    CONSUMABLE_32(0x6e8b0,0x20003d0000L,0x7a0c6,"Patriot 6-Pack",0xbfdac,33,consumableDirectWindow),
    CONSUMABLE_33(0x6e8f0,0x21003d0000L,0x79bb1,"Logger 6-Pack",0xbfdac,34,consumableDirectWindow),
    CONSUMABLE_34(0x6e930,0x22003d0000L,0x7ac4e,"Barracho 6-Pack",0xbfdac,35,consumableDirectWindow),
    CONSUMABLE_35(0x6e970,0x23003d0000L,0x7b286,"Lavazas 6-Pack",0xbfdac,36,consumableDirectWindow),
    CONSUMABLE_36(0x6e9b0,0x24003d0000L,0x762b1,"Pindayho 6-Pack",0xbfdac,37,consumableDirectWindow),
    CONSUMABLE_37(0x6e9f0,0x25003d0000L,0x78766,"Protein Shake",0xbfdac,38,consumableDirectWindow),
    CONSUMABLE_38(0x6ea30,0x26003d0000L,0x7b88f,"Champagne",0xbfdac,39,consumableDirectWindow),
    CONSUMABLE_39(0x6ea70,0x27003d0000L,0x77c7f,"La Nuit Etoilee Champagne",0xbfdac,40,consumableDirectWindow),
    CONSUMABLE_40(0x6eab0,0x28003d0000L,0x77c99,"Coffee (Mug)",0xbfdac,41,consumableDirectWindow),
    CONSUMABLE_41(0x6eaf0,0x29003d0000L,0x7a636,"Coffee (Low)",0xbfdac,42,consumableDirectWindow),
    CONSUMABLE_42(0x6eb30,0x2a003d0000L,0x758dc,"Coffee (Low 2)",0xbfdac,43,consumableDirectWindow),
    CONSUMABLE_43(0x6eb70,0x2b003d0000L,0x76cf5,"Coffee (Mid)",0xbfdac,44,consumableDirectWindow),
    CONSUMABLE_44(0x6ebb0,0x2c003d0000L,0x78774,"Coffee (High)",0xbfdac,45,consumableDirectWindow),
    CONSUMABLE_45(0x6ebf0,0x2d003d0000L,0x7ac5e,"Coffee Grounds",0xbfdac,46,consumableDirectWindow),
    CONSUMABLE_46(0x6ec30,0x2e003d0000L,0x747f1,"Sprunk Fuel Soda",0xbfdac,47,consumableDirectWindow),
    CONSUMABLE_47(0x6ec70,0x2f003d0000L,0x79723,"Smoothie",0xbfdac,48,consumableDirectWindow),
    CONSUMABLE_48(0x6ecb0,0x30003d0000L,0x7d4c6,"Blitz Berry Smoothie",0xbfdac,49,consumableDirectWindow),
    CONSUMABLE_49(0x6ecf0,0x31003d0000L,0x7be30,"Blitz Green Smoothie",0xbfdac,50,consumableDirectWindow),
    CONSUMABLE_50(0x6ed30,0x32003d0000L,0x7d9d2,"Soda Bottle",0xbfdac,51,consumableDirectWindow),
    CONSUMABLE_51(0x6ed70,0x33003d0000L,0x79bbf,"eCola Soda",0xbfdac,52,consumableDirectWindow),
    CONSUMABLE_52(0x6edb0,0x34003d0000L,0x79199,"Sprunk Soda",0xbfdac,53,consumableDirectWindow),
    CONSUMABLE_53(0x6edf0,0x35003d0000L,0x74db7,"Mr Enigma Soda",0xbfdac,54,consumableDirectWindow),
    CONSUMABLE_54(0x6ee30,0x36003d0000L,0x7721c,"Fizzazz Soda",0xbfdac,55,consumableDirectWindow),
    CONSUMABLE_55(0x6ee70,0x37003d0000L,0x77803,"CBD Soda",0xbfdac,56,consumableDirectWindow),
    CONSUMABLE_56(0x6eeb0,0x38003d0000L,0x74802,"Raine Water",0xbfdac,57,consumableDirectWindow),
    CONSUMABLE_57(0x6eef0,0x39003d0000L,0x78c8b,"Macbeth Whiskey",0xbfdac,58,consumableDirectWindow),
    CONSUMABLE_58(0x6ef30,0x3a003d0000L,0x74276,"Red: Crimson Harlot",0xbfdac,59,consumableDirectWindow),
    CONSUMABLE_59(0x6ef70,0x3b003d0000L,0x7cf97,"First Aid Kit",0xbfdac,60,consumableDirectWindow),
    CONSUMABLE_60(0x6efb0,0x3c003d0000L,0x7972c,"Trauma Kit",0xbfdac,61,consumableDirectWindow),
    CONSUMABLE_61(0x6eff0,0x3d003d0000L,0x76d02,"Adrenaline",0xbfdac,62,consumableDirectWindow),
    CONSUMABLE_62(0x6f030,0x3e003d0000L,0x73dd6,"Zombix",0xbfdac,63,consumableDirectWindow),
    CONSUMABLE_63(0x6f070,0x3f003d0000L,0x7cfa5,"Energy Bar",0xbfdac,64,consumableDirectWindow),
    CONSUMABLE_64(0x6f0b0,0x40003d0000L,0x74dc6,"Vitality Manifestick",0xbfdac,65,consumableDirectWindow),
    CONSUMABLE_65(0x6f0f0,0x41003d0000L,0x7c40e,"Pure Manifestick",0xbfdac,66,consumableDirectWindow),
    CONSUMABLE_66(0x6f130,0x42003d0000L,0x7cfb0,"Body Armor",0xbfdac,67,consumableDirectWindow),
    CONSUMABLE_67(0x6f170,0x43003d0000L,0x79bca,"Ammo Pack",0xbfdac,68,consumableDirectWindow),
    CONSUMABLE_68(0x6f1b0,0x44003d0000L,0x7cfbb,"Explosives Pack",0xbfdac,69,consumableDirectWindow),
    CONSUMABLE_69(0x6f1f0,0x45003d0000L,0x79737,"Cigarettes",0xbfdac,70,consumableDirectWindow);
    companion object {
        fun forDescriptor(row: Int, header: Long, labelRva: Int): B1DirectAction? =
            values().singleOrNull { it.row == row && it.header == header && it.labelRva == labelRva }
    }
}
private val weatherDirectWindow = CodeWindow(0x2027,137,"de148a3e08601c269f621cfff0ead5c0f1dd0c76905a3cc2924466a590962233")
private val timeDirectWindow = CodeWindow(0x2307,58,"4b9bb05ee8dc485e7aea2883043eecd139c497ce8ef68bfef57f1c4900a9f523")
private val wantedDirectWindow = CodeWindow(0x8995,29,"b52c57d8ba4f98d338583dfdc516e686783a7688d790138dab7f67510612d800")
private val washDirectWindow = CodeWindow(0xf787,373,"04005fc24959d3d7d04fd59cc3d3957f048e8dbcdc3bb09eab11376ae8786d4e")
private val pedDirectWindow = CodeWindow(0x1fcef,41,"afd16d28019acb31f5532bb02336e8133fbfd6284c8a1cb5128a7554206fd062")
private val extraDirectWindow = CodeWindow(0x286ae,31,"bd216f886fe198a662ac1f0f28f7e26c6a3e933d6d50c5c6dc2b2de5a56f7601")
private val consumableDirectWindow = CodeWindow(0x886c,16,"dae6ffd23d7217a9c7be99f7a0c912aeb8d7f24a1b4fdbd59ba24a8f48947b38")
private val worldDirectWindow = CodeWindow(0xcdbd,143,"dd241960613b54773b31231122ef3153bd5dd0327282d1382ecab22d1805e19e")
private val trackerDirectWindow = CodeWindow(0xf31a,28,"88ed7980234ace84b11a562fc1ad6d30c246a5d196f3ec0bc2ca42961cfc9a93")
private val boostDirectWindow = CodeWindow(0xe48f,31,"0295ed3f64fe48d6df2007317d20f2c6db8d1e4211ae6f0a68f81cc388c4c28e")
private val deleteDirectWindow = CodeWindow(0x26d8,35,"781f9103ab82e537bff9889f3ab6195aed81d0963ae9ec0817b20ef79e0b7265")
private val outfitDirectWindow = CodeWindow(0x11af,184,"b9acf2716cabe41175907165fd179647822508772fee829fa7e11e93c3da4b8f")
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
        B1DictionaryField.STATE -> value==0 || value==1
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
        B1WardrobeField.VARIANT -> true
        B1WardrobeField.ITEM -> value!=0
    })
    writeB1Word(pipe,identity,field.offset,value,allowed)
}

internal fun sendB1DirectValue(pipe:BytePipe,identity:ForegroundIdentity,spec:B1DirectValue,value:Int,allowed:()->Boolean) {
    require(spec in B1DirectValue.all && spec.accepts(value))
    writeB1Word(pipe,identity,spec.offset,value,allowed)
}
