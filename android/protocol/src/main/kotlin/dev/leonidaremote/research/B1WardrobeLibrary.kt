package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class B1WardrobeKind { GARMENT, OUTFIT }

/** IDs are imported from the user's SHA-pinned original loader, not derived from display names. */
class B1WardrobeEntry internal constructor(val kind: B1WardrobeKind, val hash: Int,
    val label: String, val variantMetadata: Int) {
    val identifier: String get() = "%08X".format(hash)
}

class B1WardrobeLibrary private constructor(val garments: List<B1WardrobeEntry>, val outfits: List<B1WardrobeEntry>, val variantNames: Map<Int,String>) {
    companion object {
        fun importElf(stream: InputStream): B1WardrobeLibrary {
            val (bytes, layout) = DisplayProfiles.read(stream)
            require(layout.hash == LeonidaBuild.V04B1_LOADER_SHA256) { "Expected original v0.4b1 loader" }
            return parse(bytes)
        }
        internal fun parse(bytes: ByteArray): B1WardrobeLibrary {
            val start=0x73ff30
            val size=0x95a00
            val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(b.getInt(start)==0x3154444c && b.getInt(start+4)==size &&
                b.getInt(start+12)==512 && b.getInt(start+16)==9)
            fun section(kind: B1WardrobeKind, section: Int, expected: Int): List<B1WardrobeEntry> {
                val first=b.getInt(start+20+section*8)
                val pages=b.getInt(start+24+section*8)
                require(first>0 && pages>0 && first+pages<=size/512)
                val result=ArrayList<B1WardrobeEntry>(expected)
                val seen=HashSet<Int>()
                for(i in first until first+pages) {
                    val end=start+(i+1)*512
                    var p=start+i*512
                    val count=b.getShort(p).toInt() and 65535
                    p+=2
                    repeat(count) {
                        require(p+8<end)
                        val hash=b.getInt(p); val variant=b.getInt(p+4)
                        p+=8
                        val stop=(p until end).firstOrNull { bytes[it]==0.toByte() } ?: error("Unterminated wardrobe label")
                        val name=String(bytes,p,stop-p,Charsets.UTF_8).replace("&amp;","&")
                        require(hash!=0 && seen.add(hash))
                        result.add(B1WardrobeEntry(kind,hash,name.ifBlank { "Garment 0x%08X".format(hash) },variant))
                        p=stop+1
                    }
                    require((p until end).all { bytes[it]==0.toByte() })
                }
                require(result.size==expected)
                return result
            }
            val variantFirst=b.getInt(start+20+8*8)
            val variantPages=b.getInt(start+24+8*8)
            require(variantFirst>0 && variantPages>0 && variantFirst+variantPages<=size/512)
            val variants=linkedMapOf<Int,String>()
            for(i in variantFirst until variantFirst+variantPages) {
                val end=start+(i+1)*512
                var p=start+i*512
                val count=b.getShort(p).toInt() and 65535
                p+=2
                repeat(count) {
                    require(p+4<end)
                    val id=b.getInt(p);p+=4
                    val stop=(p until end).firstOrNull { bytes[it]==0.toByte() } ?: error("Unterminated variant label")
                    val label=String(bytes,p,stop-p,Charsets.UTF_8).replace("&amp;","&")
                    require(id!=0 && variants.put(id,label)==null)
                    p=stop+1
                }
                require((p until end).all { bytes[it]==0.toByte() })
            }
            require(variants.size==442)
            return B1WardrobeLibrary(section(B1WardrobeKind.GARMENT,0,12337),
                section(B1WardrobeKind.OUTFIT,1,1404),variants)
        }
    }
}
