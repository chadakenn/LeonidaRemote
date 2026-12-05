package dev.leonidaremote.research

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Text invitation for a private ViceOnline session the user already created on the console.
 * This type has no network client and cannot list sessions or submit a password guess.
 */
object ViceInvite {
    const val MAX_TEXT = 2048
    const val MAX_LABEL_BYTES = 64
    const val MAX_PASSWORD_BYTES = 128
    private val canonicalId = Regex("0|[1-9][0-9]{0,9}")
    private val unreserved = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~".toSet()
    private val allowedQuery = setOf("v", "id", "label")

    data class Invite(val sessionId: Long, val label: String?, val password: String?) {
        val passwordIncluded: Boolean get() = password != null

        override fun toString(): String =
            "ViceInvite(sessionId=$sessionId, label=$label, password=${if (password == null) "absent" else "redacted"})"
    }

    fun parseSessionId(text: String): Long {
        require(canonicalId.matches(text)) { "Session ID must be a decimal number" }
        val value = text.toLong()
        require(value in 0..0xFFFF_FFFFL) { "Session ID is outside the 32-bit range" }
        return value
    }

    fun encode(sessionId: Long, label: String? = null, password: String? = null): String {
        require(sessionId in 0..0xFFFF_FFFFL) { "Session ID is outside the 32-bit range" }
        val cleanLabel = label?.let { checked(it, MAX_LABEL_BYTES, "Label") }
        val cleanPassword = password?.let { checked(it, MAX_PASSWORD_BYTES, "Password") }
        val query = buildString {
            append("leonida://vice/join?v=1&id=")
            append(sessionId.toString())
            if (cleanLabel != null) append("&label=").append(percent(cleanLabel))
        }
        val text = if (cleanPassword == null) query else query + "#pw=" + percent(cleanPassword)
        require(text.length <= MAX_TEXT) { "Invitation is too long" }
        return text
    }

    fun parse(text: String): Invite {
        require(text.length in 1..MAX_TEXT) { "Invitation is empty or too long" }
        require(text.none { it.isISOControl() || it.isWhitespace() }) { "Invitation contains whitespace or controls" }
        val hash = text.indexOf('#')
        val before = if (hash < 0) text else text.substring(0, hash)
        val fragment = if (hash < 0) "" else text.substring(hash + 1)
        require(before.startsWith("leonida://vice/join?")) { "Unsupported invitation" }
        require('#' !in fragment) { "Unsupported invitation" }
        val rest = before.removePrefix("leonida://vice/join?")
        require('/' !in rest && '?' !in rest) { "Unsupported invitation" }
        val query = linkedMapOf<String, String>()
        if (rest.isNotEmpty()) {
            for (part in rest.split('&')) {
                val eq = part.indexOf('=')
                require(eq > 0 && '=' !in part.substring(eq + 1)) { "Unsupported invitation" }
                val key = part.substring(0, eq)
                require(key !in query && key in allowedQuery) { "Invitation field cannot be shared" }
                query[key] = percentDecode(part.substring(eq + 1))
            }
        }
        require(query["v"] == "1") { "Unsupported invitation version" }
        val sessionId = parseSessionId(query["id"] ?: throw IllegalArgumentException("Session ID is missing"))
        val label = query["label"]?.let { checked(it, MAX_LABEL_BYTES, "Label") }
        val password = if (fragment.isEmpty()) null else {
            require(fragment.startsWith("pw=") && fragment.count { it == '=' } == 1) { "Invitation secret must stay in the fragment" }
            checked(percentDecode(fragment.removePrefix("pw=")), MAX_PASSWORD_BYTES, "Password")
        }
        return Invite(sessionId, label, password)
    }

    private fun checked(value: String, maxBytes: Int, name: String): String {
        require(value.isNotEmpty()) { "$name is empty" }
        require(value.none { it.isISOControl() }) { "$name contains a control character" }
        require(value.toByteArray(Charsets.UTF_8).size <= maxBytes) { "$name is too long" }
        return value
    }

    private fun percent(value: String): String = buildString {
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val item = byte.toInt() and 0xff
            if (item.toChar() in unreserved) append(item.toChar()) else append("%" + "%02X".format(item))
        }
    }

    private fun percentDecode(value: String): String {
        val out = java.io.ByteArrayOutputStream()
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '%') {
                require(index + 2 < value.length) { "Bad invitation encoding" }
                val hex = value.substring(index + 1, index + 3)
                require(hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) { "Bad invitation encoding" }
                out.write(hex.toInt(16))
                index += 3
            } else {
                require(char in unreserved) { "Bad invitation encoding" }
                out.write(char.code)
                index += 1
            }
        }
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(out.toByteArray())).toString()
        } catch (_: CharacterCodingException) {
            throw IllegalArgumentException("Bad invitation encoding")
        }
    }
}
