package dev.leonidaremote.research

/** Original entity-database slots; handles remain opaque and are never written by Android. */
enum class B1EntityKind(val label:String,internal val code:Int,internal val base:Int,internal val stride:Int,val capacity:Int) {
    PROP("Prop",1,0xba2e0,16,32),
    PED("Ped",2,0xba4e0,16,32),
    STASH("Stash bag",3,0xba220,24,8),
    VEHICLE("Vehicle history",4,0xba070,16,8)
}

class B1EntitySlot internal constructor(
    val identity:ForegroundIdentity,val kind:B1EntityKind,val index:Int,internal val record:ByteArray,val label:String
) {
    internal fun matches(bytes:ByteArray)=index in 0 until kind.capacity && record.size==16 &&
        record.any { it!=0.toByte() } && bytes.contentEquals(record)
}

enum class B1EntityAction(val label:String,internal val command:Int) {
    MOVE("Move to me",0x10), FRONT("Place in front of me",0x11),
    GROUND("Snap to ground (prop)",0x12), TELEPORT("Teleport to it",0x13),
    DUPLICATE("Duplicate",0x14), DELETE("Delete",0x15), DETACH("Detach",0x16);
    fun supports(kind:B1EntityKind)=this!=GROUND || kind==B1EntityKind.PROP
}

internal fun readB1EntityTable(identity:ForegroundIdentity,kind:B1EntityKind,bytes:ByteArray,labels:ByteArray?=null):List<B1EntitySlot> {
    require(bytes.size==kind.capacity*kind.stride)
    require(labels==null || kind==B1EntityKind.PROP && labels.size==kind.capacity*28)
    return (0 until kind.capacity).mapNotNull { index ->
        val at=index*kind.stride
        val record=bytes.copyOfRange(at,at+16)
        if(record.all { it==0.toByte() }) return@mapNotNull null
        val name=labels?.let {
            val raw=it.copyOfRange(index*28,(index+1)*28)
            val end=raw.indexOf(0)
            if(end<=0) null else String(raw,0,end,Charsets.UTF_8).takeIf { n ->
                n.isNotBlank() && n.none { c -> c.isISOControl() || c=='\uFFFD' }
            }
        }
        B1EntitySlot(identity,kind,index,record,kind.label+" "+(index+1)+(name?.let { " · "+it } ?: ""))
    }
}
