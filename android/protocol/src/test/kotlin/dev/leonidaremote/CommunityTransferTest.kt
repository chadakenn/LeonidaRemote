package dev.leonidaremote

import dev.leonidaremote.community.CommunityKind
import dev.leonidaremote.community.CommunityRemoteFiles
import dev.leonidaremote.community.CommunityTransfer
import dev.leonidaremote.community.CommunityTransferStatus
import dev.leonidaremote.community.CommunityXml
import dev.leonidaremote.loader.sha256Hex
import org.junit.Assert.*
import org.junit.Test

class CommunityTransferTest {
    private class FakeRemote : CommunityRemoteFiles {
        val files = linkedMapOf<Pair<String, String>, ByteArray>()
        val reserved = linkedMapOf<Pair<String, String>, Boolean>()
        val directories = mutableSetOf<String>()
        var corruptStore = false
        var interruptStore = false
        var refuseRename = false
        var listCalls = 0
        var createTargetAfterInitialList: String? = null
        val bytesForRacingTarget = byteArrayOf(4, 2, 4, 2)
        override fun ensureDirectory(path: String) { directories += path }
        override fun listEntries(path: String): List<CommunityRemoteFiles.Entry> {
            listCalls++
            if (listCalls == 2) createTargetAfterInitialList?.let { files.putIfAbsent(path to it, bytesForRacingTarget.copyOf()) }
            return (files.keys.filter { it.first == path }.map { it.second to true } +
                reserved.keys.filter { it.first == path }.map { it.second to reserved.getValue(path to it.second) })
                .map { CommunityRemoteFiles.Entry(it.first, it.second) }
        }
        override fun store(path: String, name: String, bytes: ByteArray): Boolean {
            val key = path to name
            if (key in files || key in reserved) return false
            files[key] = if (corruptStore) bytes.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() } else bytes.copyOf()
            if (interruptStore) throw java.io.IOException("Synthetic interrupted upload")
            return true
        }
        override fun read(path: String, name: String, maximumBytes: Int): ByteArray? = files[path to name]
            ?.takeIf { it.size <= maximumBytes }?.copyOf()
        override fun rename(path: String, from: String, to: String): Boolean {
            if (refuseRename) return false
            val source = path to from
            val destination = path to to
            if (destination in files || destination in reserved) return false
            files[destination] = files.remove(source) ?: return false
            return true
        }
        override fun delete(path: String, name: String): Boolean = files.remove(path to name) != null
    }

    private val xml = "<Favorites><Model hash=\"1\"/></Favorites>".toByteArray()
    private val preview by lazy { CommunityXml.read(xml.inputStream()) }

    @Test fun installsOnlyAfterStagingReadbackAndPreservesBytes() {
        val remote = FakeRemote()
        val result = CommunityTransfer.install(xml, preview.sha256, CommunityKind.MODELS, remote, "a".repeat(32))
        assertEquals(CommunityTransferStatus.INSTALLED, result.status)
        assertEquals("/data/leonida/xml/favorites/${result.path.substringAfterLast('/')}", result.path)
        assertArrayEquals(xml, remote.files[result.path.substringBeforeLast('/') to result.path.substringAfterLast('/')])
        assertTrue(remote.files.keys.none { it.second.endsWith(".tmp") })
    }

    @Test fun identicalDestinationIsIdempotentAndNeverUploadsAgain() {
        val remote = FakeRemote()
        val first = CommunityTransfer.install(xml, preview.sha256, CommunityKind.MODELS, remote, "b".repeat(32))
        val second = CommunityTransfer.install(xml, preview.sha256, CommunityKind.MODELS, remote, "c".repeat(32))
        assertEquals(CommunityTransferStatus.ALREADY_INSTALLED, second.status)
        assertEquals(first.path, second.path)
        assertEquals(1, remote.files.keys.count { it.second.endsWith(".xml") })
    }

    @Test fun conflictingDestinationUsesNewNameWithoutOverwritingExistingFile() {
        val remote = FakeRemote()
        val path = "/data/leonida/xml/favorites"
        val original = "keep existing bytes".toByteArray()
        val firstName = "LR-${preview.sha256.take(16)}.xml"
        remote.files[path to firstName] = original.copyOf()
        val result = CommunityTransfer.install(xml, preview.sha256, CommunityKind.MODELS, remote, "d".repeat(32))
        assertTrue(result.path.endsWith("-1.xml"))
        assertArrayEquals(original, remote.files[path to firstName])
        assertArrayEquals(xml, remote.files[path to result.path.substringAfterLast('/')])
    }

    @Test fun stagedHashMismatchDoesNotPublishFinalXml() {
        val remote = FakeRemote().also { it.corruptStore = true }
        assertTrue(runCatching { CommunityTransfer.install(xml, preview.sha256, CommunityKind.MODELS, remote, "e".repeat(32)) }.isFailure)
        assertTrue(remote.files.keys.none { it.second.endsWith(".xml") })
        assertTrue(remote.files.keys.none { it.second.endsWith(".tmp") })
    }

    @Test fun destinationAppearingDuringTransferIsPreserved() {
        val remote = FakeRemote()
        val path = "/data/leonida/xml/favorites"
        val name = "LR-${preview.sha256.take(16)}.xml"
        remote.createTargetAfterInitialList = name
        assertTrue(runCatching { CommunityTransfer.install(xml, preview.sha256, CommunityKind.MODELS, remote, "f".repeat(32)) }.isFailure)
        assertArrayEquals(remote.bytesForRacingTarget, remote.files[path to name])
    }

    @Test fun originalFolderCapacityIsEnforcedWithoutRemovingExistingFiles() {
        val remote = FakeRemote()
        val path = "/data/leonida/xml/favorites"
        repeat(200) { index -> remote.files[path to "existing-$index.xml"] = byteArrayOf(index.toByte()) }
        val snapshot = remote.files.mapValues { it.value.copyOf() }
        assertTrue(runCatching { CommunityTransfer.install(xml, preview.sha256, CommunityKind.MODELS, remote, "1".repeat(32)) }.isFailure)
        assertEquals(snapshot.keys, remote.files.keys)
        snapshot.forEach { (key, bytes) -> assertArrayEquals(bytes, remote.files[key]) }
    }

    @Test fun changedLocalBytesAndWrongTypeAreRejectedBeforeFtp() {
        val remote = FakeRemote()
        assertTrue(runCatching { CommunityTransfer.install(xml + byteArrayOf(0), preview.sha256, CommunityKind.MODELS, remote) }.isFailure)
        assertTrue(runCatching { CommunityTransfer.install(xml, preview.sha256, CommunityKind.OUTFIT, remote) }.isFailure)
        assertTrue(remote.directories.isEmpty())
        assertEquals(sha256Hex(xml), preview.sha256)
    }

    @Test fun interruptedUploadAndRefusedRenameNeverPublishXmlOrDeleteExistingFiles() {
        for (interrupt in listOf(true, false)) {
            val remote = FakeRemote().also { it.interruptStore = interrupt; it.refuseRename = !interrupt }
            val key = "/data/leonida/xml/favorites" to "existing.xml"
            remote.files[key] = byteArrayOf(7, 8)
            assertTrue(runCatching { CommunityTransfer.install(xml, preview.sha256, CommunityKind.MODELS, remote) }.isFailure)
            assertEquals(setOf(key), remote.files.keys)
            assertArrayEquals(byteArrayOf(7, 8), remote.files[key])
        }
    }

    @Test fun directoryOrSymbolicLinkReservesTheDestinationName() {
        val remote = FakeRemote()
        val key = "/data/leonida/xml/favorites" to "LR-${preview.sha256.take(16)}.xml"
        remote.reserved[key] = false
        val result = CommunityTransfer.install(xml, preview.sha256, CommunityKind.MODELS, remote)
        assertTrue(result.path.endsWith("-1.xml"))
        assertEquals(false, remote.reserved[key])
        assertFalse(remote.files.containsKey(key))
    }
}
