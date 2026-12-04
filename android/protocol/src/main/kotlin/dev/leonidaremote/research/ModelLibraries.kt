package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class VehicleClass(val name: String, val count: Int, val names: List<String>, val targets: List<B1StudioTarget> = emptyList())
data class ModelLibraries(val characters: List<String>, val vehicles: List<VehicleClass>, val characterTargets: List<B1StudioTarget> = emptyList())

/** Display only. Verify the pinned release before interpreting its resource tables. */
fun importModelLibraries(stream: InputStream): ModelLibraries {
    val (data, layout) = DisplayProfiles.read(stream)
    require(SupportedRelease.acceptsHash(layout.hash)) { "Only v0.4b1 is supported" }
    val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    fun stringAt(start: Int, limit: Int): String {
        require(start in 0 until limit && limit <= data.size)
        var end = start
        while (end < limit && data[end] != 0.toByte()) end++
        require(end < limit && end > start) { "Invalid resource label" }
        return String(data, start, end - start, Charsets.UTF_8)
    }
    val dt = 0x73ff30
    val size = 0x95a00
    require(String(data, dt, 4, Charsets.US_ASCII) == "LDT1" && b.getInt(dt+4) == size &&
        b.getInt(dt+12) == 512 && b.getInt(dt+16) == 9)
    val first = b.getInt(dt + 20 + 4*8)
    val pages = b.getInt(dt + 24 + 4*8)
    require(first > 0 && pages > 0 && first + pages <= size / 512)
    val names = mutableListOf<String>()
    for (i in first until first + pages) {
        val start = dt + i*512
        val end = start + 512
        val count = b.getShort(start).toInt() and 65535
        var p = start + 2
        repeat(count) {
            p += 4
            names.add(stringAt(p, end))
            while (p < end && data[p] != 0.toByte()) p++
            p++
        }
        require((p until end).all { data[it] == 0.toByte() })
    }
    require(names.size == 1664)
    val menu = 0x40ee0
    val text = menu + 0x8dce0
    fun textAt(offset: Int): String {
        require(offset in 1 until 786)
        return stringAt(text + offset, text + 786)
    }
    var characterCursor = 0
    val characterTargets = (0 until 17).flatMap { category ->
        val at = menu + 0x8d690 + category*12
        val first = b.getShort(at+4).toInt() and 65535
        val count = b.getShort(at+6).toInt() and 65535
        val offset = b.getShort(menu + 0x99ca0 + category*2).toInt() and 65535
        val categoryName = stringAt(menu + 0x99590 + offset, menu + 0x99ca0).replace("&amp;", "&")
        require(first == characterCursor && count > 0 && first + count <= names.size)
        characterCursor += count
        (first until first+count).map { ordinal ->
            B1StudioTarget(B1StudioKind.CHARACTER, category, ordinal-first, ordinal, names[ordinal], categoryName)
        }
    }
    require(characterCursor == names.size)
    var cursor = 0
    val vehicles = (0 until 24).map { i ->
        val at = menu + 0x8cbb0 + i*12
        val start = b.getShort(at).toInt() and 65535
        val count = b.getShort(at+2).toInt() and 65535
        require(start == cursor && count > 0 && start + count <= 327)
        cursor += count
        val categoryName = textAt(b.getInt(at+4))
        val targets = (start until start+count).map { j ->
            val offset = b.getShort(menu + 0x89fe0 + j*16+14).toInt() and 65535
            val hash = b.getInt(menu + 0x89fe0 + j*16 + 8)
            val name = if (offset == 0) B1VehicleModelKeys.label(hash) else textAt(offset)
            B1StudioTarget(B1StudioKind.VEHICLE, i, j-start, j, name, categoryName, if (offset == 0) hash else null)
        }
        VehicleClass(categoryName, count, targets.filter { it.modelHash == null }.map { it.name }, targets)
    }
    require(cursor == 327)
    val unnamedHashes=vehicles.flatMap { it.targets }.mapNotNull { it.modelHash }
    require(unnamedHashes.size==286 && unnamedHashes.toSet()==B1VehicleModelKeys.keys.keys) {
        "Vehicle identifier coverage does not match the pinned original resource"
    }
    return ModelLibraries(names.toList(), vehicles, characterTargets)
}

/** Keys recovered by matching ASCII tokens and underscore-delimited resource-name components from the exact original loader against its vehicle model hashes.
 * These are model identifiers, not verified localized vehicle display names. */
internal object B1VehicleModelKeys {
    internal fun hash(key:String):Int {
        var h=0
        for(c in key.lowercase(java.util.Locale.ROOT)) {
            h+=c.code
            h+=h shl 10
            h=h xor (h ushr 6)
        }
        h+=h shl 3
        h=h xor (h ushr 11)
        h+=h shl 15
        return h
    }
    internal val embeddedKeys:Map<Int,String> = "carbonrs flatdeck declasse500 duster2 coquette bandito trotter verus polmav vigero3 cliffhanger yougaxl squalo blast traincar2 cruiser jubilee crusher apc packer pontoon tankercar hustler fortune fcr freightgrain bombora contender rhino sanchez buzzard biff airgator arcturus schutzen mule mesa duster reclaimer train youga2 freight dinghy moocher jet bmx comet7 caddy ambulance hemming tulip forklift picador hauler brigade airtug telehandler crane shasa walton mambagt seaenchantress stockade clarion calder bulldozer taco vitello benson carbonizzare speeder700gt dump manana coach spreader shuttle boxville mallard nepa wastelander volatus mammatus rubble double maverick valkyrie raiden schafter3 torlan vivanite shifter nimbus lazer rebel riot zion2 wheelchair tao marquis seashark yakuruna dodo ganado ripley landstalker2 asterope2 seasparrow emperor sandking_4dr zombieb caddy2 dominatorclassic sedna kayak allander hellion swift minivan buffalo coastguard rhode journey sentinelclassic2 cargobob aleutian bogan devanity dorado neon primo rancher speedo woodland vstr hermes manchez furia montagnexl ruiner cavalcade3 penumbra montagne coquette2 bison yosemite1500 blista2 shamal vamos dubsta cypher granger animus tempesta yosemite futo deviant banshee sprayer tribike elegy gauntlet4 dominator gauntlet5 tiptruck crawler slamvan stanierg2 dominator9 coquette4 vectre infernus2 toros jugular rumpo cheetah2 kamacho sovereign107 willard growler scorcher blazer4 patriot3 chino phoenix enduro intruder riata sultan astron thrax italirsx drafter impaler5 tailgater2 esskey parkland marshall impaler6 seacab ragno windsor2 emerus outlaw buccaneer dominator7 tulip2 burrito feroci paragon zorrusso fr36 avarus baller8".split(' ').associateBy(::hash).also { require(it.size==213) }
    // Public candidate names, matched individually against all 73 remaining distinct
    // hashes in the exact v0.4b1 loader. No vehicle records or assets imported.
    // Source: https://gta6-vehicles.skbv.online/settings.php.txt
    internal val externalKeys:Map<Int,String> = "stanier55 golfcarthotrod lasso penumbraff sugoi sungrazer buffalo6 chavosxs cometretro dominatorbuggy greta grouse meritlx wymankitcar lowline pmp700 schafters stallion stanier akane baller2 granger3600lx gresleyxt reblagts xls bison4 bison3800 bison900 bobcatxl caracara4x4 montagnepu reclaimerclassic riataclassic sandkingxt guardiantx2 bfinjection4 spritz alvinov1 eboost lectro nightblade2 nimbe pulsebike sfb1000 aphid erode lombike blade500 azure cretacean dibnah inflatableflamingo skivvy crake dzy200 dzy80 jet2 firetruk2 ridgway iota mb210 phantom3 airbus bus2 bison1800 tractor2 voyager towtruck baletrailer quadtrailer airmule freightcar metromule".split(' ').associateBy(::hash).also {
        require(it.size==73 && it.keys.none { key -> key in embeddedKeys })
    }
    internal val keys:Map<Int,String> = embeddedKeys+externalKeys
    fun label(hash:Int):String=embeddedKeys[hash]?.let { "$it (model)" }
        ?: externalKeys[hash]?.let { "$it (catalog model)" }
        ?: "Model 0x%08X".format(hash)
}
