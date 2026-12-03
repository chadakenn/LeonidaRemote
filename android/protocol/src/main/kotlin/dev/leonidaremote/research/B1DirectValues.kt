package dev.leonidaremote.research

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Exact plain integer/choice descriptors. Controls requiring native callbacks are excluded. */
class B1DirectValue private constructor(val row:Int,val labelRva:Int,internal val offset:Int,
    val kind:Int,val min:Int,val max:Int,val step:Int,internal val consumer:CodeWindow,
    val label:String,val choices:List<String>) {
    fun accepts(value:Int)=value in min..max && (value-min)%step==0
    fun display(value:Int)=if(kind==4) choices.getOrNull(value) ?: value.toString() else value.toString()
    companion object {
        val all:List<B1DirectValue> by lazy {
            DATA.lineSequence().filter { it.isNotBlank() }.map { line ->
                val p=line.split('|')
                B1DirectValue(p[0].toInt(16),p[1].toInt(16),p[2].toInt(16),p[3].toInt(),
                    p[4].toInt(),p[5].toInt(),p[6].toInt(),CodeWindow(p[7].toInt(16),p[8].toInt(),p[9]),p[10],
                    p[11].takeIf { it.isNotBlank() }?.split('~').orEmpty())
            }.toList().also { rows ->
                require(rows.map { it.row }.distinct().size==rows.size && rows.map { it.offset }.distinct().size==rows.size)
                require(rows.all { it.step>0 && it.min<=it.max && (it.kind==3 || it.kind==4 && it.choices.size==it.max+1) })
            }
        }
        fun forDescriptor(row:Int,header:Long,labelRva:Int)=all.singleOrNull { it.row==row && it.kind.toLong()==header && it.labelRva==labelRva }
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
6fae0|77235|d37b0|4|0|11|1|2de2f|6|4c0ec1bb8c2f358ce1ab692983d4ce130d6599816381cb86c4cfa7e81afc5992|Disguise|Bike ramp~Bowling ramp~Shipping container~Giant tyre~Hay bale~Dumpster~Sofa~Piano~Portable toilet~Coffin~Shopping cart~Dinghy"""
    }
}
data class B1DirectValueSnapshot(val identity:ForegroundIdentity,val control:B1DirectValue,val value:Int)

internal fun validB1DirectValueDescriptor(spec:B1DirectValue,bytes:ByteArray):Boolean {
    if(bytes.size!=64) return false
    val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val base=LeonidaBuild.imageBase
    return b.long==spec.kind.toLong() && b.long.toULong()==base+spec.labelRva.toULong() &&
        b.long.toULong()==base+spec.offset.toULong() && b.int==spec.min && b.int==spec.max &&
        b.long==(if(spec.kind==3) spec.step.toLong() else 0L) &&
        (if(spec.kind==3) b.long==0L else b.long.toULong() in base+0x60000uL..base+0x72000uL) &&
        b.long==0L && b.long==0L
}
