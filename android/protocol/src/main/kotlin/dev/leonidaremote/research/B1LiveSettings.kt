package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Extracted from the pinned v0.4b1 menu descriptors and verified consumer instructions.
 * Some settings are runtime-only and are not part of the saved config allowlist.
 * Only documented four-byte values. No arbitrary address or executable action accepted.
 * God Mode retains its separate two-field verification.
 */
enum class B1Setting(val label: String, val category: String, internal val offset: Int,
    internal val row: Int, internal val labelOffset: Int, internal val kind: Int, internal val consumer: CodeWindow) {
    INFINITEHEALTH("Infinite health (ragdoll)", "Player", 0xbfcf0, 0x67be0, 0x7ab0d, 2, CodeWindow(0x721b, 7, "b4b52a1ebda12dc1a11b03a0d65cb143bd3450ec2afc64c784fe807ce600ec7e")),
    NORAGDOLL("No ragdoll", "Player", 0xbfcd4, 0x67c20, 0x79a65, 2, CodeWindow(0x7165, 7, "46fd0a314109d4ce6806ba88558bc450eaf734aa0e9d81b0d5469bca5f6c4341")),
    INFINITEBREATH("Infinite breath", "Player", 0xbfd50, 0x67c60, 0x7ceb6, 2, CodeWindow(0x7e96, 7, "4308398ee0d32dcfe3f9ab576c6ca065382102d05d7c3adc23de743c2fac446a")),
    INFINITESTAMINA("Infinite stamina", "Player", 0xbfcf8, 0x67de0, 0x7b191, 2, CodeWindow(0x74d8, 7, "19c22e78bc732ef409e314f05614d8ff4edd875e5b61e7c1b39228164db8db20")),
    INFINITEFOCUS("Infinite focus", "Player", 0xbfd08, 0x67e20, 0x76711, 2, CodeWindow(0x750b, 7, "621562002ddf0fb44e99187eddc321ebfbbadc7cf29939b09c06ef1d6bb344cc")),
    NEVERWANTED("Never wanted", "Wanted level", 0xbfea4, 0x68ec0, 0x7584b, 2, CodeWindow(0x8db8, 7, "40817e0b7b52d2ee0ee490f2c1c4ad1b943dd500011b39feb32eeb427f1c8108")),
    POLICEIGNOREME("Police ignore me", "Wanted level", 0xbfeb4, 0x68fc0, 0x7536e, 2, CodeWindow(0x8cbe, 7, "d7be4d639228c9178fcc5b65decddacc757aece1904e3b5671335e000f22f676")),
    CRIMESADDNOSTARS("Crimes add no stars", "Wanted level", 0xbfea8, 0x69000, 0x7ab5d, 2, CodeWindow(0x8dc1, 7, "497486012169475860ced27ab3a930b3e4570727703990b0c64631bd5cbc7392")),
    VEHICLEGODMODE("Vehicle God Mode", "Vehicle", 0xc6234, 0x66270, 0x7b70f, 2, CodeWindow(0xf6d2, 7, "94d6095414c7d03abe76086a982e6169094f9802f432d8b0bf943d5fbc1d5123")),
    NOVISUALDAMAGE("No visual damage", "Vehicle", 0xc61d0, 0x662b0, 0x7b14e, 2, CodeWindow(0xe1e5, 7, "84d44cc48e239957743d16a21ee5f5369fcaac81f9bb646813f7e46aba136122")),
    BULLETPROOFTYRES("Bulletproof tyres", "Vehicle", 0xc623c, 0x66330, 0x76115, 2, CodeWindow(0xf7a9, 6, "081b59c5579037961f57467af058607755b437186d77018b04e1ad1039b12341")),
    INFINITEFUEL("Infinite fuel", "Vehicle", 0xd38d4, 0x66370, 0x7a514, 2, CodeWindow(0xfb70, 6, "24a45bf630600d9dde88afc7ad36d9bc6e6413de81d1d94fe7d6bab6151c5958")),
    AUTOFLIP("Auto flip", "Vehicle", 0xc61bc, 0x663b0, 0x7b15f, 2, CodeWindow(0xe126, 7, "64f3a7902fb76f09eb66dfabf5c98b11fccbce9a7740c137aa17fe43ebf6b566")),
    SPEEDOMETER("Speedometer", "Vehicle", 0xd38e0, 0x66730, 0x776d0, 4, CodeWindow(0xfa6d, 7, "fde1e963f15284b1991941554806c7f7368c842959c5fa0822411fb63a59a5ba")),
    SPAWNINSIDE("Spawn inside", "Spawn options", 0x9c0fc, 0x6d590, 0x74d7d, 2, CodeWindow(0x514f, 7, "fee019291a497fbd0ad8a629f95fc08500d489a1e07476e21fd61d3a9ea3aa65")),
    DELETEPREVIOUSSPAWN("Delete previous spawn", "Spawn options", 0x9c0f8, 0x6d5d0, 0x7be06, 2, CodeWindow(0x3069, 7, "586c935a64a58c45f4ee4073d9fd42861679222359261a7c3a2cf45c98814593")),
    RANDOMSTYLE("Random style", "Spawn options", 0xb4aa0, 0x6d610, 0x753e3, 2, CodeWindow(0x517b, 7, "d1d1c3180643b6a5797027d898f68ad7ee56c416c925d681deb58f3ae058dde8")),
    SPAWNCUSTOMIZED("Spawn customized", "Spawn options", 0xb4aa4, 0x6d650, 0x7ac0a, 2, CodeWindow(0x519b, 7, "5b188fc29972b4d5540930ca7b36e6af47ced0f9abc30d3df9ad47f9832699f0")),
    INFINITEAMMO("Infinite ammo", "Weapons", 0xc7458, 0x674e0, 0x7d406, 2, CodeWindow(0x1294f, 6, "5e7c44fd5f0bda1522dd7d10a65cef4bb9162b754e4dafcd11c8217403f39a21")),
    NORELOAD("No reload", "Weapons", 0xc745c, 0x67520, 0x74c7b, 2, CodeWindow(0x12961, 6, "a4f068a0af6c27f0c2a5e371700631b5f173bed980e142a20d990e1c07df4aa9")),
    NOVIGNETTE("No vignette", "Screen effects", 0xc3ed4, 0x6ddd0, 0x7ac34, 2, CodeWindow(0x248a7, 6, "2c8122da36c22daf0b4ffadb121271a69931ade29390c1d908c12f355f4409d4")),
    NODEPTHOFFIELD("No depth of field", "Screen effects", 0xd3960, 0x6de10, 0x753f0, 2, CodeWindow(0x306dd, 7, "5b9b57d272c65377d0e383c9ab7cde9690d9f48ac00bf11c28ef09c8371ec720")),
    NODARKEDGES("No dark edges", "Screen effects", 0xd3964, 0x6de50, 0x75402, 2, CodeWindow(0x306f8, 7, "0faec0a0458b35a0a894a4928e0389aada4be45ebd309f303752af72d74fb50d")),
    NOLENSFLARE("No lens flare", "Screen effects", 0xd3968, 0x6de90, 0x7ac40, 2, CodeWindow(0x30704, 7, "f4c4607cd5e437d27dca9836a886644a9ef2843ba0132eb62ca3abe28442d704")),
    FIRSTPERSON("First person (on foot)", "Player appearance", 0xc2fb4, 0x67ba0, 0x7ce9f, 2, CodeWindow(0xcc33, 7, "5ecf06400d57abddedb52c59c59f71d6fb8120bfd772b6acd14800e51975c26a")),
    LOCKSWEAT("Lock sweat", "Player appearance", 0xbfd0c, 0x67ee0, 0x75d37, 2, CodeWindow(0x75a5, 7, "1846b49ca2c20a4db1bd398d61e87261d1a52b58d8cbd7715f8edf729fc8e6bb")),
    AUTOCLEAN("Auto-clean", "Player appearance", 0xd1250, 0x67fa0, 0x7b1a2, 2, CodeWindow(0x2a92d, 7, "49a790d557bdf1243f3bf355f0148e8a9c9868282632a2b8d345766179efaacc")),
    EVERYONEIGNORES("Everyone ignores you", "Player visibility", 0xbfd54, 0x68020, 0x7907f, 2, CodeWindow(0x7f79, 7, "750f4c19cc507b7ad083beaea799e9a451bef79238fbb8cfc88e64d02224a946")),
    UNDETECTABLE("Undetectable (NPCs and police can't see you)", "Player visibility", 0xc2140, 0x68060, 0x7de5a, 2, CodeWindow(0x1fead, 7, "bf430f1c313c528aeaf0050270f8c2bf43dedc84d16522af4ec37b677817c109")),
    SUPERJUMP("Super jump", "Movement", 0xbfd1c, 0x680e0, 0x77acd, 2, CodeWindow(0x7c90, 7, "d7149d0d7c5ab45fff777ee396b336fefd35a91459cc0cbb5b693177a437618d")),
    SUPERRUN("Super run", "Movement", 0xbfd14, 0x68160, 0x7a96b, 2, CodeWindow(0x7841, 7, "ff74bb8e2466283f47806c30fd934849f9733f45a601aac5a0c67b97e6de082f")),
    INVISIBLE("Invisible", "Player visibility", 0xc2144, 0x681e0, 0x7c741, 2, CodeWindow(0x1feb9, 7, "b85a2337a073607a42edb015b1a7daa8a260bdde6ca73a41e75b9f818ec3d4c4")),
    WALKTHROUGH("Walk through walls", "Movement", 0xc2b30, 0x68320, 0x7ab33, 2, CodeWindow(0x204e9, 7, "2edb1b452abe6c01336063947e034aa33131d89a3057e628fc7187613db93acf")),
    AUTOTELEPORT("Auto teleport to waypoint", "World", 0xd0df8, 0x63f10, 0x78658, 2, CodeWindow(0x1b263, 7, "de1ffc42bc6dae4d8aee0d66c90c3cf186d5173c5cde43aeac9a51b011d78b62")),
    HOLDWEATHER("Hold the picked weather", "World", 0x9c0a4, 0x652f0, 0x746f8, 2, CodeWindow(0x221d, 7, "37cd48857103270848968ab6b56db75883b6c14d111f3e36849125f1de49c78e")),
    NOCONTACT("No contact (pass through cars)", "Vehicle driving", 0xc61d8, 0x662f0, 0x7aab4, 2, CodeWindow(0xe33f, 7, "c1797c9d3d230d63bc605848f56a20b53884b892b1c4d2fd3efb8f41cc456bda")),
    REMOVETRACKER("Remove tracker (no police)", "Vehicle convenience", 0x9ca00, 0x663f0, 0x7b718, 2, CodeWindow(0x43e90, 7, "b66a99fa5ac175598fae2f38c675dcda92202cec579feb1bc3448a424def98b9")),
    LOCKDOORS("Lock doors", "Vehicle convenience", 0xc61b8, 0x66470, 0x7a522, 2, CodeWindow(0xdf21, 7, "4a8bffba7bb90ae2021332bf06b5f14229c441d27e45579f770a92aa1c493696")),
    INFINITENITRO("Infinite nitro", "Vehicle driving", 0xc6208, 0x66530, 0x752ff, 2, CodeWindow(0xe722, 7, "b1d8e9db8ce8abd85d44223aaf1f3df8610e51af0b8099ee39b177fd9880109e")),
    STICKGROUND("Stick to ground", "Vehicle driving", 0xc620c, 0x66670, 0x7868b, 2, CodeWindow(0xe738, 7, "9f6970cf13b3498ff6a99f59095cf7e257d00bd31a46749162aa37f132e4b38e")),
    DRIVEINAIR("Drive in air", "Vehicle driving", 0xc72ac, 0x666b0, 0x74188, 2, CodeWindow(0xe850, 7, "4658875f34ba0410e93af3ad22d7e633e2c77a506036b27ce83b87f8a46f316b")),
    DRIVEONWATER("Drive on water", "Vehicle driving", 0xc72b0, 0x666f0, 0x7c93f, 2, CodeWindow(0xe859, 7, "069bc72dc8abdcf5ccb71b236d72f4c369dc45c73085c60ca3d10672370e364f")),
    INFINITEPARACHUTES("Infinite parachutes", "Weapons", 0xd14bc, 0x67460, 0x77bb0, 2, CodeWindow(0x491be, 7, "f75844a61d1860a9dbfbbcca402da28a56eff593d0a6b779a34fe090119598f5")),
    ANIMATIONLOOP("Loop", "Animations", 0xce92c, 0x69c60, 0x7deb8, 2, CodeWindow(0x19211, 7, "a6e1ddd39fefe7a50356eddb63e6f074e265380048f80f0cfd22c1e63d78c876")),
    ;
    val values: List<String> get() = if (kind == 4) listOf("Off", "km/h", "mph") else listOf("Off", "On")
    fun accepts(value: Int) = value in values.indices
    fun matchesDescriptor(descriptorRva: Int, descriptorKind: Int): Boolean = row == descriptorRva && kind == descriptorKind
}

data class B1SettingsSnapshot(val identity: ForegroundIdentity, val values: Map<B1Setting, Int>)

internal fun validB1Descriptor(setting: B1Setting, bytes: ByteArray): Boolean {
    if (bytes.size != 32) return false
    val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val base = LeonidaBuild.imageBase
    return b.long == setting.kind.toLong() &&
        b.long.toULong() == base + setting.labelOffset.toULong() &&
        b.long.toULong() == base + setting.offset.toULong() &&
        b.int == 0 && b.int == (if (setting.kind == 4) 2 else 0)
}

internal fun sendB1Setting(pipe: BytePipe, identity: ForegroundIdentity, setting: B1Setting, value: Int, allowed: () -> Boolean) {
    require(identity.pid > 0 && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION)
    require(setting.accepts(value))
    fun status() {
        if (ByteBuffer.wrap(pipe.recvExact(4)).order(ByteOrder.LITTLE_ENDIAN).int != DebugCommands.WIRE_SUCCESS)
            throw DiagnosticException("Debugger rejected setting write")
    }
    val packet = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(DebugCommands.MAGIC).putInt(0xBDAA0003.toInt()).putInt(16)
        .putInt(identity.pid).putLong((LeonidaBuild.imageBase + setting.offset.toULong()).toLong()).putInt(4).array()
    if (!allowed()) throw DiagnosticException("Authorization withdrawn")
    pipe.send(packet)
    status()
    if (!allowed()) throw DiagnosticException("Authorization withdrawn before value")
    pipe.send(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
    status()
}
