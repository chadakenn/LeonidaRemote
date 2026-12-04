package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/** The original favorite-object table, not the runtime-generated all-object database. */
class B1FavoriteObject internal constructor(val index:Int,val model:Int,val variant:Int,val label:String)

object B1ObjectLibrary {
    internal const val COUNT=49
    internal const val TABLE=0x8c310
    internal const val LABELS=0x8c090
    internal const val TABLE_SHA="63cd6199d72f8f7901d0824bc407b6b35af492c513ff83ef891c7de90146880d"
    internal const val LABELS_SHA="edaae9297af3973e1625f9286e291d23dfe8c81fe07a1f2350c02945247b457e"
    private fun sha(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun importElf(stream:InputStream):List<B1FavoriteObject> {
        val (bytes,layout)=DisplayProfiles.read(stream)
        require(layout.hash==LeonidaBuild.V04B1_LOADER_SHA256) {"Expected original v0.4b1 loader"}
        val base=0x40ee0+0x1000
        return parse(bytes.copyOfRange(base+TABLE,base+TABLE+COUNT*16),bytes.copyOfRange(base+LABELS,base+LABELS+583))
    }

    internal fun parse(rows:ByteArray,labels:ByteArray):List<B1FavoriteObject> {
        require(rows.size==COUNT*16 && labels.size==583)
        require(sha(rows)==TABLE_SHA && sha(labels)==LABELS_SHA)
        val b=ByteBuffer.wrap(rows).order(ByteOrder.LITTLE_ENDIAN)
        return List(COUNT) { i ->
            val p=i*16
            val start=b.getShort(p+8).toInt() and 0xffff
            require(start in labels.indices)
            val end=(start until labels.size).firstOrNull { labels[it]==0.toByte() } ?: error("Unterminated object label")
            val label=String(labels,start,end-start,Charsets.UTF_8)
            require(label.isNotBlank())
            B1FavoriteObject(i,b.getInt(p),b.getInt(p+4),label)
        }
    }
    internal fun matches(target:B1FavoriteObject,rows:ByteArray,labels:ByteArray):Boolean {
        if(target.index !in 0 until COUNT) return false
        val entry=runCatching { parse(rows,labels)[target.index] }.getOrNull() ?: return false
        return entry.model==target.model && entry.variant==target.variant && entry.label==target.label
    }
}
