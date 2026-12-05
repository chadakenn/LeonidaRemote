package dev.leonidaremote.vice

import dev.leonidaremote.compatibility.requireUniqueJsonKeys
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** App invitation format, separate from the original's undocumented wire protocol. Never includes a password or IP. */
object ViceInvitation {
    const val PLAYER_LIMIT = 2
    fun sessionId(text: String): String {
        require(text.matches(Regex("[0-9]{1,10}")) && text.toUIntOrNull() != null) {
            "Enter a decimal session ID from 0 to 4294967295. Confirm it in the original menu."
        }
        return text.trimStart('0').ifEmpty { "0" }
    }
    fun link(id: String): String = "leonidaremote://vice/join?v=1&id=${sessionId(id)}"
    fun parse(text: String): String {
        require(text.length <= 160 && text.all { it.code in 33..126 }) { "Invalid invitation" }
        val uri = URI(text)
        require(uri.scheme == "leonidaremote" && uri.rawAuthority == "vice" && uri.rawPath == "/join" &&
            uri.rawFragment == null && uri.rawQuery?.matches(Regex("v=1&id=[0-9]{1,10}")) == true) { "Unsupported invitation" }
        val id = requireNotNull(uri.rawQuery).substringAfter("&id=")
        return sessionId(id).also { require(it == id) { "Noncanonical invitation ID" } }
    }
}

/** Manual PS5 steps. None of this text is a connection result. */
object ViceManualGuide {
    const val HOST = "1. On your PS5, open Misc Menu, then ViceOnline Menu.\n2. Create a private session and set its password in the original menu.\n3. Read the decimal session ID the original menu displays.\n4. Enter that ID here. This phone does not create the session.\n5. Share the invitation with one friend. Send the password in a separate private channel. The invitation contains only the ID."
    const val JOIN = "1. Your friend hosts the session on their PS5.\n2. Open their invitation, scan their QR, or enter the decimal session ID.\n3. Review the ID on this phone. Nothing is sent to a console.\n4. On your PS5, choose Join session (ID, password).\n5. Enter the ID and the password you received privately.\n6. Confirm the result on the PS5 screen. This phone cannot see whether the join succeeded."
    const val MANUAL = "Connection is manual. LeonidaRemote does not host, join, leave, relay, or report live status. Session passwords and console addresses are never stored. The original menu's two-player limit applies. Copying an ID only puts text on this phone until you type it on the PS5."
    const val NAT = "If the original menu cannot connect, this phone cannot repair it. LeonidaRemote has no relay, matchmaking, or NAT traversal. Check that both consoles follow the original ViceOnline instructions, that the session ID is the decimal value from the host's menu, and that the password was sent separately. An invitation link is not a network address. Re-enter the ID in the original menu rather than retrying from this phone."
    const val RECONNECT = "Saved sessions are notes on this phone. Availability is unknown. To reconnect, host or join again from the original menu using the saved ID and the password you arranged privately."
    const val UNAVAILABLE = "Host, join, leave, live status, and chat stay off until Leonida publishes a supported companion API. These controls do not contact a console."
}

@Serializable data class ViceFriend(val name: String, val nickname: String = "", val favorite: Boolean = false)
@Serializable data class ViceSession(val id: String, val label: String, val lastOpened: Long, val favorite: Boolean = false)
@Serializable data class ViceLocalData(val schemaVersion: Int = 1, val friends: List<ViceFriend> = emptyList(),
    val recentPlayers: List<String> = emptyList(), val sessions: List<ViceSession> = emptyList()) {
    fun organizedFriends(): List<ViceFriend> = friends.sortedWith(compareByDescending<ViceFriend> { it.favorite }.thenBy { it.name.lowercase() })
    fun organizedSessions(): List<ViceSession> = sessions.sortedWith(compareByDescending<ViceSession> { it.favorite }.thenByDescending { it.lastOpened })
}

/** Local records are user-entered notes, never proof of online presence or a successful connection. */
class ViceLocalStore(private val file: File) {
    private val json = Json { encodeDefaults = true }
    private fun label(value: String): String = value.trim().also {
        require(it.length in 1..64 && it.none { c -> c.isISOControl() || Character.getType(c) == Character.FORMAT.toInt() }) { "Use a name of 1–64 characters" }
    }
    private fun validate(data: ViceLocalData): ViceLocalData = data.also {
        require(it.schemaVersion == 1 && it.friends.size <= 100 && it.recentPlayers.size <= 50 && it.sessions.size <= 100)
        require(it.friends.map { f -> f.name }.distinct().size == it.friends.size)
        require(it.sessions.map { s -> s.id }.distinct().size == it.sessions.size)
        it.friends.forEach { f -> require(label(f.name) == f.name); require(f.nickname.isEmpty() || label(f.nickname) == f.nickname) }
        it.recentPlayers.forEach { p -> require(label(p) == p) }
        it.sessions.forEach { s -> require(ViceInvitation.sessionId(s.id) == s.id && s.lastOpened >= 0); label(s.label) }
    }
    @Synchronized fun read(): ViceLocalData {
        if (!file.exists()) return ViceLocalData()
        require(file.length() in 1..128*1024) { "Local ViceOnline data is damaged" }
        val text = file.readText(Charsets.UTF_8)
        requireUniqueJsonKeys(text)
        return validate(json.decodeFromString<ViceLocalData>(text))
    }
    @Synchronized private fun write(data: ViceLocalData): ViceLocalData {
        validate(data)
        require(file.parentFile.isDirectory || file.parentFile.mkdirs())
        val temp = File.createTempFile("vice-", ".tmp", file.parentFile)
        try {
            FileOutputStream(temp).use { it.write(json.encodeToString(data).toByteArray(Charsets.UTF_8)); it.fd.sync() }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { temp.delete() }
        return data
    }
    fun addFriend(name: String, nickname: String = ""): ViceLocalData {
        val n = label(name)
        val nick = nickname.trim().also { if (it.isNotEmpty()) label(it) }
        return write(read().let { data ->
            val existing = data.friends.singleOrNull { it.name == n }
            val friend = ViceFriend(n, nick.ifEmpty { existing?.nickname.orEmpty() }, existing?.favorite == true)
            data.copy(friends = (data.friends.filterNot { f -> f.name == n } + friend).takeLast(100))
        })
    }
    fun setFriendNickname(name: String, nickname: String): ViceLocalData {
        val nick = nickname.trim().also { if (it.isNotEmpty()) label(it) }
        return write(read().let { data ->
            require(data.friends.any { it.name == name }) { "Friend was not found" }
            data.copy(friends = data.friends.map { if (it.name == name) it.copy(nickname = nick) else it })
        })
    }
    fun setFriendFavorite(name: String, favorite: Boolean): ViceLocalData = write(read().let { data ->
        require(data.friends.any { it.name == name }) { "Friend was not found" }
        data.copy(friends = data.friends.map { if (it.name == name) it.copy(favorite = favorite) else it })
    })
    fun removeFriend(name: String) = write(read().let { it.copy(friends = it.friends.filterNot { f -> f.name == name }) })
    fun recordPlayer(name: String): ViceLocalData { val n = label(name); return write(read().let { it.copy(recentPlayers = (listOf(n) + it.recentPlayers).distinct().take(50)) }) }
    fun saveSession(id: String, name: String, now: Long): ViceLocalData {
        val canonical = ViceInvitation.sessionId(id)
        val sessionLabel = label(name)
        return write(read().let { data ->
            val kept = data.sessions.firstOrNull { it.id == canonical }?.favorite ?: false
            val session = ViceSession(canonical, sessionLabel, now, kept)
            data.copy(sessions = (listOf(session) + data.sessions.filterNot { it.id == canonical }).take(100))
        })
    }
    fun setSessionFavorite(id: String, favorite: Boolean): ViceLocalData = write(read().let { data ->
        val canonical = ViceInvitation.sessionId(id)
        require(data.sessions.any { it.id == canonical }) { "Session was not found" }
        data.copy(sessions = data.sessions.map { if (it.id == canonical) it.copy(favorite = favorite) else it })
    })
    fun removeSession(id: String) = write(read().let { it.copy(sessions = it.sessions.filterNot { s -> s.id == id }) })
    fun clearRecent() = write(read().copy(recentPlayers = emptyList()))
}

/** Future services must be opt-in. A local invitation must never cause a network request or join. */
interface ViceDirectoryService {
    suspend fun friends(): List<ViceFriend>
    suspend fun requestPrivateInvitation(friend: ViceFriend): String
}

sealed interface ViceConnectionStatus {
    data object Unavailable : ViceConnectionStatus
    data class Verified(val sessionId: String, val players: Int, val pingMs: Int?) : ViceConnectionStatus
}

enum class ViceConsoleOperation { HOST, JOIN, LEAVE, STATUS, CHAT }

/** Production code returns only Unavailable. A successful result is not defined here. */
sealed interface ViceOperationResult {
    data object Unavailable : ViceOperationResult
}

/** Future author-supported host, join, leave, status, and chat. No production adapter exists. */
interface ViceConsoleIntegration {
    val enabled: Boolean
    suspend fun host(sessionLabel: String): ViceOperationResult
    suspend fun join(sessionId: String): ViceOperationResult
    suspend fun leave(): ViceOperationResult
    suspend fun status(): ViceConnectionStatus
    suspend fun sendChat(text: String): ViceOperationResult
}

/** Shipped adapter. Every operation stays unavailable and no socket is opened. */
object UnavailableViceConsole : ViceConsoleIntegration {
    override val enabled = false
    override suspend fun host(sessionLabel: String) = ViceOperationResult.Unavailable
    override suspend fun join(sessionId: String): ViceOperationResult {
        ViceInvitation.sessionId(sessionId)
        return ViceOperationResult.Unavailable
    }
    override suspend fun leave() = ViceOperationResult.Unavailable
    override suspend fun status(): ViceConnectionStatus = ViceConnectionStatus.Unavailable
    override suspend fun sendChat(text: String) = ViceOperationResult.Unavailable
}
