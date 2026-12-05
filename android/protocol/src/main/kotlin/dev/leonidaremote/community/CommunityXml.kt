package dev.leonidaremote.community

import dev.leonidaremote.compatibility.readBytesBounded
import dev.leonidaremote.loader.sha256Hex
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory

enum class CommunityKind(val title: String, val directory: String) {
    OUTFIT("Outfits", "outfits"), GARAGE("Garage vehicles", "garage"), MODELS("Model favorites", "favorites"),
    MAP("Spooner maps", "spooner/maps"), BUILD("Spooner vehicles", "spooner/vehicles"),
    TELEPORT("Teleport locations", "teleports")
}
data class CommunityPreview(val kind: CommunityKind, val name: String, val author: String, val entries: Int,
    val summary: List<String>, val sha256: String, val bytes: ByteArray)

/** Original v0.6 XML_COMMUNITY.md contract. Reject the whole import on a bad entry; never silently repair it. */
object CommunityXml {
    const val MAX_BYTES = 384 * 1024
    private class Node(val tag: String, val attributes: Map<String, String>) {
        val text = StringBuilder()
        val children = mutableListOf<Node>()
        fun child(tag: String): Node? = children.filter { it.tag == tag }.also { require(it.size <= 1) { "Duplicate $tag" } }.singleOrNull()
        fun value(tag: String) = child(tag)?.text?.toString()?.trim()
    }
    private fun number(text: String?, bits: Int, zero: Boolean = false): ULong {
        require(text != null && text.matches(Regex("(?:0x[0-9A-Fa-f]+|[0-9]+)"))) { "Missing or invalid hash" }
        val n = if (text.startsWith("0x")) text.drop(2).toULongOrNull(16) else text.toULongOrNull()
        require(n != null && (zero || n != 0uL) && (bits == 64 || n <= 0xffffffffuL)) { "Hash outside range" }
        return n
    }
    fun read(input: InputStream): CommunityPreview {
        val bytes = input.readBytesBounded(MAX_BYTES)
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        require(!text.contains("<!DOCTYPE", true) && !text.contains("<!ENTITY", true) && !text.contains("<![CDATA[", true)) { "DTD, entities and CDATA are not supported" }
        val stack = mutableListOf<Node>()
        var root: Node? = null
        var nodes = 0
        val factory = SAXParserFactory.newInstance()
        factory.isNamespaceAware = true
        // Android Expat does not expose this JAXP convenience flag. The bounds above/below,
        // DTD/entity lexical rejection, mandatory external-entity flags and rejecting resolver
        // provide the same required protections independently of this optional provider feature.
        try { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        catch (_: javax.xml.parsers.ParserConfigurationException) { }
        catch (_: org.xml.sax.SAXNotRecognizedException) { }
        catch (_: org.xml.sax.SAXNotSupportedException) { }
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        val parser = factory.newSAXParser().xmlReader
        parser.entityResolver = org.xml.sax.EntityResolver { _, _ -> error("External references refused") }
        val handler = object : DefaultHandler() {
            override fun startElement(uri: String, local: String, qName: String, attrs: Attributes) {
                require(uri.isEmpty() && !qName.contains(':') && ++nodes <= 12000 && stack.size < 16 && attrs.length <= 32) { "XML structure exceeds limits" }
                val values = (0 until attrs.length).associate { attrs.getQName(it) to attrs.getValue(it) }
                require(values.values.all { it.length <= 1024 && it.none { c -> c.isISOControl() } })
                val node = Node(qName, values)
                if (stack.isEmpty()) { require(root == null); root = node } else stack.last().children.add(node)
                stack.add(node)
            }
            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (stack.isNotEmpty()) { require(stack.last().text.length + length <= 4096); stack.last().text.append(ch, start, length) }
            }
            override fun endElement(uri: String, local: String, qName: String) { require(stack.removeAt(stack.lastIndex).tag == qName) }
            override fun error(e: org.xml.sax.SAXParseException) { throw e }
            override fun fatalError(e: org.xml.sax.SAXParseException) { throw e }
        }
        parser.contentHandler = handler; parser.errorHandler = handler
        parser.parse(InputSource(StringReader(text)))
        val r = requireNotNull(root) { "Missing XML root" }
        require(if (r.tag == "Teleports") r.attributes["version"] == "2" else r.attributes["version"] in setOf(null, "1")) { "Unsupported XML version" }
        val metadata = if (r.tag == "Teleports") r.children.firstOrNull { it.tag == "Location" } ?: r else r
        val name = metadata.attributes["name"].orEmpty()
        val author = metadata.attributes["author"].orEmpty()
        require(listOf(name, author).all { it.toByteArray(Charsets.UTF_8).size <= 31 }) { "Name and author must fit 31 UTF-8 bytes" }
        fun hashes(parent: Node, tag: String, bits: Int, max: Int): List<Node> = parent.children.filter { it.tag == tag }.also { rows ->
            require(rows.size <= max) { "Too many $tag entries" }
            rows.forEach { n -> number(n.attributes["hash"], bits); require(n.children.isEmpty() && n.text.isBlank()); n.attributes["variant"]?.let { number(it, 32, true) } }
        }
        fun neon(n: Node) { n.attributes["neon"]?.let { require(it.toIntOrNull() in 0..10) { "Invalid neon value" } } }
        val summary = mutableListOf<String>()
        val kind: CommunityKind
        val entries: Int
        when (r.tag) {
            "Teleports" -> {
                // Only the emitted version-2 root and Location name/author template are
                // established by the original and Grok's 8d507ac research. Preserve all
                // other content opaquely: no guessed coordinate schema or teleport action.
                kind = CommunityKind.TELEPORT
                require(bytes.size <= 64*1024) { "Teleport XML metadata exceeds 64 KiB" }
                val locations = r.children.filter { it.tag == "Location" }
                require(locations.size in 1..200) { "Expected 1–200 location metadata entries" }
                locations.forEach { location ->
                    val label = location.attributes["name"].orEmpty()
                    require(label.isNotBlank()) { "Location name is missing" }
                    require(listOf(label, location.attributes["author"].orEmpty()).all { it.toByteArray(Charsets.UTF_8).size <= 31 })
                    if (summary.size < 12) summary.add("Location: $label")
                }
                entries = locations.size
                summary.add("Metadata only: coordinate schema and game compatibility remain unverified.")
            }
            "Outfit" -> { kind = CommunityKind.OUTFIT; number(r.attributes["model"], 64); r.attributes["base"]?.let { number(it, 32, true) }; entries = hashes(r, "Item", 32, 255).size }
            "Favorites" -> { kind = CommunityKind.MODELS; entries = hashes(r, "Model", 64, 255).size }
            "Vehicle" -> if (r.attributes["model"] != null) {
                kind = CommunityKind.GARAGE; number(r.attributes["model"], 64); neon(r); entries = hashes(r, "Part", 32, 250).size
            } else {
                kind = CommunityKind.BUILD
                val placements = listOf(r) + r.child("SpoonerAttachments")?.children.orEmpty().also { require(it.all { n -> n.tag == "Attachment" }) }
                entries = placements.size
                validatePlacements(placements, true, summary)
            }
            "SpoonerPlacements" -> {
                kind = CommunityKind.MAP
                r.child("ReferenceCoords")?.let { p ->
                    for ((tag, range) in mapOf("X" to -12000.0..12000.0, "Y" to -12000.0..12000.0, "Z" to -200.0..3000.0)) {
                        val value = p.value(tag)?.toDoubleOrNull()
                        require(value != null && value.isFinite() && value in range) { "Invalid map reference coordinates" }
                    }
                }
                val rows = r.children.filter { it.tag == "Placement" }; entries = rows.size; validatePlacements(rows, false, summary)
            }
            else -> error("Unsupported community XML root")
        }
        if (kind in setOf(CommunityKind.OUTFIT, CommunityKind.GARAGE, CommunityKind.MODELS)) require(bytes.size <= 64 * 1024) { "This XML kind is limited to 64 KiB" }
        fun visit(n: Node) {
            if (n.tag in setOf("Model", "Item", "Part") && summary.size < 12) summary.add("${n.tag}: ${n.attributes["hash"].orEmpty()}")
            n.children.forEach(::visit)
        }
        visit(r)
        return CommunityPreview(kind, name, author, entries, summary, sha256Hex(bytes), bytes)
    }

    private fun validatePlacements(rows: List<Node>, build: Boolean, summary: MutableList<String>) {
        require(rows.size in 1..72) { "Spooner supports 1–72 entries per file" }
        val types = mutableMapOf<Int, Int>()
        val handles = mutableMapOf<String, Int>()
        val parents = mutableMapOf<Int, String>()
        var parts = 0
        fun real(text: String?, low: Double, high: Double) { val n = text?.toDoubleOrNull(); require(n != null && n.isFinite() && n in low..high) { "Invalid or out-of-range coordinate/value" } }
        rows.forEachIndexed { index, n ->
            val model = n.value("ModelHash"); number(model, 64)
            val type = n.value("Type")?.toIntOrNull(); require(type in 1..3 && (!build || index != 0 || type == 2)) { "Invalid entity type" }
            types[type!!] = (types[type] ?: 0) + 1
            n.value("InitialHandle")?.let { h -> require(h.matches(Regex("[0-9]{1,20}")) && handles.put(h.trimStart('0').ifEmpty { "0" }, index) == null) { "Invalid or duplicate handle" } }
            n.value("Scale")?.let { real(it, 0.1, 10.0) }
            listOf("FrozenPos", "IsVisible", "IsInvincible", "IsCollisionProof", "PlayerInvisible").forEach { tag ->
                n.value(tag)?.let { require(it in setOf("true", "false", "0", "1")) { "Invalid boolean" } }
            }
            n.value("PlayerAlpha")?.let { real(it, 0.0, 100.0) }
            val props = n.child("VehicleProperties")
            props?.let { p ->
                p.attributes["neon"]?.let { require(it.toIntOrNull() in 0..10) }
                val list = p.children.filter { it.tag == "Part" }; require(list.size <= 250); parts += list.size
                list.forEach { number(it.attributes["hash"], 32) }
            }
            val attached = n.child("Attachment")
            val isAttached = attached?.attributes?.get("isAttached")
            require(isAttached in setOf(null, "true", "false", "0", "1"))
            if (isAttached in setOf("true", "1")) {
                val a = requireNotNull(attached)
                require(!build || index != 0) { "Build root cannot be attached" }
                parents[index] = requireNotNull(a.value("AttachedTo")) { "Missing attachment parent" }
                a.value("CollisionWhileAttached")?.let { require(it in setOf("true", "false", "0", "1")) { "Invalid attachment collision boolean" } }
                a.value("Bone")?.let { require(it in setOf("root", "skel_head", "skel_spine3", "skel_l_hand", "skel_r_hand", "skel_pelvis")) { "Unsupported attachment bone" } }
                listOf("X", "Y", "Z").forEach { real(a.value(it), -500.0, 500.0) }
                listOf("Pitch", "Roll", "Yaw").forEach { real(a.value(it), -360.0, 360.0) }
            } else if (!build) {
                val p = requireNotNull(n.child("PositionRotation")) { "Missing position" }
                listOf("X", "Y").forEach { real(p.value(it), -12000.0, 12000.0) }; real(p.value("Z"), -200.0, 3000.0)
                listOf("Pitch", "Roll", "Yaw").forEach { real(p.value(it), -360.0, 360.0) }
            }
            require(!build || index == 0 || isAttached in setOf("true", "1")) { "Vehicle build attachment must be attached" }
            if (summary.size < 12) summary.add("${mapOf(1 to "Ped", 2 to "Vehicle", 3 to "Object")[type]}: $model")
        }
        require((types[1] ?: 0) <= 32 && (types[2] ?: 0) <= 8 && (types[3] ?: 0) <= 32 && parts <= 2048) { "Spooner capacity exceeded" }
        rows.indices.forEach { index ->
            val seen = mutableSetOf<Int>(); var current = index
            while (parents[current] != null) {
                require(seen.add(current)) { "Attachment cycle" }
                val parent = parents.getValue(current)
                if (parent in setOf("PLAYER", "VEHICLE")) break
                current = handles[parent.trimStart('0').ifEmpty { "0" }] ?: error("Unknown attachment parent")
            }
        }
    }

    /** Replace verified name and author attributes. Ordinary import and export keep the original bytes. */
    fun editedMetadata(original: ByteArray, name: String, author: String): ByteArray {
        val preview = read(original.inputStream())
        fun text(value: String) {
            require(value.toByteArray(Charsets.UTF_8).size <= 31) { "Name and author must fit 31 UTF-8 bytes" }
            require(value.none { it == '"' || it == '<' || it == '>' || it == '&' || it.isISOControl() }) { "Metadata contains unsupported characters" }
        }
        text(name); text(author)
        if (preview.kind == CommunityKind.TELEPORT) require(name.isNotBlank()) { "Location name is missing" }
        val tag = when (preview.kind) {
            CommunityKind.TELEPORT -> "Location"
            CommunityKind.OUTFIT -> "Outfit"
            CommunityKind.MODELS -> "Favorites"
            CommunityKind.MAP -> "SpoonerPlacements"
            CommunityKind.GARAGE, CommunityKind.BUILD -> "Vehicle"
        }
        val source = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(original)).toString()
        val match = Regex("<$tag\\b[^>]*>").find(source) ?: error("Verified metadata tag was not found")
        fun swap(open: String, attr: String, old: String, updated: String): String {
            val token = "$attr=\"$old\""
            require(open.indexOf(token) >= 0 && open.indexOf(token) == open.lastIndexOf(token)) { "Verified $attr attribute cannot be edited safely" }
            return open.replace(token, "$attr=\"$updated\"")
        }
        val open = match.value
        require(open.contains("name=\"") && open.contains("author=\"")) { "This file has no verified name and author attributes to edit" }
        val rewritten = source.replaceRange(match.range, swap(swap(open, "name", preview.name, name), "author", preview.author, author))
        val out = rewritten.toByteArray(Charsets.UTF_8)
        val again = read(out.inputStream())
        require(again.kind == preview.kind && again.entries == preview.entries && again.name == name && again.author == author) { "Edited metadata did not validate" }
        require(again.bytes.contentEquals(out))
        return out
    }
}
