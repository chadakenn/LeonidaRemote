package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class B1EffectCategory(val label:String,internal val rva:Int,val count:Int,internal val sha:String) {
    SCREEN("Screen effects",0x97950,196,"30aabd3e6e1a882535a39784020d35ecb1e0681148b01b470badca91349b5518"),
    CAMERA("Camera & grading",0x97f70,173,"c8265bcb09e91884842bf62f51fc3999c710a71e36655d931d68f81f0badc8ac"),
    FOG("Fog & haze",0x984e0,8,"95f58490dbf989ae3a1774284d8265fab6a846e423c7bfac86068b6de9e65ffd")
}
class B1Effect internal constructor(val category:B1EffectCategory,val index:Int,val key:Int,val hash:Int,val label:String)

internal fun matchesB1Effect(effect:B1Effect,rows:ByteArray):Boolean {
    if(rows.size!=effect.category.count*8 || effect.index !in 0 until effect.category.count || effect.hash==0 || effect.hash==1) return false
    val b=ByteBuffer.wrap(rows).order(ByteOrder.LITTLE_ENDIAN)
    return b.getInt(effect.index*8)==effect.key && b.getInt(effect.index*8+4)==effect.hash
}

object B1EffectLibrary {
    fun importElf(stream:InputStream):List<B1Effect> {
        val (bytes,layout)=DisplayProfiles.read(stream)
        require(layout.hash==LeonidaBuild.V04B1_LOADER_SHA256) {"Expected original v0.4b1 loader"}
        return parse(bytes)
    }
    internal fun parse(bytes:ByteArray):List<B1Effect> {
        val start=0x73ff30
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(b.getInt(start)==0x3154444c && b.getInt(start+4)==0x95a00 && b.getInt(start+12)==512 &&
            b.getInt(start+16)==9 && b.getInt(start+20+7*8)==1164 && b.getInt(start+24+7*8)==20)
        val labels=linkedMapOf<Int,String>()
        for(i in 1164 until 1184) {
            var p=start+i*512
            val end=p+512
            val count=b.getShort(p).toInt() and 65535
            p+=2
            repeat(count) {
                require(p+4<end)
                val key=b.getInt(p);p+=4
                val stop=(p until end).firstOrNull { bytes[it]==0.toByte() } ?: error("Unterminated effect label")
                val name=String(bytes,p,stop-p,Charsets.UTF_8)
                require(name.isNotBlank() && labels.put(key,name)==null)
                p=stop+1
            }
            require((p until end).all { bytes[it]==0.toByte() })
        }
        val effects=B1EffectCategory.values().flatMap { cat ->
            (0 until cat.count).map { index ->
                val p=0x40ee0+0x1000+cat.rva+index*8
                val key=b.getInt(p)
                val hash=b.getInt(p+4)
                B1Effect(cat,index,key,hash,requireNotNull(labels[key]))
            }
        }
        require(effects.size==377 && effects.map { it.key }.toSet()==labels.keys &&
            effects.map { it.hash }.distinct().size==377 && effects.none { it.hash==0 || it.hash==1 })
        return effects
    }
}
