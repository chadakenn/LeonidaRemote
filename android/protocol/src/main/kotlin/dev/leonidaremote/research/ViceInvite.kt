package dev.leonidaremote.research

import java.net.URI
import java.net.URISyntaxException

/**
 * Password-free invitation text shared with the hub parser.
 * The string identifies a session the user already created in the original menu.
 * This type has no network client and cannot list sessions or submit a password.
 */
object ViceInvite {
    const val MAX_TEXT = 160
    const val PLAYER_LIMIT = 2
    private val digits = Regex("[0-9]{1,10}")
    private val query = Regex("v=1&id=[0-9]{1,10}")

    data class Invite(val sessionId: Long) {
        override fun toString(): String = "ViceInvite(sessionId=$sessionId)"
    }

    /** Accept a typed decimal ID and return its canonical form. Leading zeros are removed. */
    fun sessionId(text: String): String {
        require(digits.matches(text) && text.toUIntOrNull() != null) {
            "Enter a decimal session ID from 0 to 4294967295. Confirm it in the original menu."
        }
        return text.trimStart('0').ifEmpty { "0" }
    }

    fun link(id: String): String = "leonidaremote://vice/join?v=1&id=${sessionId(id)}"

    fun encode(sessionId: Long): String {
        require(sessionId in 0..0xFFFF_FFFFL) { "Session ID is outside the 32-bit range" }
        return link(sessionId.toString())
    }

    fun parse(text: String): Invite {
        require(text.length in 1..MAX_TEXT && text.all { it.code in 33..126 }) { "Invalid invitation" }
        val uri = try {
            URI(text)
        } catch (_: URISyntaxException) {
            throw IllegalArgumentException("Invalid invitation")
        }
        require(uri.scheme == "leonidaremote" && uri.rawAuthority == "vice" && uri.rawPath == "/join" &&
            uri.rawFragment == null && uri.rawQuery?.matches(query) == true) { "Unsupported invitation" }
        val id = requireNotNull(uri.rawQuery).substringAfter("&id=")
        val canonical = sessionId(id)
        require(canonical == id) { "Noncanonical invitation ID" }
        return Invite(canonical.toLong())
    }
}
