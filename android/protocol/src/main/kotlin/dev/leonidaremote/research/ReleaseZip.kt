package dev.leonidaremote.research

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Strict allowlist: no archive paths are used as local or remote destinations. */
class ReleaseZip internal constructor(
    val loader: ByteArray,
    val language: ByteArray?,
    val ignored: List<String>,
) {
    companion object {
        const val LANGUAGE_HASH = "d944f77e6119a945d15a6b618399d198f81167b26ebf193bb94a2e5da29f50d9"
        fun read(input: InputStream): ReleaseZip = parse(input, LeonidaBuild.V04B1_LOADER_SHA256, LANGUAGE_HASH)
        internal fun digest(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }

        internal fun parse(input: InputStream, loaderHash: String, languageHash: String): ReleaseZip {
            var loader: ByteArray? = null
            var language: ByteArray? = null
            val ignored = mutableListOf<String>()
            val names = mutableSetOf<String>()
            var total = 0L
            var count = 0
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(++count <= 64) { "Too many archive entries" }
                    val path = entry.name
                    val clean = path.trimEnd('/')
                    require(clean.length in 1..240 && !path.startsWith("/") && !path.contains('\\') &&
                        !path.contains(':') && !path.any { it.isISOControl() } &&
                        clean.split('/').none { it == "." || it == ".." || it.isEmpty() }) { "Unsafe ZIP entry" }
                    require(names.add(clean.lowercase(java.util.Locale.ROOT))) { "Duplicate ZIP entry" }
                    val name = clean.substringAfterLast('/')
                    val isLoader = !entry.isDirectory && name == SupportedRelease.filename
                    val isLanguage = !entry.isDirectory && name == "language.json"
                    val output = if (isLoader || isLanguage) ByteArrayOutputStream() else null
                    val limit = when { isLoader -> 9_000_000L; isLanguage -> 1_048_576L; else -> 64L * 1024 * 1024 }
                    val buffer = ByteArray(65536)
                    var size = 0L
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        size += n; total += n
                        require(size <= limit && total <= 128L * 1024 * 1024) { "ZIP exceeds unpacked size limit" }
                        output?.write(buffer, 0, n)
                    }
                    if (isLoader) {
                        require(loader == null) { "Multiple Leonida loaders" }
                        val bytes = output!!.toByteArray()
                        require(bytes.size >= 4 && bytes.copyOfRange(0, 4).contentEquals(byteArrayOf(0x7f, 0x45, 0x4c, 0x46)) &&
                            digest(bytes) == loaderHash) { "Loader does not match the original v0.4b1 release" }
                        loader = bytes
                    } else if (isLanguage) {
                        require(language == null) { "Multiple language files" }
                        val bytes = output!!.toByteArray()
                        require(digest(bytes) == languageHash) { "Language file differs from the original release template" }
                        language = bytes
                    } else if (!entry.isDirectory) ignored.add(clean)
                    zip.closeEntry()
                }
            }
            return ReleaseZip(loader ?: throw IllegalArgumentException("Original v0.4b1 loader not found in ZIP"), language, ignored.toList())
        }
    }
}
