package dev.leonidaremote.research

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.UUID

/** Only config.json, its uniquely named backup and staging file are touched. */
interface ConfigFiles {
    fun read(path: String): ByteArray
    fun store(path: String, bytes: ByteArray)
    fun rename(from: String, to: String)
}

object ConfigTransfer {
    const val PATH = "/data/leonida/config.json"
    fun decode(bytes: ByteArray): SavedSettings {
        require(bytes.size <= SavedSettings.MAX_BYTES) { "Config exceeds size limit" }
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        return SavedSettings.parse(text)
    }

    private fun checked(path: String): String = path.also {
        require(it in setOf(PATH, "/data/leonida/config/config.json")) { "Unreviewed config path" }
    }
    fun read(files: ConfigFiles, path: String = PATH): ByteArray = files.read(checked(path)).also { decode(it) }

    /** A backup is verified before the replacement; never delete the current file.
     * Caller must explicitly confirm the game is closed. FTP has no compare-and-swap;
     * this is a best-effort stale-file check, not a lock against concurrent writers.
     */
    fun replace(files: ConfigFiles, baseline: ByteArray, draft: SavedSettings, path: String = PATH): String {
        checked(path)
        val original = decode(baseline)
        require(files.read(path).contentEquals(baseline)) { "Console config changed. Read it again before saving." }
        val output = draft.withUnknownFrom(original).export().toByteArray(Charsets.UTF_8)
        decode(output)
        val id = UUID.randomUUID().toString()
        val backup = "$path.leonidaremote-$id.bak"
        val temp = "$path.leonidaremote-$id.tmp"
        files.store(backup, baseline)
        require(files.read(backup).contentEquals(baseline)) { "Backup verification failed. Config was not replaced." }
        files.store(temp, output)
        require(files.read(temp).contentEquals(output)) { "Staged config verification failed. Config was not replaced." }
        require(files.read(path).contentEquals(baseline)) { "Console config changed during staging. Config was not replaced." }
        try {
            files.rename(temp, path)
            require(files.read(path).contentEquals(output)) { "Readback did not match" }
        } catch (e: Exception) {
            throw IllegalStateException("Replacement not confirmed. Check console before retrying. Backup: $backup", e)
        }
        return backup
    }
}
