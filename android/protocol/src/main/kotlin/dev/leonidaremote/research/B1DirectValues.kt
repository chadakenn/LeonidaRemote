package dev.leonidaremote.research

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Exact plain integer/choice descriptors. Controls requiring native callbacks are excluded. */
class B1DirectValue private constructor(val row:Int,val labelRva:Int,internal val offset:Int,
    val kind:Int,val min:Int,val max:Int,val step:Int,internal val consumer:CodeWindow,
    val label:String,val choices:List<String>,val header:Long=kind.toLong(),internal val descriptorTag:Long=0L,internal val readyOffset:Int?=null) {
    internal val triggerMailbox: Int? get() = if(kind==4) when((header ushr 16) and 0xff) {
        0x3aL -> 0x9cd54
        0x2aL -> 0xbfc74
        0x2eL -> 0xbfea0
        9L,10L -> 0x9f07c
        else -> null
    } else null
    val trigger: Int? get() = triggerMailbox?.let { if(it==0x9f07c) ((header ushr 16) and 0xff).toInt() else (header ushr 32).toInt() }
    val decimals:Int get() = if(kind==3) ((header ushr 24) and 0xff).toInt() else 0
    fun accepts(value:Int)=value in min..max && (value-min)%step==0
    fun display(value:Int)=if(kind==4) choices.getOrNull(value) ?: value.toString() else java.math.BigDecimal.valueOf(value.toLong(),decimals).toPlainString()
    fun parse(text:String):Int? = runCatching { java.math.BigDecimal(text).movePointRight(decimals).intValueExact() }.getOrNull()?.takeIf { accepts(it) }
    companion object {
        val all:List<B1DirectValue> by lazy {
            DATA.lineSequence().filter { it.isNotBlank() }.map { line ->
                val p=line.split('|')
                B1DirectValue(p[0].toInt(16),p[1].toInt(16),p[2].toInt(16),p[3].toInt(),
                    p[4].toInt(),p[5].toInt(),p[6].toInt(),CodeWindow(p[7].toInt(16),p[8].toInt(),p[9]),p[10],
                    p[11].takeIf { it.isNotBlank() }?.split('~').orEmpty(),p.getOrNull(12)?.toLong(16) ?: p[3].toLong(),p.getOrNull(13)?.toLong(16) ?: 0L,p.getOrNull(14)?.toInt(16))
            }.toList().also { rows ->
                require(rows.map { it.row }.distinct().size==rows.size)
                require(rows.groupBy { it.offset }.all { (offset,group) ->
                    group.size==1 || offset==0x9f090 && group.size==2 && group.all { it.triggerMailbox==0x9f07c } && group.map { it.trigger }.toSet()==setOf(9,10) || offset==0x9c6c0 && group.size==4 &&
                        group.all { it.triggerMailbox==0xbfc74 } && group.map { it.trigger }.toSet()==setOf(1,2,3,4)
                })
                require(rows.all { it.step>0 && it.min<=it.max && (it.kind==3 || it.kind==4 && it.choices.size==it.max+1) })
            }
        }
        fun forDescriptor(row:Int,header:Long,labelRva:Int)=all.singleOrNull { it.row==row && it.header==header && it.labelRva==labelRva }
        private const val DATA="""64f00|757e2|9c974|3|10|500|10|1a377|7|5a1fe7317da4f2921ce5e1b4313dd824e631ee3383451f9cbb8ca328987940c5|Max distance (m)|
65120|79456|c3ed0|4|0|2|1|248a0|7|c0029f71a27c99d914b60860719c9f14dc1060e78786c9fd388fe1454823a0f5|Blackout|Off~City~Everything
65330|7d853|b3800|4|0|6|1|2053|7|ce1696d491cbec05be316dda9c099a3ff64f3aa71ee501022ec43b7e1b29818d|Waves & wind|Game~Calm~Light~Medium~Strong~Storm~Hurricane
65370|7b500|b3804|4|0|9|1|2064|7|a4722ab9344d50180f489c1e62e9dd25141c08093d62d6e679307f187fd75694|Clouds|Game~Cloudless~Clear~Scattered~Thin layer~Thick layer~Hurricane~Mixed~Mixed heavy~Tropical storm
657f0|752fa|b3824|3|0|23|1|2548|6|cab13e59b2f8a457e496502bebc45083098213f4f9bee3eb804926231d9d8989|Hour|
65830|79a30|b3828|3|0|59|1|2558|6|620621e511dba32aa088a56dfe74fedb9320b88d3e14c205aab6a9ee5eb65291|Minute|
65d90|77691|b2788|3|-50|300|1|1922|6|630ecb0459f13a0cd9033d2931fec7145c7d241b16d8d962acec4017aa655bbf|Water level (m)|
65dd0|73c4b|b2bf4|4|0|10|1|1fb2|7|531f81eef50491abe406090280a57e3810bb0de5dbfdd3b0fc40c150cda4062c|Water look|Game~Crystal clear~Muddy brown~Blood red~Tropical turquoise~Deep blue~Murky~Swamp green~Toxic green~Black oil~Milk white
66630|7472d|9cb38|3|50|500|25|12272|7|b67aae09f142b4584d319375bfffa432a0000356a38dee3eb8b6ae9e63ed8e71|Flying top speed|
66870|7816b|d38e8|4|0|10|1|1073b|7|51faee5beec5d7748e56cb2508017886557a66e0bc1ca10db7ebe95a4e249918|Neon underglow|Off~Red~Green~Blue~Pink~Purple~White~Cyan~Yellow~Orange~Rainbow
668b0|77ba9|d38ec|3|-10|10|1|1008b|6|bb3b52c883c466b4ac1e74c1b5cd77a3ab6497069acdf47f6d66b9fc60119eec|Camber|
668f0|7d3f2|d38f0|3|-30|30|1|100cd|6|e7182163ef86aaf17b5a6312adf69a491f5db56b463d8fbd2ea45d1eb78d12d4|Ride height (parts)|
66930|7d887|d38f4|3|-10|30|1|10128|7|509eb412093997e9adeca65a1a8b05e7bb3aaa2408a73457ce8b616dfe985f3f|Track width (cm)|
66970|7a00d|c61d4|3|0|100|10|e319|7|f6530622d52bf0c57585351f18d6e09abc76afb7467d33fbdf712baa04296cd1|Dirt (%)|
669b0|7c94e|c61b4|4|0|2|1|dec1|6|7eb9b73c1ccde4c01359c06547f362d57856de297db314db0f5407c95048299b|Lights|Auto~Off~On
66a30|74195|d3130|3|0|8|1|2f1d2|7|88464046a39c017b3c094c9cd295fa57052c23c21598a190c56e849311cee024|Door (0 = all)|
66bf0|7c32e|9cb3c|3|1|10|1|10993|7|06c333c52a1bc2fd8f820fba5cdaec6cf38a549349b0e88a7a34f3c9126639a8|Garage slot|
66f70|7a52d|9c97c|3|0|140|1|d4b8|6|327a7a60cfb9f987c91d26135babaa1ab1d8a87781f7d40dc98779128816055e|Colour|
66fb0|76148|c6184|4|0|6|1|da8e|6|922b1ba0f316d221b323ea28dd755a6afdba13362b5da36a4fddab40960addba|Finish|Gloss~Metallic~Matte~Satin~Matte metallic~Satin metallic~Chrome
67820|776f0|9ca08|3|1|10|1|145cc|7|62ee180231d469e05efefc3f3175b27532dea56e2da83945017cdcf9ee51114e|Black hole strength|
678a0|7ab01|9ca0c|3|1|10|1|14dec|7|960e6d1104eb5b5b7508c9e07259ee5ffa462df466060d67638dce700e5b33a0|Punch power|
67d20|741c7|9cac4|3|5|100|5|290ca|6|e8e06b83bc979cb1f73232e69174518333fa55826fa32c2dead0a46445858d9e|Health (%)|
67f20|73691|bfd10|3|0|100|10|75d5|6|590cef7d30921b6e5ef2d3e7bffb8b86539df625227b6c2b24b90f59711bed00|Sweat (%)|
68120|7ab27|9c6d0|3|1|10|1|7ca1|7|7872b4c1ca635125dd7e66e3235036b8643f0d899b7ede65d025f3d31b448d91|Jump height|
681a0|7b774|9c6cc|4|0|3|1|7870|7|ba11ab2961793914ae9d189dbbcb8c38af2e99f4925257cb88c6aa9c5218ee7d|Run speed|x2~x3~x4~x5
68220|7d8cb|c24e0|3|0|100|10|1fd6e|7|333979ca7f954db41c163fe923b6e7aa25b9e355f51cbf0b360f2678d97d1695|Invisible alpha (%)|
68260|7aff1|bfd58|4|0|3|1|817b|7|cca98873df69e091cf5453d2d20b1730399b26e61dffcf204981759959240e9d|Slow motion|Off~75%~50%~25%
682e0|75d42|9c954|4|0|4|1|bb9c|7|b3e70f6e1beebddc830b82bc2a5664fcfdbe56c5b81a1297ea3bb0307d52057b|No clip speed|Slow~Normal~Fast~Very fast~Max
683a0|79635|c0140|4|0|3|1|b4ff|7|d29b9d62870ca75646c63f35dd03e7ad6df60e409cb96139f9f07dcb816586e3|Forcefield|Off~Push~Destroy~Push + Destroy
69810|7b79a|9c010|3|1|20|1|4f2|6|cf7b9d1f6eabb0af32cdd6393e18ed1660268c80ce0d03989510fd2b41ae60a6|Slot|
69b60|781ad|c9e10|4|0|4|1|1974e|6|702a6cdc3bdb8c5b412c53841d3288671a7ec29e6826294355c5d2c9029f60ab|Play on|Me~Nearest ped~All nearby peds on foot~My bodyguards~My clones
69ba0|741f4|9ca48|3|5|100|5|1988c|7|eec0c28123826cb2b7d16e2b2fff400e1d6ea0cd5caa7fd7c8852cb57c7f7ff7|Radius (m)|
69ca0|7a058|ce928|4|0|2|1|191f3|7|ccd64c4c91857e1e5e1bb1146436a417740f7264143815c337282a23cf6e3201|Blend (smooth loop)|Off~Smooth~Very smooth
6a530|77c0b|9c8f0|4|0|6|1|21b21|6|cdb5db142bcb2fb4b890c956d2c492297eaf446026bc9cf4d5a09d0a72b2facb|Weapon|None~Girardi ES9~AdB PD-90~Fortune & Son Moreland 850~Duke 556~Kozlov KZ-59~AdB M350
6a570|796bc|9c8f4|3|1|8|1|21cf0|7|20ef5faf88f8c0f20c71d1e355092daf60087e542c8bb666fb1756ab38f07c1a|Count|
6a730|736ec|c2e34|4|0|5|1|22649|6|d718d6584b31ea47f46c6459f028a60732f057e0f741648161910d53fbd6a262|Formation|Loose~Line behind~Single file~V / wedge~Circle around me~Side by side
6a770|7c9ef|9c948|3|1|8|1|2265e|6|c0f407996980ca28fe91cfd92062654f53e8aa8d925f05d2d40feaa98540155a|Spacing (m)|
6adb0|73701|9c96c|3|5|120|5|24bbb|6|d5085bd87b53b37d8a8f0e796c296756ee69fd635e3d2372a5fd22a4062f8177|Chaos every (s)|
6af30|7defb|9c970|3|1|24|1|24efe|7|bd2b306cac55c810886707e4669d59ae34df0fc8c99bfc5792b7571efc08dc8f|Zombies|
6afb0|7d445|9c014|3|5|300|5|4a3b|6|4f67612f882d6525f5f4ad93aef97cdc08fbcdab8ac67b13ce3a2db202b1890e|Nearby radius (m)|
6b790|7d493|d124c|4|0|3|1|2a51e|7|f482f8600a668edd24b576bdce681879848719a4521c046ac0e8ca1bb7425cae|Fast swim|Off~x2~x3~x4
6be30|79af7|d13d8|4|0|5|1|2c1a7|6|a9e4d9833b1dd184305f4884214d005fb785643f163fea6f1a62aeb8b9f592f5|Speed limiter (my car)|Off~30 km/h~50 km/h~80 km/h~120 km/h~160 km/h
6be70|79b0e|d140c|4|0|3|1|2c751|7|4177470ffa8b9b36f347fa81b1574784ff646ad4f50feb852ec5007a7992d2a0|Auto-drive to waypoint (driver)|Off~70 km/h~125 km/h~180 km/h
6c170|7a5a2|d1400|4|0|3|1|2c8fc|6|1fd55582312fe9b466f183ad65c4dbf0f1e3f31e9d4798a98323e750503b14f5|Carry nearest car|Off~Tow behind~On my roof~On the forks
6cfd0|741f4|9c964|3|10|200|10|24d55|7|d1a7229f567a81353ed2725ae5b6f2b3e704e5a0b3e6669f3b9ff0c7bacc8a6a|Radius (m)|
6d2d0|753ce|9f094|4|0|4|1|1efda|7|c250e70b7135448c71908d0073b13169b96c049817fd1ff9c6b0ca66666cfeff|Nearest: type|All~Cars~Bikes~Aircraft~Boats
6d310|75db7|9f098|3|0|500|10|1efe1|7|de5a7f241fea94aeb28c1c5758e0452fe13867a385572fd600f8116de995ef77|Nearest: not closer than (m)|
6d450|7a601|9c00c|3|5|500|5|1ed8b|7|9bc9be0aa85ffc7cb47160158d602c436d089bc6968dba3ddda20cccc34f42ca|Forward distance (m)|
6d4d0|7b836|9c968|3|200|3000|100|24dc7|7|badc71190f5181d5d01230b41228342d3bc13110d34a2ef7edff0ee469694aa2|Teleport up altitude (m)|
6da90|7b84f|9c144|3|1000|1000000|1000|5956|6|569068d5d0bdef0d6c09a5bcae93505388357342205e54262a44bf28726977f2|Cash in bag|
6db50|796fa|bb314|4|0|6|1|59eb|6|a356d5592a115f5e0679a7a8d7154e0689b173f5091d1891aff8523bbb189663|Animal|Dogs~Cats~Birds~Sea life~Reptiles~Farm~Wild
6dcd0|7b872|9ca7c|3|30|120|5|1b3af|6|d903821a9a05b409a7f5b66cedf4b0f7c30e17fbe2570736ff835af67fb870cb|FOV (50 = game)|
6df30|79b89|9c6d4|3|1|10|1|891a|6|848f47e91e76a8399ecae121983a6d306c80e9cc5016bfc4bd3c002d1f40d3b4|Amount|
6df70|7b7fe|bfde0|4|0|2|1|82d5|6|416aebcb9339d6d11aa1b89ff6561cb41af5e957acc6bab338d4f5fa04ff0a4d|Hand|Game picks~Right~Left
6f440|7ca7d|d1288|4|0|2|1|29d32|6|61b1281e525c9a995c80d4aea45e82e23ea29bdd5eef973fce6bf1a0daefe024|Stance|Off~Crouch~Action mode
6f500|7a0d5|d127c|4|0|4|1|2aace|7|b576e531b6f634cd59c05c47bb76aa327f727aebd384930c650a9cfd74dda1eb|Noise (?)|Off~Silent~25 %~50 %~75 %
6f660|79be7|d1274|4|0|2|1|2b736|7|a87ce0d92f48ae7e55a77f1b8dd862aeff12d118116870cbf8c17fc8c83594b2|Walk on|Off~Water~Air (R1 up, L1 down)
6fae0|77235|d37b0|4|0|11|1|2de2f|6|4c0ec1bb8c2f358ce1ab692983d4ce130d6599816381cb86c4cfa7e81afc5992|Disguise|Bike ramp~Bowling ramp~Shipping container~Giant tyre~Hay bale~Dumpster~Sofa~Piano~Portable toilet~Coffin~Shopping cart~Dinghy
64330|7d394|d1298|4|0|3|1|2ad2e|7|63b0f2dd413688a0fa20f6ff5dbce17d0219e7b60e7a09d7b59414108b4a1a08|Random outfit every (saved!)|Off~5 s~10 s~30 s
64d00|7d3bf|d04c0|4|0|8|1|1a981|6|da6a8b0014a4a8e8bc6cd6e5564d31f3208524ece0c49a857cec87e38097cbb1|Snap line colour|White~Red~Green~Blue~Yellow~Pink~Cyan~Orange~Black
64d40|74c24|9ca64|4|0|8|1|1a9c3|6|f7f71911644c741803b81e03b524dd3ed0764153db1c84286d6f4756040e4316|Box colour|White~Red~Green~Blue~Yellow~Pink~Cyan~Orange~Black
64d80|760b3|d04c4|4|0|8|1|1ac63|6|e322c6220a8bc40b9dc2ff13bd9c9b3bf283b4f86099577573e0cbcab68773b2|Skeleton colour|White~Red~Green~Blue~Yellow~Pink~Cyan~Orange~Black
64dc0|770bc|9ca70|3|1|6|1|48766|7|20706bea65f0a457e58abe8e50608604bfebec13ee61625b89dcb3efb307bb4c|Line thickness (px)|
67070|79065|9c984|3|1|10|1|d7f2|7|32870fab263eb340e062df79a8832f543620ac58636d26a5f38b9a607d76d91e|Rainbow speed|
675a0|765eb|c3eec|4|0|28|1|1296d|7|52eec14a16f1f4f617036179787764dee0bafd1066a89c869cfc70236fbacc7a|Explosive bullets|Off~Grenade~Sticky bomb~Molotov~Big fire~Hi-octane~Car~Plane~Petrol pump~Train~Tanker~Truck~Helicopter~Boat~Rocket~Torpedo~Dynamite~Dynamite stack~Lightning~Firework~Gas canister~Lantern~Smoke~Tear gas~Steam~Flame jet~Water jet~Extinguisher~Bird crap
676a0|79073|d1484|4|0|5|1|4b700|7|7be5090736f3915ded17b264c181ae37a5ffad11acd106490253f1368137d05b|Bullet type|Off~Rocket~Grenade~Flare~Stun~Spear
678e0|7d8ad|c7808|4|0|9|1|1353d|6|f6e35d929dc9f5b736486cdfff36ed4e5ab2ab598baef7a40a68e33916f3878d|Shoot peds|Off~Person~Dog~Cat~Pig~Chicken~Alligator~Flamingo~Pelican~Deer
67f60|79617|d1254|4|0|4|1|2a897|6|7d5f0dcc43712964c1eb18e7e8902766b67877e6516c1ad148f4f777f55dbdff|Wet clothes up to (% of body)|Off~25~50~75~100
68420|79640|9c94c|3|10|500|10|41922|7|eee00f7f1644f426f047c277d2d4d4bc5ac8a83b2277b97b24aba43ead3dffbf|Possess radius (m)|
69650|7dea2|9cb40|4|0|1|1|3130d|6|05da6734a04b9957658e4b8ce1d263ff70cc827d0e12560b7be5702c4200df6c|Hotkeys (R3 + button)|On~Off
6aab0|75d6f|d1d68|4|0|3|1|4e256|7|8cf705b55518837d722daec1b036bbc4f8c182e42e9c19759e0dfafb1c822711|Walk me to waypoint|Off~Walk~Run~Wander
6ac70|7def1|c2fc0|4|0|3|1|ccde|6|9574c3c8457d9a1ac664b6e416e631c0c1287a404924bd71278e36efebfafd3e|Ped chaos|Off~Riot~Aggressive~Purge
6adf0|7c398|d16cc|4|0|2|1|4c0f4|7|0950aafb433b01496af9609e481c5dde8c8dc87026cb6fac108b799fa554a6e8|Waypoint blasts|Off~Visible~Invisible
6b670|7cf17|d1b78|4|0|7|1|4ca16|7|e6d9da7bb5d6cdd6fb99d90dbcc871d54038a831940011c119dccc1dc0b35a25|Light aura|Off~White~Red~Blue~Green~Rainbow~Strobe~Police
6b6b0|7c3a8|9cae0|3|1|30|1|4cba3|7|848ab68fd50f7dc68089ac017114720be62021f128dfbc7a7197e54e56d31f75|Aura range m|
6bd30|79ad2|d13f8|4|0|5|1|2bc5a|6|90fbecddf79b9d75f11fc3d1eff58fbbb08c455fec0d3096f4a60fa200368fe7|Car weapons (hold R3, red aim lines)|Off~MG~Grenade~Rocket~Flare~Bombs (aircraft)
6beb0|77194|d1408|4|0|4|1|2bc72|6|d7ac227374804e41e431ca23003899382e53dbea189b3936d990825a97465ebf|R1 stunt (hold R1)|Off~Wheelie~Stoppie~Two wheels L~Two wheels R
6c4a0|73d70|d148c|4|0|13|1|492eb|6|7e20fd10c797e98ae2bd1dc57c736d50735b53a236b4f2d03716733ec5c7b549|Gun mode|Off~Delete~Force~Revive~Repair~Info~Grapple~Paint~Open doors~Duplicate~Objects~Magnet~Tether~Speed (aim)
6c4e0|74244|d14c0|3|0|49|1|4bd98|7|7e29a9968a935a5820f2d2768bed6a0de0cbc5324d00aaae561cd55e68c25585|Objects: prop # (0 random)|
6c560|7cf41|d1490|4|0|2|1|49365|6|78759aeef18da9b52ea2e9c98ec6edc35d383f57fa6e783ed61dce9b96bb9ab5|Slow-mo aim|Off~While aiming~While shooting
6c6e0|75d9a|d14c4|4|0|7|1|4a168|6|d53dc84e46aac89ba1b7ee8666502c463a77dcf3d1fbe1e625121a7837309530|Laser colour|Red~Green~Blue~White~Yellow~Pink~Cyan~Orange
6c760|771a7|d14b0|4|0|11|1|4af35|7|6f8e79c081decf471ee470fd8dc2d19c2769ea52168b18cde2035a48e4a88ecf|Impact FX|Off~Firework~Flashbang~RPG blast~Sparks~Electric~Embers~Blood burst~Glass~Dust~Sand~Water
6c8c0|771b1|9cae8|3|5|200|5|51480|6|1907a6004818de7115db80b133305b709e45d88c5b998cd0390c2aa4122decc5|Top-down height (m)|
6c980|758b2|9caf4|3|2|30|1|51c1c|6|48a5a27a3013f2a09204de77f9b0920561f1ea0bced58f0b71a7a6cedab7c9b3|Orbit distance (m, no collision)|
6c9c0|7624b|9caf0|3|-90|90|5|51c03|7|5e30d824488a93d27f3bd1dfaf58cf4c74b9dc11d8aff1baabcf48c02d08e02b|Orbit speed (deg/s)|
6ca00|74d5d|d1b74|4|0|2|1|4cbcf|7|96fd6fbc3f07e443d06bd1e322acfce7692f13f5d03a3459b73417e13b7f44d6|Camera shake|Off~Hand~Drunk
6cbc0|77c63|d31e4|4|0|4|1|48c7d|7|9973f2583bfd8a116ae4deae7b91e1d0606619a428d532cc8bf11f9684a67d30|One-shot on|Head~Right hand~Left hand~Right foot~Body
6cc00|7625f|d1b88|4|0|15|1|4c4f3|7|1dc5ac8d08d398ae5e8f3bb669a83403e594c1e56fcad4835b93b1e141b66994|Looped body FX|Off~Fire~Lightning~Smoke~Sparks~Flare~Sparkler~Bonfire~Steam~Snow~Fireflies~Butterflies~Bees~Embers~Fountain~Leaves
6cc40|747ac|d1b84|4|0|15|1|4c5dc|6|ec805725aa5834cc4ca44b397443be02445408513a22160a400f8ecd88df3cb7|Car wheel trail|Off~Fire~Lightning~Smoke~Sparks~Flare~Sparkler~Bonfire~Steam~Snow~Fireflies~Butterflies~Bees~Embers~Fountain~Leaves
6cd90|7373d|d31f0|4|0|4|1|48e7d|7|ab5ee5ce5a520de37a8e0fa5abe10dc9eac9214fe4d2fb8cd82d98c67818df8b|Face dict|Lucia mood (26)~Jason mood (29)~Lucia layer (35)~Lucia 1-shot (13)~Jason 1-shot (12)
6cdd0|7cf5b|9cacc|3|1|35|1|48e6e|7|002d9185e01a2bd3cf8ea4028fba78709ae0de34ddfd9ab9c077f12a99b21eca|Face clip #|
6cf50|771de|9cad0|3|0|13|1|49108|7|1f3bac3b8b5da159936282a3eff9b59a81a2f5dbfe88f95636dd7ea178c7ce97|Pain sound type|
6dc10|79701|9c148|3|4|30|2|6dd6|6|16a39e6363a3aa31b6e4c1550f20e7e37be3a4c85825ee0f738905290559adb6|Rain max count|
6f880|7b295|d31e8|4|0|2|1|48df4|7|c1d71889b0ac87856ab59257f3369bebcc920c5c30647b3530cf2cf3e2a0f771|One-shot target|Me~Last aimed~My vehicle
6f940|7df6c|d1b90|4|0|15|1|4c67c|7|e195a00fb68be6b9982ab7d6000612d094facd1437eec1fa2fba6249e75a344d|Looped on last aimed|Off~Fire~Lightning~Smoke~Sparks~Flare~Sparkler~Bonfire~Steam~Snow~Fireflies~Butterflies~Bees~Embers~Fountain~Leaves
6f980|7ca9f|d1b8c|4|0|15|1|4c74b|7|5c443886c6900a08f43dd176d9efc4a5fe829e68c119cd596aad6414edd237b3|Looped on my vehicle|Off~Fire~Lightning~Smoke~Sparks~Flare~Sparkler~Bonfire~Steam~Snow~Fireflies~Butterflies~Bees~Embers~Fountain~Leaves
6f9c0|7482e|d3214|4|0|6|1|4c4d1|6|842fa337d800b7a7d4986004d0449e360234cc3657bad42d3289d385487d0d0b|Loop colour|Natural~Red~Green~Blue~Purple~Gold~Rainbow
6fbf0|75437|d3218|4|0|2|1|29446|7|07c3cda97c25eb9c1130e97ee6186e1f01943af28ec875978e519028b0ecf2fb|Model|Cartel~Armored SWAT~Security
6fc30|796bc|9cad4|3|1|6|1|29121|6|ef4f1f844c65635074b0fe477ba4e84bd381efc0a7d9fed5aea0d9726227b440|Count|
6fc70|77c0b|9cb00|4|0|6|1|2e5fa|7|88ba2885b2f34495ff6ccdbd4cb08c204586d27161f2a1655702dacdefdc0b53|Weapon|None~Girardi ES9~AdB PD-90~Fortune & Son Moreland 850~Duke 556~Kozlov KZ-59~AdB M350
64fc0|74c2f|9ca4c|3|0|30|1|1a385|8|ef2b7d0d24298e96b18e304abe3c9129205eca925bca5e34bc86852fbb52ec67|Lag compensation (frames)||1000003
65e10|7d3dc|b2bf8|3|0|120|5|23f6|6|5e47bb441f6cbe5a58cd0dd06dd36876ccc35c33765e6644e764e0adc9e9c1fa|Wave height||1000003
6ca40|771c5|9cae4|3|1|30|1|4cc6b|8|81bbf007997bf3fb45fbda30951b897a3b1f3c90b03894564bbf38aed0cba7d5|Shake amount||1000003
6cc80|7a5e2|9cac8|3|2|30|1|48c8f|8|15ae21fca859c5314632acc9cf6736ba0e4e128a949300d2c5aaf436ca0d8d19|FX scale||1000003
6f900|73ddd|9cadc|3|2|50|1|4c80a|6|98e41cf6cd12a24e232be40e7dc4de4aba28be9099993b352215eed37e283615|Repeat every s||1000003
6fb20|742ad|9cafc|3|-100|300|10|5217c|7|66c26cd0360a2936cc6e3009264147a80e54bfc36fb323ba4905e38dfae969b2|Height (m)||2000003
66a70|7817a|d312c|4|0|2|1|29875|6|806fa32b4fa7d3cfccacdb7a6cf12a055a45fc5df71b7b449c2c0d94c7ea7eca|Door|Open~Shut~Break off|20a003a0004
66ab0|7ce75|d3134|4|0|3|1|2f02d|6|79e38fca7f8722352a98380c7b23b3989fb4cd9500cfd18008e034e355555812|All windows|Roll down~Roll up~Smash~Remove glass|20d003a0004
6bdf0|77178|d3128|4|0|6|1|28ed8|6|cfe6cb8e64c515cb013606469948078f36c9ef4f40c887060f7cafc554e5492d|Trick (in a car, X runs it)|Kickflip~Backflip~Bunny hop~360 spin~Launch~Front flip~Slingshot|201003a0004
6cb80|771d2|d31e0|4|0|8|1|48c5f|7|a441f4f89f801677abceb23544431f0a9c894b3e9c51a2bb48c107f64dca7b46|One-shot FX|Cash burst~Flashbang~Barrel blast~Blood mist~Sparks~Firework~Feathers~Water blast~Cash debris|501003a0004
6ce90|758d3|d31f4|4|0|10|1|48f04|7|502c0bbad7abf811cfcdf4066df422d7f7da0877df4ce831ccf6769964007766|Scenario|Smoke~Arms crossed~Wait~Phone~Stand~Sit ground~Sit + phone~Lean + phone~Lean wall~Sit ground 2~Lean wall 2|503003a0004
6fa00|76816|d31ec|4|0|15|1|48cc6|7|3e9b8b993aec177fb6510b02e1ea492023e4ef05d0acffdcce57e07f81a51b89|Place looped FX here|Off~Fire~Lightning~Smoke~Sparks~Flare~Sparkler~Bonfire~Steam~Snow~Fireflies~Butterflies~Bees~Embers~Fountain~Leaves|508003a0004
6fcf0|7682b|d3224|4|0|1|1|29405|7|182d439e84a395ce09341f12a921a991135dd2481278a5103a7c0d09a78dc2c3|Vehicle attackers|Car~Heli (?)|80a003a0004
6fd30|7da0d|d321c|4|0|2|1|29557|6|e6ad1a2bbe4b03b4e1797c689e5f040cef2b78ac93b9413a08a2fc5e9c7385d3|Clone of me as|Neutral~Companion~Enemy|803003a0004
6a970|736fd|d3228|4|0|2|1|2961d|7|17e5bb762e8fc6be2ae6f07a45cc5a8fbd8ba6646ff34b8a2dbf5cf06957316f|Pet|German shepherd~Doberman~Border collie|80d003a0004
6a9b0|77c12|d3244|4|0|2|1|4f09d|7|9b6da90a0eacaf331c37e7c76e8c1c50f020663fd758f0107e711955226cd92f|Chauffeur to waypoint|Safe~Fast~Reckless|80e003a0004
6bf70|76c56|d13dc|4|0|3|1|2be31|26|f3e4b172df81a220096fb392c7dbb38127b9c817ed0e09b65c397a4c87dd64ad|Indicators|Off~Hazards~Left~Right
6c030|7ca46|d13c8|4|0|4|1|2be31|26|f3e4b172df81a220096fb392c7dbb38127b9c817ed0e09b65c397a4c87dd64ad|See-through|Off~25 %~50 %~75 %~90 %
6f580|7b8ba|d3124|3|0|1066|1|28d88|7|182aa427fe33607aa764543af7e4acfedfa0d5ff737f6798b1b7df9156677d9e|Damage pack #|
696d0|7c9b4|9cb50|4|0|10|1|31286|50|747a3e181d4788133b9074cdb1e18c2637663ca0838a044b2bac3bbf01da9862|First person hotkey|R3 + Up~R3 + Down~R3 + Left~R3 + Right~R3 + Square~R3 + Triangle~R3 + Circle~R3 + Cross~R3 + L1~R3 + R1~Off
69710|7c9c1|9cb54|4|0|10|1|31286|50|747a3e181d4788133b9074cdb1e18c2637663ca0838a044b2bac3bbf01da9862|Vehicle boost hotkey|R3 + Up~R3 + Down~R3 + Left~R3 + Right~R3 + Square~R3 + Triangle~R3 + Circle~R3 + Cross~R3 + L1~R3 + R1~Off
69750|7476e|9cb58|4|0|10|1|31286|50|747a3e181d4788133b9074cdb1e18c2637663ca0838a044b2bac3bbf01da9862|No clip hotkey|R3 + Up~R3 + Down~R3 + Left~R3 + Right~R3 + Square~R3 + Triangle~R3 + Circle~R3 + Cross~R3 + L1~R3 + R1~Off
69790|7b70f|9cb5c|4|0|10|1|31286|50|747a3e181d4788133b9074cdb1e18c2637663ca0838a044b2bac3bbf01da9862|God mode hotkey|R3 + Up~R3 + Down~R3 + Left~R3 + Right~R3 + Square~R3 + Triangle~R3 + Circle~R3 + Cross~R3 + L1~R3 + R1~Off
697d0|76bb8|9cb60|4|0|10|1|31286|50|747a3e181d4788133b9074cdb1e18c2637663ca0838a044b2bac3bbf01da9862|Teleport to waypoint hotkey|R3 + Up~R3 + Down~R3 + Left~R3 + Right~R3 + Square~R3 + Triangle~R3 + Circle~R3 + Cross~R3 + L1~R3 + R1~Off
68b90|7ab54|9c6c0|4|0|4|1|5cde|64|e045e8ad7091d17e538b64ecd8cadc9c2285e1e8e5f588d835de1900c3a0b9ca|Add cash|$1,000~$10,000~$100,000~$1,000,000~$10,000,000|1002a0004
68bd0|78bf5|9c6c0|4|0|4|1|5cde|64|e045e8ad7091d17e538b64ecd8cadc9c2285e1e8e5f588d835de1900c3a0b9ca|Add bank|$1,000~$10,000~$100,000~$1,000,000~$10,000,000|2002a0004
68c10|7a53b|9c6c0|4|0|4|1|5cde|64|e045e8ad7091d17e538b64ecd8cadc9c2285e1e8e5f588d835de1900c3a0b9ca|Remove cash|$1,000~$10,000~$100,000~$1,000,000~$10,000,000|3002a0004
68c50|78196|9c6c0|4|0|4|1|5cde|64|e045e8ad7091d17e538b64ecd8cadc9c2285e1e8e5f588d835de1900c3a0b9ca|Remove bank|$1,000~$10,000~$100,000~$1,000,000~$10,000,000|4002a0004
68e40|79094|bfeac|4|0|6|1|a3cb|31|8cbb44a8c1c93aaf0ce3bc0c3cc850292f690d07bba26d70216695a5e5de0dcd|Set wanted stars|0~1~2~3~4~5~6|1002e0004|17ce5de0
68f40|74ccb|c0070|4|0|7|1|8e53|27|82a57d9ce1c8d1d3abdf21917e0fa31d95be513e49627003ba9549e110183c7b|Max wanted level|Game~0~1~2~3~4~5~6|4|9dfe54e1
69040|7b788|bfeb8|4|0|5|1|a888|31|c775df25706266bb75be3b533f0d668dad424e22401d2ea1e35c374ef1613900|Police difficulty|Game~Very easy~Easy~Normal~Hard~Very hard|4|ecda47b5
6d290|76c8c|9f090|4|0|1|1|1efd4|40|ab6b3c89bfe2aec6535f046fdcbe6b3e21d293bd1c17bd3a378a986007c2012f|Nearest vehicle|Driver~Passenger|90004|0
6d350|7abf8|9f090|4|0|1|1|1f2fe|32|615ac2164c8c29de0430915e384c0c6a7d85b9cf41e8315f40b7c8259ea594a9|Last used vehicle|Driver~Passenger|a0004|0
686d0|74c98|9c8e0|4|0|3|1|a984|20|9d8dc7474452a70dc7d6992874e028aebb4473b419be345f069db3dcee2d0197|Relationship|Running on Empty~Partners in Crime~Crazy in Love~Hot Together|4|e90e9852|9c8d8
68710|79a8c|9c8e4|3|0|100|5|a98b|13|85a9b86c0f901e38f629da28ce903243184b81cc32600260597550de9c69f8e8|Relationship points||3|ec9e71f|9c8dc
68790|77114|c0130|4|0|3|1|b2c2|144|8510fd62a7afbc1dec574b23bc909930c79c09747d7b5495c1d4e5d5bcef2c4e|Jason criminal profile|Psychopathic~Ruthless~Hardened~Professional|4|456b5865|9c8a0
68990|77114|c0134|4|0|3|1|b2c2|144|8510fd62a7afbc1dec574b23bc909930c79c09747d7b5495c1d4e5d5bcef2c4e|Lucia criminal profile|Psychopathic~Ruthless~Hardened~Professional|4|456b5865|9c8a4
68810|7b1ad|c0100|3|0|100|10|b416|33|ed8edf80302d01b3e444bf5dd6b276199ad7d3f116619eaa83549c363a33c6b9|Jason max health||3|4f4d22fa|9c8b0
68850|74ca5|c0104|3|0|100|10|b416|33|ed8edf80302d01b3e444bf5dd6b276199ad7d3f116619eaa83549c363a33c6b9|Jason max stamina||3|34b3d19c|9c8b4
68890|74cb1|c0108|3|0|100|10|b416|33|ed8edf80302d01b3e444bf5dd6b276199ad7d3f116619eaa83549c363a33c6b9|Jason max melee stamina||3|34b3d19c|9c8b8
688d0|761aa|c010c|3|0|100|10|b416|33|ed8edf80302d01b3e444bf5dd6b276199ad7d3f116619eaa83549c363a33c6b9|Jason max focus||3|9705a34b|9c8bc
68a10|7b1ad|c0110|3|0|100|10|b416|33|ed8edf80302d01b3e444bf5dd6b276199ad7d3f116619eaa83549c363a33c6b9|Lucia max health||3|4f4d22fa|9c8c0
68a50|74ca5|c0114|3|0|100|10|b416|33|ed8edf80302d01b3e444bf5dd6b276199ad7d3f116619eaa83549c363a33c6b9|Lucia max stamina||3|34b3d19c|9c8c4
68a90|74cb1|c0118|3|0|100|10|b416|33|ed8edf80302d01b3e444bf5dd6b276199ad7d3f116619eaa83549c363a33c6b9|Lucia max melee stamina||3|34b3d19c|9c8c8
68ad0|761aa|c011c|3|0|100|10|b416|33|ed8edf80302d01b3e444bf5dd6b276199ad7d3f116619eaa83549c363a33c6b9|Lucia max focus||3|9705a34b|9c8cc"""
    }
}
data class B1DirectValueSnapshot(val identity:ForegroundIdentity,val control:B1DirectValue,val value:Int,val receipt:B1DirectReceipt?=null)

internal fun validB1DirectValueDescriptor(spec:B1DirectValue,bytes:ByteArray):Boolean {
    if(bytes.size!=64) return false
    val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val base=LeonidaBuild.imageBase
    return b.long==spec.header && b.long.toULong()==base+spec.labelRva.toULong() &&
        b.long.toULong()==base+spec.offset.toULong() && b.int==spec.min && b.int==spec.max &&
        b.long==(if(spec.kind==3) spec.step.toLong() else 0L) &&
        (if(spec.kind==3) b.long==0L else b.long.toULong() in base+0x60000uL..base+0x72000uL) &&
        b.long==0L && b.long==spec.descriptorTag
}
