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
    KEEPWEAPONS("Keep weapons on model change", "Model options", 0xb00a4, 0x643b0, 0x73c27, 2, CodeWindow(0x8ad, 7, "b30a86dcd09f341b47114f632ce7b9e3b785b0572bee8ada836de10d4be6ac7c")),
    ANIMALATTACK("Animal attack (R2)", "Model options", 0x9c8ec, 0x643f0, 0x77650, 2, CodeWindow(0x20ea3, 7, "c4ce4cd8a981c85a360417ed66a3c01bad3f0ae0eac4ec0aa83a8df632a20a8c")),
    NPCESP("NPC ESP", "NPC display", 0xd04b0, 0x64a40, 0x78138, 2, CodeWindow(0x1a34a, 7, "a27459744ccf660439099e398d29647f235c17b14d4fbe42185bafb4c19cdf7d")),
    PEDNAMES("Ped model names", "NPC display", 0xc5620, 0x64ac0, 0x7d83f, 2, CodeWindow(0x27e11, 7, "161ffe51ac5d8083c9320a015753b8836a19c8977b0348e3d9fe9481870a5962")),
    VEHICLENAMES("Vehicle names", "NPC display", 0xc5624, 0x64b00, 0x78679, 2, CodeWindow(0x27e1a, 7, "02d4581a2ce2da44653b80dc3288cfd67c02afc0a1e09be621b3fba9e95168b8")),
    OBJECTHASHES("Object model hashes", "NPC display", 0xc5628, 0x64b40, 0x79fed, 2, CodeWindow(0x27ee2, 7, "9b024dcb1bd16b72e59ab836606ce05e3183d5939bb5a0e2de54acec4ad65a4c")),
    SNAPLINES("Snap lines", "ESP appearance", 0x9ca5c, 0x64bc0, 0x7c909, 2, CodeWindow(0x1a963, 7, "e56b521472c6cf179bc1476a65f90e02a49a572dbc8d9fe428202432e76ee6b6")),
    ESPBOX("Box", "ESP appearance", 0x9ca60, 0x64c00, 0x7d84f, 2, CodeWindow(0x1a9b6, 7, "37a98f43b68f8b59cca5ff799d943c4c0ca3b13fc4150c9fd024779badf6b614")),
    ESPSKELETON("Skeleton", "ESP appearance", 0x9ca68, 0x64c40, 0x75d1b, 2, CodeWindow(0x1aa6e, 7, "dfcbee07f293402968665efa5cc7e3322eddcf428c88da89bf7df0763fd448e5")),
    HEADCIRCLE("Head circle", "ESP appearance", 0x9ca6c, 0x64c80, 0x7767f, 2, CodeWindow(0x1aa77, 7, "05639586e1891fd3881e167b240ea700a022ff996ee330a43843f9c3d057cf3a")),
    ESPANIMALS("Animals too", "ESP filters", 0xd04b4, 0x64e40, 0x73651, 2, CodeWindow(0x1a44a, 7, "fa6f2c42ceb0aa9cbb5a018f3b5d200806703fbdf03b321ba6514b4ddb8ef3ea")),
    ESPDEAD("Dead NPCs too", "ESP filters", 0xd04b8, 0x64e80, 0x757d4, 2, CodeWindow(0x1a463, 7, "8480f8c736218e66322ab1a62f12a27ee6f9997fabf8675187cb717d3924eedd")),
    ESPONSCREEN("Only NPCs on screen", "ESP filters", 0x9ca58, 0x64ec0, 0x7b109, 2, CodeWindow(0x1a93d, 7, "4002eeb34aea4f0bdb5ad647bc118fcef8f1a9ad00d942094f9791372b6e0226")),
    ESPANCHOR("Anchor to the world", "ESP filters", 0x9ca50, 0x64f80, 0x7b11d, 2, CodeWindow(0x1a38d, 7, "79c6be6b0c3cf5a89629d84dfe78094b1a989836dfe438ca28be65aa5f02f5ff")),
    SYNCCLOCK("Sync with console clock", "Time", 0xb3820, 0x65770, 0x770d7, 2, CodeWindow(0x2530, 7, "b57a9af0043d9ebb74f7b42394d63b604981d7a5c5b7382e58e6e85e9700d7d6")),
    FREEZETIME("Freeze time", "Time", 0xb382c, 0x65870, 0x7d3d0, 2, CodeWindow(0x2603, 7, "ea755ac42887e7261deec28956d2214dc5a54b0ad37779dbabe7956aa5b5de43")),
    FLYINGCAR("Flying car (R1 to lift off)", "Vehicle extras", 0xd38dc, 0x665f0, 0x7aadd, 2, CodeWindow(0xfbc2, 7, "c497687cdbadd8936369bacf53da3570378d1242bff75a9d477113932d068c66")),
    OPENDOORS("Open doors", "Vehicle extras", 0xc61ac, 0x669f0, 0x7b169, 2, CodeWindow(0xddda, 7, "feb7c0b60f28dc8968293a58a3730dda1245db580592eec0db173802e7ceedf9")),
    ALARM("Alarm", "Vehicle extras", 0xc61b0, 0x66b30, 0x76bf0, 2, CodeWindow(0xde5f, 7, "f88c94dff7022056fc4d7ff8c2675bb55963066461c229b1861d2b0cb9305f73")),
    RAINBOWPAINT("Rainbow paint", "Vehicle extras", 0xc3ee8, 0x67030, 0x741af, 2, CodeWindow(0xd7c9, 7, "7b5c6357409b874fde1ffb8c0f0b9882822d4c87dfafc7658ed57a47d19ae9f4")),
    ONESHOTKILL("One shot kill", "Weapon effects", 0xc7460, 0x675e0, 0x7bd84, 2, CodeWindow(0x1297a, 7, "83d21862acce9675969de14debc887e0ce5abc1520cc409d35a6acd4d3d1523c")),
    RAPIDFIRE("Rapid fire (hold R2)", "Weapon effects", 0xc7464, 0x67620, 0x76158, 2, CodeWindow(0x12987, 7, "2120358528268d1334688afc653bb1a43fa89908ed8ca874b6e9712a21ff1539")),
    TELEPORTGUN("Teleport gun", "Weapon effects", 0xc7468, 0x67720, 0x7ce81, 2, CodeWindow(0x12994, 7, "3cef01d360d185de0cd7b0fee6c0a8f52452c715b8e066573556ce60eda37260")),
    SHOOTVEHICLES("Shoot vehicles", "Weapon effects", 0xc746c, 0x67760, 0x75810, 2, CodeWindow(0x129a1, 7, "70df0debfd44b88f15f1da8a9fdf07382fe91bd8e3e8cf1e3bfd0439c176247e")),
    GRAVITYGUN("Gravity gun (hold R2)", "Weapon effects", 0xc7474, 0x677a0, 0x76189, 2, CodeWindow(0x134f6, 7, "dfcc582c87600d12f980c256432c32d4b4123e4b020393c65e6ab8d9f57f425a")),
    BLACKHOLE("Black hole", "Weapon effects", 0xc74a8, 0x677e0, 0x7619f, 2, CodeWindow(0x14398, 7, "abfb0a2f51da02e12abacbb549e9e5a53960c723b015139ff483d2558ca4780f")),
    SUPERPUNCH("Super punch", "Melee", 0xc77d0, 0x67860, 0x7366b, 2, CodeWindow(0x13517, 7, "151e0155bceed44a1bae1ceeef7b20b15bd16cbb2e1e09e03493a278a9159793")),
    SHOOTANYWHERE("Shoot anywhere", "Melee", 0xc78d8, 0x67920, 0x7c95f, 2, CodeWindow(0x15150, 7, "310b1f57ddcffda809dbe167400920051551d3d41bb221f6c2ff36fc250418c7")),
    EXPLOSIVEPUNCH("Explosive punch", "Melee", 0xc77d4, 0x67960, 0x7581f, 2, CodeWindow(0x13520, 7, "1664ead807fa7fec540ba62d5250df37e083993607ef5208f4e5d900b39ba47d")),
    MELEEONEHIT("One hit kill (melee)", "Melee", 0xc77d8, 0x679a0, 0x7c96e, 2, CodeWindow(0x15e0d, 7, "5f740df7ebf1fddd271a0741d5730ec781bd73d4fce464a862c8538305f519d6")),
    NOCLIP("No clip (L1/R1 down/up, L3 fast)", "Movement extras", 0xc2b34, 0x682a0, 0x7a028, 2, CodeWindow(0xb67c, 7, "9b15bf881fc4583f5db7d17b31bbad16b57178d3e22e15a08f01cd89c8838483")),
    POSSESS("Hold Square to possess", "Movement extras", 0xc214c, 0x684e0, 0x7de87, 2, CodeWindow(0x2128a, 7, "1d84fa790a4f02f07384262c1da7faab43070363270f098cb950bee0e1b7e630")),
    FREEZEWANTED("Freeze wanted level", "Wanted level", 0xbfeb0, 0x68f00, 0x7bd9b, 2, CodeWindow(0x8e48, 7, "da26936bf442a857948a66e90414cc284178da63f2e8b41ea9f78b004ce28827")),
    FOLLOWME("Follow me", "Bodyguards", 0x9c8fc, 0x6a6b0, 0x7d43b, 2, CodeWindow(0x22922, 7, "be0c93f8b51c49e49988de6b88c3f9ec83d28a26b42eb5a74cdb0716e54f89bd")),
    ATTACKTARGET("Attack my target", "Bodyguards", 0x9c93c, 0x6a6f0, 0x7cf06, 2, CodeWindow(0x220e9, 7, "b17edbbb99d19dcecd5988174f334f8a0b4000ab8b5f353eb3047ded98762dec")),
    LIGHTNINGSTORM("Lightning storm", "World effects", 0xc2fc8, 0x6ad30, 0x7d75a, 2, CodeWindow(0xcdc9, 7, "555fcb25393bad361a261c3c5da526c2508e29297f0d2ba0c16f413cdc03fdf6")),
    CHAOSMODE("Chaos mode", "World effects", 0xc3ef0, 0x6ad70, 0x7a597, 2, CodeWindow(0x24b90, 7, "7c946c19d84a5f82b56ec3282c84f306b83f26ed54c77405506469b787dac64f")),
    ZOMBIEMODE("Zombie mode", "World effects", 0xc3f38, 0x6aef0, 0x74225, 2, CodeWindow(0x24e34, 7, "8cdd9be0253a1e3c6c7612a459f5ce8de29d53d0d778059d2b85876d65891d75")),
    EVERYONEFLEES("Everyone flees", "World effects", 0xc5344, 0x6b130, 0x7a06c, 2, CodeWindow(0x2715a, 7, "d498aa313b1bd0c58f7c0a2bb45128de57c9511c9de16861e45e99ade3d09c95")),
    DISCOLIGHTS("Disco lights", "World effects 2", 0xc54a0, 0x6b3b0, 0x7b22a, 2, CodeWindow(0x27a89, 7, "78ab96f3c50ed10c79c2c885ac9661616c67bdbbd57738e17124c54f07fc8333")),
    NOGRAVITY("No gravity (nearby)", "World effects 2", 0xc5330, 0x6b430, 0x79abe, 2, CodeWindow(0x26c33, 7, "92acf1e33858ac43338a27a2f89d6f67dc8998c8a67298e4d92a990003bada1e")),
    METEORSHOWER("Meteor shower", "World effects 2", 0xc5540, 0x6b470, 0x7b237, 2, CodeWindow(0x274e4, 7, "50c157236fa565d475387317bcc0386d7b221f99c578e420548ef581e2376681")),
    FIREWORKS("Fireworks", "World effects 2", 0xc534c, 0x6b530, 0x73d35, 2, CodeWindow(0x273bf, 7, "e74092c1a66a96aaeb0d4a236b10b60a3b7a828d41c9da5f7f69307f360b187b")),
    MONEYRAIN("Money rain", "World effects 2", 0xc5350, 0x6b570, 0x7b545, 2, CodeWindow(0x2795c, 7, "b13e38e7bbe2d03b85a595499fe544ad79ec99876afcfb47688bdc53e3df5031")),
    DRUNKMODE("Drunk mode", "World effects 2", 0xc5348, 0x6b5b0, 0x77766, 2, CodeWindow(0x2729e, 7, "67acabef26eb8764a2fde1c1d729fb3b5030c5ca9f49d42287ab99151937e61f")),
    SUPERMAN("Superman (R1 up, L1 down, L3 fast)", "Movement extras", 0xd1264, 0x6b710, 0x7d470, 2, CodeWindow(0x29f31, 7, "ab510de7a5601f7481d3deb102846598d7d11776addf7da41cbfcaf6f54da373")),
    FREEZEPOSITION("Freeze position", "Movement extras", 0xd1260, 0x6b750, 0x75883, 2, CodeWindow(0x29e09, 7, "6b4176b6c80ce4516765364476fd5d41f6cc3f969bc8842a5ac4d681d9140f16")),
    BURNMODE("Burn mode (fire-proof)", "Movement extras", 0xd1258, 0x6b850, 0x796c9, 2, CodeWindow(0x29a9d, 7, "efd2dee44fd353fecacd0fe912a01ffeba5e142a36810138b07f3a0d0ca56452")),
    DRIFTMODE("Drift mode (low tyre grip)", "Vehicle extras 2", 0xd13c4, 0x6bc70, 0x7715d, 2, CodeWindow(0x2bbc2, 7, "e26b1fedb23a5e80a492b6977e025257ed6e458e89156a9ccd521a9ab7d25484")),
    HYDRAULICS("Hydraulics (L1 + stick)", "Vehicle extras 2", 0xd13f4, 0x6bd70, 0x77771, 2, CodeWindow(0x2c394, 7, "2bd37271c5f7d31e34c5b66d0a39740162e7fb2906accdf4597d8a96b66571bb")),
    SPIN("Spin", "Vehicle extras 2", 0xd1404, 0x6bef0, 0x78205, 2, CodeWindow(0x2c5ed, 7, "0d42d53851675118d15943b54453a7b9dcdbc1c7fb1a6da25c364302271a880a")),
    FREECAM("Free cam (Square: land there)", "Camera", 0xd1c8c, 0x6c840, 0x7539d, 2, CodeWindow(0x29f65, 7, "b1edab2f30041e9e3f11bff35ed95063d902103e79c34e32a871e00a429d57ff")),
    RAINANIMALS("Raining animals", "Spawn extras", 0xba1fc, 0x6dbd0, 0x7df3b, 2, CodeWindow(0x381d, 7, "424b168535ef929c4b45d7f532fb91ec7be17a762dc69572d2da2eba2393de4b")),
    FREEZEOBJECTS("Freeze spawned objects", "Spawn extras", 0xbdb20, 0x6dc50, 0x7b85b, 2, CodeWindow(0x43bc, 7, "620bbbbba26244e65dba47dcb390d5896627b21109b9c1f3c77f859e3a4c4841")),
    SHOWSPAWNEDMAP("Show spawned on map", "Spawn extras", 0x9c6a0, 0x6dc90, 0x7be1c, 2, CodeWindow(0x339d, 7, "711dd058c13d23b4f0c22afce7c643e0fc29f5d6806052cae3cb1621b350402d")),
    FLASHINVISIBLE("Flash invisibility", "Model options", 0xd128c, 0x6f400, 0x79bd4, 2, CodeWindow(0x2a98e, 7, "a5d698f74ed608a2f25f6f0a55768308eff090effad00f0ee1cb50d64d47271d")),
    KEEPMODEL("Keep model after death", "Model options", 0xd1278, 0x6f540, 0x77ca6, 2, CodeWindow(0x2abf4, 7, "dcc0d95edb7f004b17d3c20cd5ec54846a5dc9d65eb02d2828d55aa33b4c3277")),
    MAGICCARPET("Magic carpet (air + board)", "Movement extras 2", 0xd1270, 0x6f6a0, 0x7ca84, 2, CodeWindow(0x2b62b, 7, "533b3ef9a749404161002bb066605599cc0976062269203fa0f024bc34e6dc7b")),
    JETPACK("Jetpack (Superman keys)", "Movement extras 2", 0xd126c, 0x6f6e0, 0x7a643, 2, CodeWindow(0x29f40, 7, "e7aad08b43ae4025965133cdfed40ce3b0137c43195bd54f0569a9213f065673")),
    PSYCHOKINESIS("Psychokinesis (cars float round me)", "Movement extras 2", 0xd1294, 0x6f760, 0x7d9de, 2, CodeWindow(0x2acb6, 7, "37c39419fa04f7650fa8982d6ac8a889953a2d638404450ec1fa96ed501b6100")),
    SINKWATER("Sink in water (infinite breath)", "Movement extras 2", 0xd1268, 0x6f7e0, 0x7480e, 2, CodeWindow(0x2a527, 7, "137ef415f58e7911fb26e7aac73ec0c0a93149333707fd43b3b212826df1e596")),
    DISGUISECAR("Disguise my car", "Vehicle extras 2", 0xd1d60, 0x6fb60, 0x73767, 2, CodeWindow(0x2ddc7, 7, "2b4694d4d4a87c4db10d2c598601762a3f111a118801a7f506e954f6b379e175")),
    NITRO("Nitro (fire with L3)", "Vehicle extras 3", 0xc6204, 0x664f0, 0x74718, 2, CodeWindow(0xe55f, 6, "df7c53bbad26b6ba4626ae4c32f4b2d590ee462ff5d55834dab9eb795de4c1d9")),
    VEHICLEJUMP("Jump (L3)", "Vehicle extras 3", 0xd38d8, 0x665b0, 0x7904e, 2, CodeWindow(0x31550, 7, "9c17c9f4eacf6463a3d5979914d839af4da81701734debe876bc5d49eb494ad3")),
    MAXPERFORMANCE("Max performance", "Vehicle extras 3", 0xd38e4, 0x667f0, 0x7b733, 2, CodeWindow(0x102b3, 7, "32d4b0d734f4267e994258f53eb7d38343ac534197b8db892718306464f098f0")),
    GUARDINVINCIBLE("Invincible", "Bodyguards", 0x9c8f8, 0x6a670, 0x741ff, 2, CodeWindow(0x21fb1, 6, "0675551bc468d9f5f57b814856ab380e41bf77b002e58daeed6042a7272fcfe8")),
    SEATBELT("Seatbelt", "Vehicle extras 3", 0xd125c, 0x6b810, 0x7bdb4, 2, CodeWindow(0x29cde, 6, "e9a8632ccdbfeab8eeb74cb4eab149591f4580ead2890be9edd377c471b75896")),
    INSTANTSTOP("Instant stop (L2+X)", "Vehicle extras 3", 0xd13fc, 0x6bcf0, 0x73d3f, 2, CodeWindow(0x2bc54, 6, "2f345a6c5d76e96a741694813a89c62c0064cae90aff23ae68b67868648d92b1")),
    COLLISIONBOMB("Collision bomb", "Vehicle extras 3", 0xd13f0, 0x6bdb0, 0x78744, 2, CodeWindow(0x2d960, 6, "8440ae196959743d6fc0b88ad2f446d6b2355cf7df6d92ac8d7bcb27ad60da76")),
    AREAVEHICLES("Vehicles", "Area filters", 0x9c95c, 0x6d010, 0x79b58, 2, CodeWindow(0x24d12, 6, "3d630bf236ad78701f84efcba0aa131cb5ea0358a6cc2495f2fa474edadff350")),
    AREAPEDS("Peds", "Area filters", 0x9c960, 0x6d050, 0x771ee, 2, CodeWindow(0x24d1d, 6, "9d0f53db093a5f947cf27989689da59b8557b38e8d91335ddd6c18c64fa8d091")),
    AREAANIMALS("Animals", "Area filters", 0xc35d0, 0x6d090, 0x777a1, 2, CodeWindow(0x24d2b, 6, "09cb66d5c5c7a5636e09355677bc466d5e63a0213085bd9f3090896569c78531")),
    AREAOBJECTS("Objects", "Area filters", 0xc35d4, 0x6d0d0, 0x73735, 2, CodeWindow(0x24d36, 6, "b78c2be57296af7d4a63d40cae924e4b776520b4bf9e736365059bfe3ff0c090")),
    THINBODY("Thin body (squeeze through gaps)", "Model options", 0xd1284, 0x6f480, 0x7b899, 2, CodeWindow(0x29cf3, 6, "a57a1c87b3da1f9c0aa0f426f28076805dbd6e4bdf6b7eb6330bd959fa5a014b")),
    MUTEPAIN("Mute pain sounds", "Model options", 0xd1280, 0x6f4c0, 0x7428a, 2, CodeWindow(0x29d13, 6, "d16c6ebb99e4296697a47d06e128c562791d4a6b7a6aa4a972b29fd7a1bdeeb0")),
    ROW_65160("EMP mode", "Area filters 2", 0xd16d0, 0x65160, 0x757f3, 2, CodeWindow(0x4c0eb, 7, "60e21061945b4ec8ebfde96dd23e44afd3f67ffb25e158faa792f8656377b488")),
    ROW_66830("All parts (modded)", "Vehicle extras 4", 0xc6108, 0x66830, 0x79a3f, 2, CodeWindow(0x436c5, 7, "7902f6b280b8434bf1c986c6c939dd81af4167ec74f4469b86ce7d8483364e44")),
    ROW_67660("Fire ammo (hit point burns)", "Weapon effects 2", 0xd1480, 0x67660, 0x7616d, 2, CodeWindow(0x4ae91, 7, "aad26d2b9832e726a4c8373d778f5fb7c5b08b495db56e6cfc947d35d40b1af0")),
    ROW_6C5A0("Night vision on aim (L2)", "Weapon effects 2", 0xd1494, 0x6c5a0, 0x7bdcf, 2, CodeWindow(0x493f8, 7, "b7c64cf522216e3541d688f96b5af06da3ff70ec66a1ec1e3725bbca4013908b")),
    ROW_6C5E0("Invisible weapon", "Weapon effects 2", 0xd1498, 0x6c5e0, 0x7d97d, 2, CodeWindow(0x49473, 7, "f6c8fe7cab54560335ebb9f77f4458e63814f1597921b9c7b0caa20998f34fe9")),
    ROW_6C620("Triggerbot (aim)", "Weapon effects 2", 0xd149c, 0x6c620, 0x767e4, 2, CodeWindow(0x49bef, 7, "27a29b3c1f0004416762d404d812ed3de2e92c345ea594a475e07d1174a63993")),
    ROW_6C660("Aim snap", "Weapon effects 2", 0xd14a8, 0x6c660, 0x77791, 2, CodeWindow(0x49cbe, 7, "fd206a6b165e0377a8bb38d11357a82a1886f99d3081754fbf88ef3e43024ae0")),
    ROW_6C6A0("Laser sight (L2)", "Weapon effects 2", 0xd14ac, 0x6c6a0, 0x7b7e1, 2, CodeWindow(0x49eb2, 7, "948c06f4189ceb2f38885b628bf5238036e0b337fef6bc52ab264e321f41ccf6")),
    ROW_6C7A0("Flamethrower (R2)", "Weapon effects 3", 0xd14b4, 0x6c7a0, 0x73d79, 2, CodeWindow(0x4931f, 7, "f69ce6a954352cec55e10c7310352f613d8809dc29a63f51ab3e03b204ad909a")),
    ROW_6C7E0("Firework muzzle", "Weapon effects 3", 0xd14b8, 0x6c7e0, 0x758a2, 2, CodeWindow(0x4af86, 7, "c240f070355df92fbd8504da327dc145861e81d5bdaf8c4c1cd9b10b4ba337dd")),
    ROW_6C880("Top-down cam (up = aim, red line)", "Camera", 0xd1c88, 0x6c880, 0x7d994, 2, CodeWindow(0x4ceb3, 7, "cfc587c56cae8a223992a49b6f0e37e3fa7dadf19fc3283d952a533a504856f7")),
    ROW_6C900("Wardrobe cam (on foot, frozen)", "Camera", 0xd1c84, 0x6c900, 0x79135, 2, CodeWindow(0x4ce3b, 7, "dc86a9d38b1cf50117af46df1efffbffe78037712be59db67c03a74e7f2d250e")),
    ROW_6C940("Orbit cam (360)", "Camera", 0xd1c80, 0x6c940, 0x75da7, 2, CodeWindow(0x4d0cc, 7, "e7c4c4190a3f60e5875899d8235835e93aa3e74d91380de83b3ff4d429c1c4bd")),
    ROW_6D150("Freeze traffic", "Area filters 2", 0xd16c0, 0x6d150, 0x76c7d, 2, CodeWindow(0x4d7c3, 7, "aa10b5707b7183e8fb2a8c542440ff7dc1cf66b6523cb51ef952b967b5132d52")),
    ROW_6D190("Ghost traffic (hidden cars)", "Area filters 2", 0xd16bc, 0x6d190, 0x7abdc, 2, CodeWindow(0x4d7cf, 7, "2451d44e3008cec9ca0f700c929f635c5fb927e439e39385df3914cdfac9b22b")),
    ROW_6D1D0("Open doors (parked cars)", "Area filters 2", 0xd16b8, 0x6d1d0, 0x7df22, 2, CodeWindow(0x4d7de, 7, "9bc3667183f017a1d76e136d66430f54a680fae2a65aab7eb455fbe69cf0d283")),
    ROW_6DED0("Night vision", "Screen effects", 0xd1b7c, 0x6ded0, 0x7b882, 2, CodeWindow(0x49455, 7, "b113166339f3fffc4613426932effe554580029a8b1a61297194b88285fdd352")),
    ROW_6F8C0("Repeat one-shot", "Effects", 0xd1b94, 0x6f8c0, 0x7b8c8, 2, CodeWindow(0x4c7f1, 7, "81b3a90e9e42a1d15ec4b64604882f6f9a062fe79b3602bbf4973c6f0157cc35")),
    FPS60("60 FPS mode", "Performance", 0xbfd18, 0x65bf0, 0x770ef, 2, CodeWindow(0x7990, 7, "e44d5e32d77826006f4cf948d74bfd3fe0434e8884c79ebf4ecb21878d07ab6d")),
    MASSACRE("Massacre", "World effects 3", 0xd16c8, 0x6ae30, 0x78728, 2, CodeWindow(0x4c0fd, 7, "4f8c8a66e03e4458d20cc9c2ae93789e6ee603d5ae8ab18ccabbf0a5c8028f0d")),
    JUMPAROUND("Jump-around", "World effects 3", 0xd16c4, 0x6ae70, 0x7d922, 2, CodeWindow(0x50670, 7, "c0c7483233423ef843afed501a3361e00c97e831e9661746e3565d166c8000bf")),
    GHOSTRIDER("Ghost rider", "Player effects", 0xd1b80, 0x6b950, 0x7cf2d, 2, CodeWindow(0x4c56c, 7, "07b9cf111bc71dab3bbbcf964d1daa7cb60e23e7c19df5be7f07a8e5f6a756bc")),
    HULK("Hulk: god, jump, punch", "Player effects", 0xd1b70, 0x6b9d0, 0x7537f, 2, CodeWindow(0x4c8f6, 6, "15d1e40116d46570b4b7c94620cc5b16db4ee3fa5d1d223ea10612cfc5b713b8")),
    FREEZEVEHICLE("Freeze vehicle", "Vehicle extras 4", 0xd13b4, 0x6bbb0, 0x781ea, 2, CodeWindow(0x2d97d, 6, "6e645125d8d7f90ddc008e6d8bc4acd857091f44ac4d51c065ff931478280458")),
    AIRSTRIKEGUN("Airstrike gun (shoot > 10 m)", "Weapon effects 4", 0xd1488, 0x6c3a0, 0x77c46, 2, CodeWindow(0x491ce, 7, "196bff6466c8994f0b13fa7e824a2c83c144aec2a854a6b0319358fb6b47c8ea")),
    TENFOLDBULLETS("Tenfold bullets", "Weapon effects 4", 0xd14a0, 0x6c3e0, 0x7a08c, 2, CodeWindow(0x4afb5, 7, "d7bc1622df254c1b33cc72e1005a6424c8ecdb86c4aa1ea7d4b00b587a41a1d6")),
    GUIDEDROCKET("Guided rocket", "Weapon effects 4", 0xd14a4, 0x6c420, 0x76237, 2, CodeWindow(0x4985e, 7, "8bbe09589772c7c32f39707e64e90a7102e18c56bdad6f04a5fe0f15b2519b0c")),
    CARFIRE("Car on fire", "Vehicle extras 5", 0xd13bc, 0x6bbf0, 0x781f9, 2, CodeWindow(0x2be31, 26, "f3e4b172df81a220096fb392c7dbb38127b9c817ed0e09b65c397a4c87dd64ad")),
    KEEPENGINE("Keep engine on", "Vehicle extras 5", 0xd13c0, 0x6bc30, 0x75893, 2, CodeWindow(0x2be31, 26, "f3e4b172df81a220096fb392c7dbb38127b9c817ed0e09b65c397a4c87dd64ad")),
    SIREN("Siren", "Vehicle extras 5", 0xd13cc, 0x6bfb0, 0x74d41, 2, CodeWindow(0x2be31, 26, "f3e4b172df81a220096fb392c7dbb38127b9c817ed0e09b65c397a4c87dd64ad")),
    MUTESIREN("Mute siren", "Vehicle extras 5", 0xd13d0, 0x6bff0, 0x767d0, 2, CodeWindow(0x2be31, 26, "f3e4b172df81a220096fb392c7dbb38127b9c817ed0e09b65c397a4c87dd64ad")),
    LUCIASOFTSWAP("Lucia plays as this model", "Model persistence", 0xafd50, 0x64570, 0x79574, 2, CodeWindow(0x1111, 145, "df74315833e863491570e561cd57bd874bc6a3c83a8ace62942c39daadcc3ecc")),
    JASONSOFTSWAP("Jason plays as this model", "Model persistence", 0xafd54, 0x645b0, 0x78bab, 2, CodeWindow(0x1111, 145, "df74315833e863491570e561cd57bd874bc6a3c83a8ace62942c39daadcc3ecc")),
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
