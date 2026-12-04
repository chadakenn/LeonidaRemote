package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class B1CatalogObject internal constructor(val category:Int,val index:Int,val label:String,
    internal val group:ByteArray,internal val record:ByteArray) {
    internal fun valid():Boolean=category in 0..102 && group.size==32 && record.size==48 &&
        index in 0 until ByteBuffer.wrap(group).order(ByteOrder.LITTLE_ENDIAN).getInt(4) &&
        index in 0..802 && record.take(8).any{it!=0.toByte()}
}
data class B1ObjectCategory(val index:Int,val label:String,val entries:List<B1CatalogObject>)
object B1ObjectCatalog {
    internal const val SIZE=647136
    internal const val COUNT=13412
    internal const val GROUPS=103
    fun importElf(stream:InputStream):List<B1ObjectCategory> {
        val (bytes,layout)=DisplayProfiles.read(stream)
        require(layout.hash==LeonidaBuild.V04B1_LOADER_SHA256)
        return parse(bytes.copyOfRange(0x7d5930,0x7d5930+SIZE))
    }
    internal fun parse(bytes:ByteArray):List<B1ObjectCategory> {
        require(bytes.size==SIZE)
        require(MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}==
            "7124b53233126a005fb1f18cb0267f48a8a84dcf1cfac6e47e6de6b4bdb8552d")
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(b.getInt(0)==0x3150534c && b.getInt(4)==1 && b.getInt(8)==SIZE &&
            b.getInt(16)==GROUPS && b.getInt(20)==64 && b.getInt(24)==COUNT &&
            b.getInt(28)==3360 && b.getInt(32)==48)
        fun label(raw:ByteArray,offset:Int):String {
            val end=(offset until raw.size).firstOrNull{raw[it]==0.toByte()}?:raw.size
            return String(raw,offset,end-offset,Charsets.UTF_8).also{require(it.isNotBlank() && it.none{c->c.isISOControl() || c=='\uFFFD'})}
        }
        var cursor=0
        val groups=List(GROUPS){cat->
            val offset=64+cat*32
            val group=bytes.copyOfRange(offset,offset+32)
            val first=b.getInt(offset);val count=b.getInt(offset+4)
            require(first==cursor && count in 1..803 && first+count<=COUNT)
            cursor+=count
            B1ObjectCategory(cat,label(group,8),List(count){index->
                val p=3360+(first+index)*48
                val record=bytes.copyOfRange(p,p+48)
                B1CatalogObject(cat,index,label(record,8),group,record).also{require(it.valid())}
            })
        }
        require(cursor==COUNT)
        return groups
    }
}
internal enum class B1ObjectField(val offset:Int) {
    PAGE(0x9f004),STATUS(0xba6e4),CATEGORY(0xba6f4),CACHE_CATEGORY(0x9c13c),CURSOR(0x9c140)
}
