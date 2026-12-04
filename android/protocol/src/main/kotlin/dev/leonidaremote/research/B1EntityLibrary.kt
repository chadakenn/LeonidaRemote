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

/** Bounded edits of the original script's initialized transform controls.
 * Positions are signed centimetre offsets; rotation fields contain whole degrees.
 * Scaling is deliberately not included: it owns a separate game-side lifecycle. */
enum class B1EntityNudge(val label:String,internal val field:Int,internal val shadow:Int,internal val step:Int,internal val angle:Boolean) {
    X_PLUS("Move X +1 m",0xbe1c0,0x9c110,100,false),
    X_MINUS("Move X −1 m",0xbe1c0,0x9c110,-100,false),
    Y_PLUS("Move Y +1 m",0xbe1c4,0x9c114,100,false),
    Y_MINUS("Move Y −1 m",0xbe1c4,0x9c114,-100,false),
    Z_PLUS("Move Z +1 m",0xbe1c8,0x9c118,100,false),
    Z_MINUS("Move Z −1 m",0xbe1c8,0x9c118,-100,false),
    RX_PLUS("Rotate X +15°",0xbe230,0x9c11c,15,true),
    RX_MINUS("Rotate X −15°",0xbe230,0x9c11c,-15,true),
    RY_PLUS("Rotate Y +15°",0xbe22c,0x9c120,15,true),
    RY_MINUS("Rotate Y −15°",0xbe22c,0x9c120,-15,true),
    RZ_PLUS("Rotate Z +15°",0xbe228,0x9c124,15,true),
    RZ_MINUS("Rotate Z −15°",0xbe228,0x9c124,-15,true);

    fun supports(kind:B1EntityKind)=kind==B1EntityKind.PROP || kind==B1EntityKind.PED
    internal fun next(current:Int):Int {
        require(if(angle) current in -360..360 else current in -1000000..1000000)
        return if(angle) Math.floorMod(current+step+180,360)-180 else {
            val value=current+step
            require(value in -1000000..1000000)
            value
        }
    }
}

/** The original prop scaling option is an editor-scoped experiment, not a permanent transform. */
enum class B1ScalePreview(val percent:Int) {
    HALF(50), LARGE(150), DOUBLE(200);
    val label:String get()="Preview scale $percent%"
}
internal enum class B1ScaleField(val offset:Int) { PAGE(0x9f004), PERCENT(0x9c6b0) }
