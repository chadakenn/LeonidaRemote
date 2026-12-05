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

@Serializable data class ViceFriend(val name: String)
@Serializable data class ViceSession(val id: String, val label: String, val lastOpened: Long)
@Serializable data class ViceLocalData(val schemaVersion: Int = 1, val friends: List<ViceFriend> = emptyList(),
    val recentPlayers: List<String> = emptyList(), val sessions: List<ViceSession> = emptyList())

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
        it.friends.forEach { f -> require(label(f.name) == f.name) }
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
    fun addFriend(name: String): ViceLocalData { val n = label(name); return write(read().let { it.copy(friends = (it.friends + ViceFriend(n)).distinct().takeLast(100)) }) }
    fun removeFriend(name: String) = write(read().let { it.copy(friends = it.friends.filterNot { f -> f.name == name }) })
    fun recordPlayer(name: String): ViceLocalData { val n = label(name); return write(read().let { it.copy(recentPlayers = (listOf(n) + it.recentPlayers).distinct().take(50)) }) }
    fun saveSession(id: String, name: String, now: Long): ViceLocalData {
        val s = ViceSession(ViceInvitation.sessionId(id), label(name), now)
        return write(read().let { it.copy(sessions = (listOf(s) + it.sessions.filterNot { old -> old.id == s.id }).take(100)) })
    }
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

/** No production implementation until an author-supported interface and runtime identity are validated. */
interface ViceConsoleIntegration {
    suspend fun status(): ViceConnectionStatus
    suspend fun enterSessionId(id: String)
    suspend fun sendChat(text: String)
}
