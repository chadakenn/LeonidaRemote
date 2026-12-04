package dev.leonidaremote.compatibility

import dev.leonidaremote.loader.sha256Hex
import dev.leonidaremote.research.LeonidaBuild
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CodingErrorAction

data class OriginalMenuControl(val page: Int, val index: Int, val label: String, val kind: Int, val target: Int?)
data class OriginalMenuPage(val id: Int, val title: String, val controls: List<OriginalMenuControl>, val generatedCount: Int?)

/** Display descriptors from the verified user's menu. Descriptors never become executable commands. */
object V05OriginalMenu {
    private const val START = 0x8ebe0
    private const val SIZE = 0xa1098
    private const val TABLE = 0x619f0
    private const val PAGES = 225
    fun read(release: VerifiedRelease): List<OriginalMenuPage> {
        require(release.profile.loaderSha256 == LeonidaBuild.V05_LOADER_SHA256 && release.profile.reviewed)
        require(CapabilityRegistry(release.profile).canBrowse("catalog.controls"))
        val out = java.io.ByteArrayOutputStream(release.profile.loaderSize)
        release.copyLoaderTo(out)
        val menu = out.toByteArray().copyOfRange(START, START+SIZE)
        require(sha256Hex(menu) == LeonidaBuild.V05_MENU_SHA256)
        return parse(menu)
    }

    internal fun parse(menu: ByteArray): List<OriginalMenuPage> {
        val b = ByteBuffer.wrap(menu).order(ByteOrder.LITTLE_ENDIAN)
        require(menu.size >= 64 && menu.take(6) == listOf<Byte>(0x7f,69,76,70,2,1))
        val shoff = b.getLong(40); val stride = b.getShort(58).toInt() and 65535
        val count = b.getShort(60).toInt() and 65535; val nameIndex = b.getShort(62).toInt() and 65535
        require(shoff in 64..menu.size.toLong() && stride == 64 && count in 1..128 && nameIndex in 0 until count &&
            shoff+count.toLong()*stride <= menu.size)
        data class Section(val name: Int, val address: Int, val offset: Int, val size: Int)
        val sections = List(count) { index ->
            val at = shoff.toInt()+index*stride
            val address=b.getLong(at+16);val offset=b.getLong(at+24);val size=b.getLong(at+32)
            require(address in 0..Int.MAX_VALUE.toLong() && offset in 0..menu.size.toLong() && size in 0..Int.MAX_VALUE.toLong())
            // NOBITS has a memory size but no file bytes.
            require(b.getInt(at+4) == 8 || offset+size <= menu.size)
            Section(b.getInt(at),address.toInt(),offset.toInt(),size.toInt())
        }
        fun string(start: Int,end: Int): String {
            require(start in 0 until end && end <= menu.size)
            val stop=(start until end).firstOrNull { menu[it] == 0.toByte() } ?: error("Unterminated menu label")
            return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(menu,start,stop-start)).toString().also { require(it.none { c -> c.isISOControl() }) }
        }
        val names=sections[nameIndex]
        fun section(name:String)=sections.single { string(names.offset+it.name,names.offset+names.size)==name }
        val descriptors=section(".data.rel.ro");val labels=section(".rodata");val relocation=section(".relr.dyn")
        require(descriptors.offset-descriptors.address == 0x1000 && labels.offset-labels.address == 0x1000)
        require(TABLE >= descriptors.address && TABLE.toLong()+PAGES*16 <= descriptors.address.toLong()+descriptors.size)
        val relocations=hashSetOf<Int>();var next=0
        require(relocation.size % 8 == 0)
        for(at in relocation.offset until relocation.offset+relocation.size step 8) {
            val word=b.getLong(at)
            if(word and 1L == 0L) { require(word in 0..Int.MAX_VALUE.toLong());next=word.toInt();relocations.add(next);next+=8 }
            else { repeat(63) { if(word ushr(it+1) and 1L != 0L)relocations.add(next+it*8) };next+=63*8 }
        }
        val pages=List(PAGES) { id ->
            val table=TABLE+id*16;val pointer=b.getLong(table+0x1000);val n=b.getLong(table+0x1008)
            require(n in 0..2000)
            if(pointer==0L) OriginalMenuPage(id,"Page $id",emptyList(),n.toInt()) else {
                require(table in relocations && n>0 && pointer >= descriptors.address && pointer+n*64 <= descriptors.address.toLong()+descriptors.size)
                val rows=List(n.toInt()) { index ->
                    val address=pointer.toInt()+index*64;val header=b.getLong(address+0x1000);val label=b.getLong(address+0x1008)
                    val kind=(header and 255).toInt()
                    require(kind in 0..6 && address+8 in relocations && label >= labels.address && label < labels.address.toLong()+labels.size)
                    val text=string(label.toInt()+0x1000,minOf(label.toInt()+0x1100,labels.offset+labels.size))
                    require(text.isNotBlank())
                    val target=if(kind==1)(header ushr 8 and 255).toInt().also { require(it in 0 until PAGES) } else null
                    OriginalMenuControl(id,index,text,kind,target)
                }
                OriginalMenuPage(id,"Page $id",rows,null)
            }
        }
        val titles=mutableMapOf(0 to "Main menu");val queue=java.util.ArrayDeque<Int>();queue.add(0)
        while(queue.isNotEmpty()) pages[queue.removeFirst()].controls.forEach { row ->
            val target=row.target
            if(target!=null && target !in titles) { titles[target]=row.label;queue.add(target) }
        }
        return pages.map { it.copy(title=titles[it.id] ?: it.title) }
    }

    fun featurePages(pages: List<OriginalMenuPage>, feature: String): List<OriginalMenuPage> {
        val roots = when(feature) {
            "weapons" -> pages.filter { it.title.contains("Weapon Editor",true) }.map { it.id }
            "paired" -> pages.filter { it.title.contains("Paired",true) }.map { it.id }
            "patches" -> pages.filter { it.title.contains("VI-Patches",true) }.map { it.id }
            else -> emptyList()
        }
        val included=hashSetOf<Int>();val queue=java.util.ArrayDeque<Int>();queue.addAll(roots)
        while(queue.isNotEmpty()) {
            val id=queue.removeFirst()
            if(included.add(id)) pages[id].controls.mapNotNull { it.target }.forEach(queue::add)
        }
        return pages.filter { it.id in included }
    }
}
