package dev.leonidaremote

import android.content.Context
import dev.leonidaremote.research.ConfigFiles
import dev.leonidaremote.research.ConfigTransfer
import dev.leonidaremote.research.SavedSettings
import dev.leonidaremote.community.CommunityKind
import dev.leonidaremote.community.CommunityRemoteFiles
import dev.leonidaremote.community.CommunityTransfer
import dev.leonidaremote.community.CommunityTransferResult
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Duration

/** Explicit, private-LAN FTP connection. No automatic login scans or payload starts. */
internal object ConsoleConfigFtp {
    fun installCommunity(context: Context, host: String, port: Int, bytes: ByteArray, sha256: String,
                         kind: CommunityKind): CommunityTransferResult {
        require(port == 2121) { "Community XML transfer requires the documented ftpsrv service on port 2121" }
        return withFtp(context, host, port) { ftp ->
        val remote = object : CommunityRemoteFiles {
            private fun full(directory: String, name: String): String {
                require(directory == "/data/leonida/xml/${kind.directory}") { "Unsupported community destination" }
                require(name.matches(Regex("[A-Za-z0-9._-]{1,100}")) && name != "." && name != "..") { "Invalid remote filename" }
                return "$directory/$name"
            }
            override fun ensureDirectory(path: String) {
                require(path == "/data/leonida/xml/${kind.directory}") { "Unsupported community destination" }
                require(ftp.changeWorkingDirectory("/")) { "FTP root is unavailable" }
                var current = ""
                for (segment in path.split('/').filter(String::isNotEmpty)) {
                    current += "/$segment"
                    if (!ftp.changeWorkingDirectory(current)) {
                        val created = ftp.makeDirectory(current)
                        require(created || ftp.changeWorkingDirectory(current)) { "Cannot access documented XML folder $current" }
                        require(ftp.changeWorkingDirectory(current)) { "Cannot access documented XML folder $current" }
                    }
                }
            }
            override fun listEntries(path: String): List<CommunityRemoteFiles.Entry> {
                require(path == "/data/leonida/xml/${kind.directory}") { "Unsupported community destination" }
                val listing = ftp.listFiles(path)
                require(org.apache.commons.net.ftp.FTPReply.isPositiveCompletion(ftp.replyCode)) { "Cannot verify the PS5 destination; no file was changed" }
                return listing.filter { it.name.isNotEmpty() && it.name != "." && it.name != ".." }
                    .map { CommunityRemoteFiles.Entry(it.name, it.isFile && !it.isSymbolicLink) }
            }
            override fun store(path: String, name: String, content: ByteArray): Boolean =
                ftp.storeFile(full(path, name), ByteArrayInputStream(content))
            override fun read(path: String, name: String, maximumBytes: Int): ByteArray? {
                val input = ftp.retrieveFileStream(full(path, name)) ?: error("Cannot read back the staged XML")
                val output = ByteArrayOutputStream()
                input.use {
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = it.read(buffer)
                        if (count < 0) break
                        require(output.size() + count <= maximumBytes) { "Remote XML exceeds the verified size limit" }
                        output.write(buffer, 0, count)
                    }
                }
                require(ftp.completePendingCommand()) { "FTP readback did not complete" }
                return output.toByteArray()
            }
            override fun rename(path: String, from: String, to: String): Boolean = ftp.rename(full(path, from), full(path, to))
            override fun delete(path: String, name: String): Boolean = ftp.deleteFile(full(path, name))
        }
        CommunityTransfer.install(bytes, sha256, kind, remote)
        }
    }

    fun <T> playerLibrary(context: Context, host: String, port: Int,
                          action: (dev.leonidaremote.compatibility.PlayerLibraryFiles) -> T): T = withFtp(context, host, port) { ftp ->
        val directory = dev.leonidaremote.compatibility.LeonidaPlayer.DIRECTORY
        require(ftp.changeWorkingDirectory(directory)) { "Start the original Leonida Player once to create its music folder" }
        val files = object : dev.leonidaremote.compatibility.PlayerLibraryFiles {
            private fun safe(name: String): String {
                require(name.length in 1..140 && name.none { it == '/' || it == '\\' || it == ':' || it.isISOControl() } && !name.contains(".."))
                return "$directory/$name"
            }
            override fun list() = ftp.listFiles(directory).filter { it.isFile && !it.isSymbolicLink }
                .map { dev.leonidaremote.compatibility.PlayerTrack(it.name, it.size) }
            override fun store(filename: String, source: dev.leonidaremote.loader.ByteSource) {
                require(filename.startsWith('.') && filename.endsWith(".upload"))
                source.openStream().use { require(ftp.storeFile(safe(filename), it)) { "Song staging failed" } }
            }
            override fun read(filename: String): java.io.InputStream {
                val stream = ftp.retrieveFileStream(safe(filename)) ?: error("Cannot verify staged song")
                return object : java.io.FilterInputStream(stream) {
                    override fun close() { super.close(); require(ftp.completePendingCommand()) { "Song verification download incomplete" } }
                }
            }
            override fun rename(from: String, to: String) {
                require(from.startsWith('.') && from.endsWith(".upload") && dev.leonidaremote.compatibility.LeonidaPlayer.acceptsName(to))
                require(ftp.rename(safe(from), safe(to))) { "Song rename failed" }
            }
            override fun removeStaging(filename: String) {
                require(filename.startsWith('.') && filename.endsWith(".upload"))
                ftp.deleteFile(safe(filename))
            }
        }
        action(files)
    }

    private fun <T> withFtp(context: Context, host: String, port: Int, action: (FTPClient) -> T): T {
        require(port == 1337 || port == 2121) { "Select etaHEN or ftpsrv" }
        val wifi = ManagerLan.wifi(context) ?: error("Connect to PS5 Wi-Fi first")
        require(ManagerLan.onSubnet(context, host)) { "Console must be on your local Wi-Fi subnet" }
        val ftp = FTPClient()
        ftp.setSocketFactory(wifi.network.socketFactory)
        ftp.connectTimeout = 4000
        ftp.defaultTimeout = 6000
        ftp.setDataTimeout(Duration.ofSeconds(8))
        // Ignore host supplied in PASV reply; connect to control peer only.
        ftp.setIpAddressFromPasvResponse(false)
        ftp.setRemoteVerificationEnabled(true)
        try {
            ftp.connect(host, port)
            ftp.soTimeout = 6000
            require(FTPReply.isPositiveCompletion(ftp.replyCode)) { "FTP connection rejected" }
            require(ftp.login("anonymous", "anonymous")) { "FTP login failed" }
            ftp.enterLocalPassiveMode()
            require(ftp.setFileType(FTP.BINARY_FILE_TYPE)) { "FTP binary mode refused" }
            return action(ftp)
        } finally {
            if (ftp.isConnected) runCatching { ftp.disconnect() }
        }
    }

    private fun <T> session(context: Context, host: String, port: Int, action: (ConfigFiles) -> T): T =
        withFtp(context, host, port) { ftp ->
            val remote = object : ConfigFiles {
                override fun read(path: String): ByteArray {
                    val input = ftp.retrieveFileStream(path) ?: error("Cannot read $path. Save settings in the original menu first.")
                    val data = input.use {
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val n = it.read(buffer)
                            if (n < 0) break
                            require(out.size() + n <= SavedSettings.MAX_BYTES) { "Console file exceeds limit" }
                            out.write(buffer, 0, n)
                        }
                        out.toByteArray()
                    }
                    require(ftp.completePendingCommand()) { "FTP download incomplete" }
                    return data
                }
                override fun store(path: String, bytes: ByteArray) {
                    require(ftp.storeFile(path, ByteArrayInputStream(bytes))) { "FTP staging or backup failed" }
                }
                override fun rename(from: String, to: String) {
                    require(ftp.rename(from, to)) { "FTP server refused replacement" }
                }
            }
            action(remote)
        }

    /** Install the original language template only when absent. Game must be closed.
     * Never touches config.json or the crash marker. FTP is not a transaction lock.
     */
    fun installLanguageIfMissing(context: Context, host: String, port: Int, bytes: ByteArray, profile: dev.leonidaremote.compatibility.CompatibilityProfile): String =
        withFtp(context, host, port) { ftp ->
            require(bytes.size in 1..1_048_576) { "Invalid language template size" }
            val directory = dev.leonidaremote.compatibility.ReleasePaths.languageDirectory(profile)
            if (!ftp.changeWorkingDirectory(directory)) {
                directory.split('/').filter { it.isNotEmpty() }.fold("") { parent, child ->
                    val next = "$parent/$child"
                    if (!ftp.changeWorkingDirectory(next)) require(ftp.makeDirectory(next) && ftp.changeWorkingDirectory(next)) { "Cannot access $next" }
                    next
                }
            }
            fun absent(): Boolean {
                val listing = ftp.listFiles()
                require(FTPReply.isPositiveCompletion(ftp.replyCode)) { "Cannot verify whether language.json already exists" }
                if (listing.any { it.name.equals("language.json", ignoreCase = true) }) return false
                // A translated legacy file is owned by the original loader's migration.
                // Installing a blank template into lang/ could otherwise shadow that work.
                if (directory == "/data/leonida/lang") {
                    val legacy = ftp.listFiles("/data/leonida")
                    require(FTPReply.isPositiveCompletion(ftp.replyCode)) { "Cannot verify the legacy translation; template was not installed" }
                    if (legacy.any { it.name.equals("language.json", ignoreCase = true) }) return false
                }
                return true
            }
            fun matches(name: String): Boolean {
                val input = ftp.retrieveFileStream(name) ?: return false
                val actual = input.use {
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = it.read(buffer)
                        if (n < 0) break
                        require(out.size() + n <= 1_048_576) { "Language readback exceeds limit" }
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
                return ftp.completePendingCommand() && actual.contentEquals(bytes)
            }
            if (!absent()) return@withFtp "Existing language.json in the current or legacy folder preserved. The original loader owns migration."
            val temp = ".leonidaremote-language-${java.util.UUID.randomUUID()}.tmp"
            require(ftp.storeFile(temp, ByteArrayInputStream(bytes))) { "Language staging failed" }
            require(matches(temp)) { "Language staging could not be verified" }
            if (!absent()) return@withFtp "Existing language.json preserved. Staged template left at $directory/$temp."
            require(ftp.rename(temp, "language.json")) { "Language installation not confirmed; staged file remains" }
            require(matches("language.json")) { "Language installation readback failed; check the PS5 before retrying" }
            "Language template installed and read back at $directory/language.json."
        }

    fun read(context: Context, host: String, port: Int, path: String = ConfigTransfer.PATH): ByteArray =
        session(context, host, port) { ConfigTransfer.read(it, path) }

    fun replace(context: Context, host: String, port: Int, baseline: ByteArray, draft: SavedSettings, path: String = ConfigTransfer.PATH): String =
        session(context, host, port) { ConfigTransfer.replace(it, baseline, draft, path) }
}
