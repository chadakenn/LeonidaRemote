package dev.leonidaremote.research

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Bounded reader for shareable Leonida community files.
 * A rejected file is not metadata. This object never opens a path and never selects a command.
 */
object CommunityXml {
    const val MAX_SIMPLE = 64 * 1024
    const val MAX_SPOONER = 384 * 1024
    private val number = Regex("[+-]?(?:\\d+\\.\\d+|\\d+|\\.\\d+)")
    private val hashName = Regex("[A-Za-z0-9_.-]{1,23}")
    private val bones = setOf("root", "skel_head", "skel_spine3", "skel_l_hand", "skel_r_hand", "skel_pelvis")

    data class Part(val hash: ULong, val handling: Boolean)
    data class OutfitItem(val hash: ULong, val variant: ULong, val tagMap: Boolean)
    data class Placement(
        val type: Int, val model: ULong, val hashName: String?, val handle: Long?,
        val frozen: Boolean, val visible: Boolean, val invincible: Boolean, val collisionProof: Boolean,
        val scale: Double, val x: Double, val y: Double, val z: Double,
        val pitch: Double, val roll: Double, val yaw: Double,
        val parts: List<Part>, val neon: Int,
        val attached: Boolean, val attachedTo: String?, val bone: String?, val collisionWhileAttached: Boolean,
        val offsetX: Double, val offsetY: Double, val offsetZ: Double,
        val offsetPitch: Double, val offsetRoll: Double, val offsetYaw: Double,
    )
    sealed class Document {
        abstract val name: String
        abstract val author: String
        abstract val entries: Int
        data class Outfit(override val name: String, override val author: String, val model: ULong, val base: ULong?, val items: List<OutfitItem>) : Document() {
            override val entries: Int get() = items.size
        }
        data class Garage(override val name: String, override val author: String, val model: ULong, val neon: Int, val parts: List<Part>) : Document() {
            override val entries: Int get() = parts.size
        }
        data class Favorites(override val name: String, override val author: String, val models: List<ULong>) : Document() {
            override val entries: Int get() = models.size
        }
        data class Map(override val name: String, override val author: String, val x: Double?, val y: Double?, val z: Double?, val placements: List<Placement>) : Document() {
            override val entries: Int get() = placements.size
        }
        data class VehicleBuild(
            override val name: String, override val author: String, val vehicle: Placement,
            val playerInvisible: Boolean, val playerAlpha: Int, val attachments: List<Placement>,
        ) : Document() {
            override val entries: Int get() = 1 + attachments.size
        }
        data class Teleports(val locations: List<Location>) : Document() {
            override val name: String get() = locations.firstOrNull()?.name.orEmpty()
            override val author: String get() = locations.firstOrNull()?.author.orEmpty()
            override val entries: Int get() = locations.size
        }
        data class Location(val name: String, val author: String, val x: Double?, val y: Double?, val z: Double?)
    }

    fun parse(bytes: ByteArray): Document {
        require(bytes.size in 1..MAX_SPOONER) { "Community file exceeds size limit" }
        require(bytes.none { it == 0.toByte() }) { "Community file contains a NUL" }
        val text = utf8(bytes)
        require("<!doctype" !in text.lowercase() && "<!entity" !in text.lowercase() &&
            "<!element" !in text.lowercase() && "<!attlist" !in text.lowercase() && "<![cdata" !in text.lowercase()) {
            "External or unsafe XML is rejected"
        }
        var cursor = 0
        while (true) {
            val at = text.indexOf("<!", cursor)
            if (at < 0) break
            require(text.startsWith("<!--", at)) { "External or unsafe XML is rejected" }
            cursor = at + 4
        }
        require(Regex("&(?!amp;|lt;|gt;|quot;|apos;)").containsMatchIn(text).not()) { "Unsupported XML entity" }
        val root = Parser(text).parse()
        val spooner = root.name == "SpoonerPlacements" || (root.name == "Vehicle" && "model" !in root.attrs)
        require(spooner || bytes.size <= MAX_SIMPLE) { "Community file exceeds size limit" }
        return when (root.name) {
            "Outfit" -> outfit(root)
            "Favorites" -> favorites(root)
            "SpoonerPlacements" -> map(root)
            "Teleports" -> teleports(root)
            "Vehicle" -> if ("model" in root.attrs) garage(root) else build(root)
            else -> throw IllegalArgumentException("Unsupported community file")
        }
    }

    private fun outfit(root: Node): Document.Outfit {
        version(root, "1")
        val items = root.children.filter { it.name == "Item" }.map { item ->
            require(item.children.isEmpty() && item.text.isBlank()) { "Outfit item is not a single entry" }
            val value = hash(required(item, "hash"), 32)
            OutfitItem(value, item.attrs["variant"]?.let { hash(it, 32, allowZero = true) } ?: 0uL,
                value in 0xF0F10000uL..0xF0F103FFuL)
        }
        require(items.size <= 255) { "Too many outfit items" }
        return Document.Outfit(identity(root, false), author(root), hash(required(root, "model"), 64),
            root.attrs["base"]?.let { hash(it, 64) }, items)
    }

    private fun garage(root: Node): Document.Garage {
        require(root.children.none { it.name == "ModelHash" }) { "Ambiguous vehicle file" }
        version(root, "1")
        val parts = parts(root, 250)
        return Document.Garage(identity(root, false), author(root), hash(required(root, "model"), 64), neon(root), parts)
    }

    private fun favorites(root: Node): Document.Favorites {
        version(root, "1")
        val models = root.children.filter { it.name == "Model" }.map { model ->
            require(model.children.isEmpty() && model.text.isBlank()) { "Favorite model is not a single entry" }
            hash(required(model, "hash"), 64)
        }
        require(models.size <= 255) { "Too many favorite models" }
        return Document.Favorites(identity(root, false), author(root), models)
    }

    private fun map(root: Node): Document.Map {
        version(root, "1")
        val coords = only(root, "ReferenceCoords")
        val point = coords?.let { coordinates(it, false) ?: throw IllegalArgumentException("Reference coordinates are incomplete") }
        val placements = root.children.filter { it.name == "Placement" }.map { placement(it, requireAttached = false) }
        budget(placements)
        return Document.Map(identity(root, false), author(root), point?.first, point?.second, point?.third, placements)
    }

    private fun build(root: Node): Document.VehicleBuild {
        version(root, "1")
        val vehicle = placement(root, requireAttached = false)
        require(vehicle.type == 2) { "A vehicle build must be a vehicle" }
        val attachments = only(root, "SpoonerAttachments")?.children.orEmpty()
            .filter { it.name == "Attachment" }
            .map { placement(it, requireAttached = true) }
        require(attachments.all { it.attached }) { "A vehicle attachment must be attached" }
        budget(listOf(vehicle) + attachments)
        val alpha = only(root, "PlayerAlpha")?.let { integer(valueOf(it), 0, 100) } ?: 0
        return Document.VehicleBuild(identity(root, false), author(root), vehicle,
            flag(only(root, "PlayerInvisible"), false), alpha, attachments)
    }

    private fun teleports(root: Node): Document.Teleports {
        require(root.attrs["version"] == "2") { "Unsupported teleport file" }
        val locations = root.children.filter { it.name == "Location" }.map { location ->
            val point = listOf("X", "Y", "Z").map { name -> only(location, name) }
            require(point.all { it == null } || point.all { it != null }) { "A location needs three coordinates or none" }
            val coords = if (point[0] == null) null else Triple(
                coordinate(valueOf(point[0]!!), -12000.0, 12000.0),
                coordinate(valueOf(point[1]!!), -12000.0, 12000.0),
                coordinate(valueOf(point[2]!!), -200.0, 3000.0))
            Document.Location(identity(location, true), author(location), coords?.first, coords?.second, coords?.third)
        }
        require(locations.size in 1..200) { "Teleport file has no location or too many" }
        return Document.Teleports(locations)
    }

    private fun placement(node: Node, requireAttached: Boolean): Placement {
        val type = integer(child(node, "Type"), 1, 3)
        val model = hash(child(node, "ModelHash"), 64)
        val name = only(node, "HashName")?.let { valueOf(it) }
        require(name == null || hashName.matches(name)) { "Invalid placement name" }
        val handle = only(node, "InitialHandle")?.let {
            integer(valueOf(it), Int.MIN_VALUE, Int.MAX_VALUE).toLong()
        }
        val position = only(node, "PositionRotation")
        val (x, y, z) = if (position == null) Triple(0.0, 0.0, 0.0) else
            coordinates(position, false) ?: throw IllegalArgumentException("Position is incomplete")
        val pitch = position?.let { angle(optional(it, "Pitch")) } ?: 0.0
        val roll = position?.let { angle(optional(it, "Roll")) } ?: 0.0
        val yaw = position?.let { angle(optional(it, "Yaw")) } ?: 0.0
        val scale = only(node, "Scale")?.let { coordinate(valueOf(it), 0.1, 10.0) } ?: 1.0
        require(type == 3 || scale == 1.0) { "Only objects have a scale" }
        val props = only(node, "VehicleProperties")
        val link = only(node, "Attachment")
        require(!requireAttached || link != null) { "Attachment is missing" }
        val attached = link?.attrs["isAttached"]?.let { flagText(it) } ?: false
        val target = if (link == null) null else only(link, "AttachedTo")?.let { valueOf(it) }
        require(!attached || target == "PLAYER" || target == "VEHICLE" || target?.toLongOrNull() != null) { "Invalid attachment target" }
        val bone = if (link == null) null else only(link, "Bone")?.let { valueOf(it) }
        require(bone == null || (target == "PLAYER" && bone in bones)) { "Invalid attachment bone" }
        val offsets = if (link == null) null else coordinates(link, true)
        return Placement(type, model, name, handle,
            flag(only(node, "FrozenPos"), false),
            flag(only(node, "IsVisible"), true),
            flag(only(node, "IsInvincible"), false),
            flag(only(node, "IsCollisionProof"), false),
            scale, x, y, z, pitch, roll, yaw,
            props?.let { parts(it, 250) }.orEmpty(), props?.let { neon(it) } ?: 0,
            attached, target, bone,
            (if (link == null) null else only(link, "CollisionWhileAttached"))?.let { flagText(valueOf(it)) } ?: false,
            offsets?.first ?: 0.0, offsets?.second ?: 0.0, offsets?.third ?: 0.0,
            link?.let { angle(optional(it, "Pitch")) } ?: 0.0,
            link?.let { angle(optional(it, "Roll")) } ?: 0.0,
            link?.let { angle(optional(it, "Yaw")) } ?: 0.0)
    }

    private fun budget(rows: List<Placement>) {
        require(rows.size <= 72) { "Too many spooner entries" }
        require(rows.count { it.type == 3 } <= 32 && rows.count { it.type == 1 } <= 32 && rows.count { it.type == 2 } <= 8) {
            "Too many spooner entries of one kind"
        }
        require(rows.sumOf { it.parts.size } <= 2048) { "Too many vehicle parts" }
        val handles = rows.mapNotNull { it.handle }
        val handleSet = handles.toSet()
        require(handles.size == handleSet.size) { "Duplicate spooner handle" }
        require(rows.all { row ->
            if (!row.attached) return@all true
            val target = row.attachedTo
            target == "PLAYER" || target == "VEHICLE" || target?.toLongOrNull()?.let { it in handleSet } == true
        }) { "Attachment target is not in the file" }
        val linked = rows.mapNotNull { row ->
            if (!row.attached) null else row.handle?.let { handle -> handle to row.attachedTo?.toLongOrNull() }
        }.toMap()
        val finished = mutableSetOf<Long>()
        fun walk(handle: Long, stack: MutableSet<Long>) {
            if (handle in finished) return
            require(stack.add(handle)) { "Attachment cycle" }
            linked[handle]?.let { walk(it, stack) }
            stack.remove(handle)
            finished.add(handle)
        }
        linked.keys.forEach { walk(it, mutableSetOf()) }
    }

    private fun parts(node: Node, limit: Int): List<Part> {
        val rows = node.children.filter { it.name == "Part" }.map { part ->
            require(part.children.isEmpty() && part.text.isBlank()) { "Vehicle part is not a single entry" }
            val value = hash(required(part, "hash"), 32)
            Part(value, value in 0xFEEC0000uL..0xFEECFFFFuL)
        }
        require(rows.size <= limit) { "Too many vehicle parts" }
        return rows
    }

    private fun coordinates(node: Node, attachment: Boolean): Triple<Double, Double, Double>? {
        val found = listOf("X", "Y", "Z").map { name -> node.children.filter { it.name == name } }
        require(found.all { it.size <= 1 }) { "Repeated coordinate" }
        val axes = found.map { it.singleOrNull() }
        require(axes.all { it == null } || axes.all { it != null }) { "Coordinates must be complete" }
        if (axes[0] == null) return null
        val span = if (attachment) 500.0 else 12000.0
        val zMin = if (attachment) -500.0 else -200.0
        val zMax = if (attachment) 500.0 else 3000.0
        return Triple(
            coordinate(valueOf(axes[0]!!), -span, span),
            coordinate(valueOf(axes[1]!!), -span, span),
            coordinate(valueOf(axes[2]!!), zMin, zMax))
    }

    private fun version(node: Node, expected: String) {
        val value = node.attrs["version"]
        require(value == null || value == expected) { "Unsupported community version" }
    }

    private fun identity(node: Node, requiredName: Boolean): String {
        val value = node.attrs["name"]
        require(!requiredName || !value.isNullOrEmpty()) { "Name is missing" }
        return checkedIdentity(value.orEmpty())
    }

    private fun author(node: Node): String = checkedIdentity(node.attrs["author"].orEmpty())

    private fun checkedIdentity(value: String): String {
        if (value.isEmpty()) return value
        safe(value)
        require(value.toByteArray(Charsets.UTF_8).size <= 31) { "Name or author is too long" }
        return value
    }

    private fun neon(node: Node): Int = node.attrs["neon"]?.let { integer(it, 0, 10) } ?: 0

    private fun hash(text: String, bits: Int, allowZero: Boolean = false): ULong {
        safe(text)
        val value = try {
            if (text.startsWith("0x") || text.startsWith("0X")) {
                require(text.length > 2 && text.drop(2).all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) { "Invalid hash" }
                text.drop(2).toULong(16)
            } else {
                require(text.isNotEmpty() && text.all { it.isDigit() }) { "Invalid hash" }
                text.toULong(10)
            }
        } catch (_: NumberFormatException) {
            throw IllegalArgumentException("Invalid hash")
        }
        val max = if (bits == 32) 0xFFFF_FFFFuL else ULong.MAX_VALUE
        require(value <= max && (allowZero || value != 0uL)) { "Invalid hash" }
        return value
    }

    private fun coordinate(text: String, min: Double, max: Double): Double {
        require(number.matches(text)) { "Invalid number" }
        val value = text.toDouble()
        require(value.isFinite() && value in min..max) { "Number is outside the documented range" }
        return value
    }

    private fun angle(text: String): Double = if (text.isEmpty()) 0.0 else coordinate(text, -360.0, 360.0)

    private fun integer(text: String, min: Int, max: Int): Int {
        require(Regex("[+-]?\\d+").matches(text)) { "Invalid integer" }
        val value = try {
            text.toInt()
        } catch (_: NumberFormatException) {
            throw IllegalArgumentException("Invalid integer")
        }
        require(value in min..max) { "Integer is outside the documented range" }
        return value
    }

    private fun flag(node: Node?, default: Boolean): Boolean = if (node == null) default else flagText(valueOf(node))

    private fun flagText(text: String): Boolean = when (text) {
        "true", "1" -> true
        "false", "0" -> false
        else -> throw IllegalArgumentException("Invalid boolean")
    }

    private fun only(node: Node, name: String): Node? {
        val found = node.children.filter { it.name == name }
        require(found.size <= 1) { "Repeated $name" }
        return found.firstOrNull()
    }

    private fun child(node: Node, name: String): String {
        val found = only(node, name) ?: throw IllegalArgumentException("Missing $name")
        return valueOf(found)
    }

    private fun optional(node: Node, name: String): String = only(node, name)?.let { valueOf(it) }.orEmpty()

    private fun valueOf(node: Node): String {
        require(node.children.isEmpty()) { "Unexpected nested value" }
        return node.text.trim()
    }

    private fun required(node: Node, name: String): String = node.attrs[name] ?: throw IllegalArgumentException("Missing $name")

    private fun safe(value: String) {
        require(value.none { it.isISOControl() || it == '<' || it == '>' }) { "Unsafe community value" }
        require(".." !in value && '\\' !in value && '/' !in value && "://" !in value) { "Unsafe community path" }
    }

    private fun utf8(bytes: ByteArray): String {
        val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            throw IllegalArgumentException("Community file is not UTF-8")
        }
    }

    private class Node(val name: String, val attrs: Map<String, String>, val children: List<Node>, val text: String)

    private class Parser(private val raw: String) {
        private var index = 0
        private var nodes = 0

        fun parse(): Node {
            skipSpace()
            if (raw.startsWith("<?xml", index)) {
                val end = raw.indexOf("?>", index)
                require(end > index) { "Unclosed XML declaration" }
                val body = raw.substring(index + 5, end)
                require('<' !in body) { "Invalid XML declaration" }
                val encoding = Regex("encoding\\s*=\\s*['\"]([^'\"]+)['\"]", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
                require(encoding == null || encoding.equals("UTF-8", true)) { "Unsupported XML encoding" }
                index = end + 2
            }
            skipMisc()
            val root = element(1)
            skipMisc()
            require(index == raw.length) { "Unexpected community file trailer" }
            return root
        }

        private fun element(depth: Int): Node {
            require(depth <= 32 && index < raw.length && raw[index] == '<') { "Malformed community XML" }
            require(raw.getOrNull(index + 1) !in setOf('/', '!', '?')) { "Malformed community XML" }
            index++
            val name = readName()
            val attrs = linkedMapOf<String, String>()
            while (true) {
                skipSpace()
                if (raw.startsWith("/>", index)) {
                    index += 2
                    return remember(Node(name, attrs, emptyList(), ""))
                }
                if (index < raw.length && raw[index] == '>') {
                    index++
                    break
                }
                val key = readName()
                skipSpace()
                require(index < raw.length && raw[index] == '=') { "Malformed community XML" }
                index++
                skipSpace()
                val quote = raw.getOrNull(index)
                require(quote == '"' || quote == '\'') { "Malformed community XML" }
                index++
                val end = raw.indexOf(quote, index)
                require(end >= index) { "Unclosed community attribute" }
                val value = decode(raw.substring(index, end))
                require(key !in attrs) { "Duplicate community attribute" }
                safe(value)
                attrs[key] = value
                index = end + 1
                require(attrs.size <= 16) { "Too many community attributes" }
            }
            val children = mutableListOf<Node>()
            val text = StringBuilder()
            while (index < raw.length) {
                if (raw.startsWith("</", index)) {
                    index += 2
                    require(readName() == name) { "Mismatched community element" }
                    skipSpace()
                    require(raw.getOrNull(index) == '>') { "Malformed community XML" }
                    index++
                    return remember(Node(name, attrs, children, text.toString()))
                }
                if (raw.startsWith("<!--", index)) {
                    skipComment()
                    continue
                }
                if (raw[index] == '<') children += element(depth + 1) else text.append(readText())
            }
            throw IllegalArgumentException("Unclosed community element")
        }

        private fun remember(node: Node): Node {
            nodes += 1
            require(nodes <= 8192) { "Community file is too complex" }
            return node
        }

        private fun readName(): String {
            val start = index
            while (index < raw.length && (raw[index].isLetterOrDigit() || raw[index] in "_.-")) index++
            require(index > start && raw[start].isLetter()) { "Invalid community element" }
            return raw.substring(start, index)
        }

        private fun readText(): String {
            val start = index
            while (index < raw.length && raw[index] != '<') index++
            require(index > start) { "Malformed community XML" }
            return decode(raw.substring(start, index))
        }

        private fun skipComment() {
            require(raw.startsWith("<!--", index)) { "Malformed community comment" }
            val end = raw.indexOf("-->", index + 4)
            require(end > index && "--" !in raw.substring(index + 4, end)) { "Malformed community comment" }
            index = end + 3
        }

        private fun skipMisc() {
            while (true) {
                skipSpace()
                if (raw.startsWith("<!--", index)) skipComment() else return
            }
        }

        private fun skipSpace() {
            while (index < raw.length && raw[index].isWhitespace()) index++
        }

        private fun decode(value: String): String {
            if ('&' !in value) return value
            val out = StringBuilder()
            var cursor = 0
            while (cursor < value.length) {
                if (value[cursor] != '&') {
                    out.append(value[cursor])
                    cursor++
                    continue
                }
                val semi = value.indexOf(';', cursor)
                require(semi > cursor) { "Unsupported XML entity" }
                out.append(when (value.substring(cursor + 1, semi)) {
                    "amp" -> '&'
                    "lt" -> '<'
                    "gt" -> '>'
                    "quot" -> '"'
                    "apos" -> '\''
                    else -> throw IllegalArgumentException("Unsupported XML entity")
                })
                cursor = semi + 1
            }
            return out.toString()
        }
    }
}
