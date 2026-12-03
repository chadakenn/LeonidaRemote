package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class B1LocationKind(val label:String,internal val section:Int,internal val firstPage:Int,internal val pageCount:Int,val count:Int,internal val command:Int) {
    PLACE("Places",2,732,156,1563,13),
    SECRET("Secrets",3,888,77,566,14)
}

/** Exact original location record, imported from the user's pinned loader. */
class B1Location internal constructor(val kind:B1LocationKind,val ordinal:Int,val label:String,val detail:String,
    internal val x:Int,internal val y:Int,internal val z:Int,internal val heading:Int) {
    internal fun valid():Boolean = ordinal in 0 until kind.count &&
        Float.fromBits(x).let { it.isFinite() && it in -10000f..10000f } &&
        Float.fromBits(y).let { it.isFinite() && it in -10000f..10000f } &&
        Float.fromBits(z).let { it.isFinite() && it in -100000f..1000f } &&
        Float.fromBits(heading).let { it.isFinite() && (it==1e9f || it in -7f..7f) }
}

object B1LocationLibrary {
    fun importElf(stream:InputStream):List<B1Location> {
        val (bytes,layout)=DisplayProfiles.read(stream)
        require(layout.hash==LeonidaBuild.V04B1_LOADER_SHA256) {"Expected original v0.4b1 loader"}
        return parse(bytes)
    }
    internal fun parse(bytes:ByteArray):List<B1Location> {
        val start=0x73ff30
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(b.getInt(start)==0x3154444c && b.getInt(start+4)==0x95a00 &&
            b.getInt(start+12)==512 && b.getInt(start+16)==9)
        return B1LocationKind.values().flatMap { kind ->
            require(b.getInt(start+20+kind.section*8)==kind.firstPage &&
                b.getInt(start+24+kind.section*8)==kind.pageCount)
            val records=ArrayList<B1Location>(kind.count)
            for(i in kind.firstPage until kind.firstPage+kind.pageCount) {
                var p=start+i*512
                val end=p+512
                val count=b.getShort(p).toInt() and 65535
                p+=2
                fun readString():String {
                    val stop=(p until end).firstOrNull { bytes[it]==0.toByte() } ?: error("Unterminated location label")
                    val label=String(bytes,p,stop-p,Charsets.UTF_8)
                    p=stop+1
                    return label
                }
                repeat(count) {
                    require(p+24<end)
                    val x=b.getInt(p);val y=b.getInt(p+4);val z=b.getInt(p+8);val heading=b.getInt(p+12)
                    p+=24
                    val label=readString()
                    val detail=readString()
                    val entry=B1Location(kind,records.size,label,detail,x,y,z,heading)
                    require(label.isNotBlank() && entry.valid())
                    records.add(entry)
                }
                require((p until end).all { bytes[it]==0.toByte() })
            }
            require(records.size==kind.count)
            records
        }
    }
}

internal enum class B1LocationField(val offset:Int) { X(0x9f0a8),Y(0x9f0ac),Z(0x9f0b0),HEADING(0x9f0b4),ORDINAL(0x9f09c) }
internal fun B1Location.word(field:B1LocationField):Int=when(field) {
    B1LocationField.X -> x
    B1LocationField.Y -> y
    B1LocationField.Z -> z
    B1LocationField.HEADING -> heading
    B1LocationField.ORDINAL -> ordinal
}
