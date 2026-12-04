package dev.leonidaremote

import dev.leonidaremote.compatibility.CompatibilityPackStore
import dev.leonidaremote.compatibility.CompatibilityPackVerifier
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

class CompatibilityPackTest {
    companion object {
        private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        private val other = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    }
    private val verifier = CompatibilityPackVerifier(mapOf("test" to pair.public))
    private val profile = """{"schemaVersion":1,"id":"synthetic-test","release":"test","loaderSha256":"${"a".repeat(64)}","loaderSize":64,"loaderVersion":"1.8","archiveSha256":"${"b".repeat(64)}","languageSha256":"${"c".repeat(64)}","reviewed":true,"commandAdapter":"none","resources":[],"capabilities":[]}"""

    private fun envelope(payload: ByteArray, keyId: String = "test", wrongKey: Boolean = false): ByteArray {
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(if (wrongKey) other.private else pair.private); update(payload); sign()
        }
        return JsonObject(mapOf("schemaVersion" to JsonPrimitive(1), "keyId" to JsonPrimitive(keyId),
            "payload" to JsonPrimitive(Base64.getEncoder().encodeToString(payload)),
            "signature" to JsonPrimitive(Base64.getEncoder().encodeToString(signature)))).toString().toByteArray()
    }
    private fun signed(version: Int = 1, profiles: String = profile, schema: Int = 1): ByteArray =
        envelope("""{"schemaVersion":$schema,"packVersion":$version,"profiles":[$profiles]}""".toByteArray())

    private fun rejected(block: () -> Unit) { assertTrue("Expected rejection", runCatching(block).isFailure) }
    private fun withStore(block: (File, CompatibilityPackStore) -> Unit) {
        val root = Files.createTempDirectory("compatibility-pack-test").toFile()
        try { block(root, CompatibilityPackStore(root, verifier)) } finally { root.deleteRecursively() }
    }

    @Test fun verifiesExactPayloadAndRejectsWrongOrUnknownKey() {
        assertEquals(1, verifier.verify(signed()).version)
        val payload = """{"schemaVersion":1,"packVersion":1,"profiles":[$profile]}""".toByteArray()
        rejected { verifier.verify(envelope(payload, wrongKey = true)) }
        rejected { verifier.verify(envelope(payload, keyId = "unknown")) }
        rejected { CompatibilityPackVerifier(emptyMap()).verify(signed()) }
    }

    @Test fun modifiedPayloadAndModifiedSignatureNeverActivate() {
        val original = Json.parseToJsonElement(signed().toString(Charsets.UTF_8)) as JsonObject
        val replacement = Base64.getEncoder().encodeToString("{}".toByteArray())
        rejected { verifier.verify(JsonObject(original + ("payload" to JsonPrimitive(replacement))).toString().toByteArray()) }
        rejected { verifier.verify(JsonObject(original + ("signature" to JsonPrimitive(Base64.getEncoder().encodeToString(ByteArray(256))))).toString().toByteArray()) }
    }

    @Test fun rejectsSchemaCandidatesDuplicateIdentitiesAndCodeFields() {
        rejected { verifier.verify(signed(schema = 2)) }
        rejected { verifier.verify(signed(version = 0)) }
        rejected { verifier.verify(signed(profiles = "")) }
        rejected { verifier.verify(signed(profiles = "$profile,$profile")) }
        rejected { verifier.verify(signed(profiles = profile.replace("\"reviewed\":true", "\"reviewed\":false"))) }
        rejected { verifier.verify(signed(profiles = profile.dropLast(1) + ",\"script\":\"run()\"}")) }
        rejected { verifier.verify(envelope("""{"schemaVersion":1,"packVersion":1,"profiles":[$profile],"code":"payload"}""".toByteArray())) }
    }

    @Test fun malformedOversizedAndInvalidUtf8AreRejected() {
        rejected { verifier.verify(byteArrayOf(0xc3.toByte(), 0x28)) }
        rejected { verifier.verify("[]".toByteArray()) }
        rejected { verifier.verify(ByteArray(CompatibilityPackVerifier.MAX_PACK_BYTES + 1)) }
        rejected { verifier.verify("""{"schemaVersion":1,"keyId":"test","payload":"!","signature":"!"}""".toByteArray()) }
        rejected { verifier.verify(envelope(byteArrayOf(0xc3.toByte(), 0x28))) }
    }

    @Test fun duplicateMembersIncludingEscapedNamesAndNestedProfilesAreRejected() {
        val payload = """{"schemaVersion":1,"packVersion":1,"profiles":[$profile]}"""
        rejected { verifier.verify(envelope(payload.replace("\"packVersion\":1", "\"packVersion\":7,\"packVersion\":1").toByteArray())) }
        rejected { verifier.verify(signed(profiles = profile.replace("\"reviewed\":true", "\"reviewed\":false,\"reviewed\":true"))) }
        rejected { verifier.verify(signed(profiles = profile.replace("\"reviewed\":true", "\"reviewed\":false,\"revi\\u0065wed\":true"))) }
        val envelopeText = envelope(payload.toByteArray()).toString(Charsets.UTF_8)
        rejected { verifier.verify(envelopeText.replace("\"schemaVersion\":1", "\"schemaVersion\":2,\"schemaVersion\":1").toByteArray()) }
    }

    @Test fun deeplyNestedJsonIsRejectedBeforeDecoderRecursion() {
        rejected { verifier.verify(envelope(("[".repeat(1000) + "0" + "]".repeat(1000)).toByteArray())) }
    }

    @Test fun offlineRestartReverifiesAndRollbackPreservesHighWaterVersion() = withStore { root, store ->
        assertNull(store.active())
        store.install(signed(1)); store.install(signed(2))
        val offline = CompatibilityPackStore(root, verifier)
        assertEquals(2, offline.active()?.version)
        assertEquals(1, offline.previous()?.version)
        assertEquals(1, offline.rollback().version)
        assertEquals(1, CompatibilityPackStore(root, verifier).active()?.version)
        assertEquals(2, offline.highestVersion())
        rejected { offline.install(signed(1)) }; rejected { offline.install(signed(2)) }
        assertEquals(3, offline.install(signed(3)).version)
    }

    @Test fun failedInstallKeepsCurrentAndUnreferencedInterruptedCacheIsIgnored() = withStore { root, store ->
        store.install(signed(1))
        val index = File(root, "index.json").readBytes()
        rejected { store.install("corrupt".toByteArray()) }
        assertArrayEquals(index, File(root, "index.json").readBytes())
        File(root, "compat-interrupted.tmp").writeBytes(signed(99))
        File(root, "${"f".repeat(64)}.json").writeBytes(signed(99))
        assertEquals(1, CompatibilityPackStore(root, verifier).active()?.version)
        assertEquals(1, store.highestVersion())
    }

    @Test fun damagedActiveFallsBackToReverifiedPrevious() = withStore { root, store ->
        store.install(signed(1)); val current = store.install(signed(2))
        File(root, "${current.digest}.json").writeText("corrupt")
        assertEquals(1, CompatibilityPackStore(root, verifier).active()?.version)
        assertEquals(2, store.highestVersion())
        assertEquals(1, store.rollback().version)
        assertEquals(1, store.active()?.version)
    }

    @Test fun modifiedCacheIndexFailsClosedWithoutOverwriting() = withStore { root, store ->
        store.install(signed(1))
        File(root, "index.json").writeText("""{"schemaVersion":1,"active":"../outside","highestVersion":1}""")
        val damaged = File(root, "index.json").readBytes()
        rejected { store.active() }; rejected { store.install(signed(2)) }
        assertArrayEquals(damaged, File(root, "index.json").readBytes())
    }

    @Test fun duplicateIndexMembersFailClosedAndPreserveEvidence() = withStore { root, store ->
        store.install(signed(1))
        val index = File(root, "index.json")
        index.writeText(index.readText().dropLast(1) + ",\"highestVersion\":1}")
        val damaged = index.readBytes()
        rejected { store.active() }; rejected { store.highestVersion() }; rejected { store.install(signed(2)) }
        assertArrayEquals(damaged, index.readBytes())
    }

    @Test fun preparedPackMatchesPinnedMaintainerKeyAndReviewedBuiltInReleases() {
        val publicBytes = requireNotNull(javaClass.getResourceAsStream("/compatibility/maintainer-2026-public.der")).use { it.readBytes() }
        val public = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(publicBytes))
        val root = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "compatibility/packs/compatibility-pack.json").isFile }
        assertNotNull("Prepared compatibility pack must be present in the source checkout", root)
        val verified = CompatibilityPackVerifier(mapOf("maintainer-2026" to public))
            .verify(File(root, "compatibility/packs/compatibility-pack.json").readBytes())
        assertEquals(1, verified.version)
        assertEquals(setOf("v0.4b1", "v0.5b"), verified.profiles.map { it.release }.toSet())
        assertTrue(verified.profiles.all { it.reviewed })
        assertEquals("none", verified.profiles.single { it.release == "v0.5b" }.commandAdapter)
    }

    @Test fun preparedV2PackCarriesReviewedRevisionAndCannotBeShadowedByCachedV1() {
        val root=generateSequence(File(System.getProperty("user.dir")).absoluteFile) {it.parentFile}
            .first {File(it,"compatibility/packs/v2/compatibility-pack.json").isFile}
        val trusted=CompatibilityPackVerifier(dev.leonidaremote.compatibility.CompatibilityPackKeys.trusted())
        val current=trusted.verify(File(root,"compatibility/packs/v2/compatibility-pack.json").readBytes())
        assertEquals(2,current.version)
        val profile=current.profiles.single {it.release=="v0.5b"}
        assertEquals(2,profile.revision)
        assertTrue(dev.leonidaremote.compatibility.CompatibilityProfiles.builtIn.single {it.release=="v0.5b"}.revision > profile.revision)
        assertTrue(dev.leonidaremote.compatibility.CapabilityRegistry(profile).canBrowse("catalog.vehicle_parts"))
        assertTrue(dev.leonidaremote.compatibility.CapabilityRegistry(profile).canBrowse("player.library"))
        val old=trusted.verify(File(root,"compatibility/packs/compatibility-pack.json").readBytes())
        val selected=dev.leonidaremote.compatibility.CompatibilityProfiles.merge(old.profiles,current.profiles).single {it.release=="v0.5b"}
        assertEquals(profile,selected)
    }

    @Test fun preparedV3PackMatchesCompiledAdapterAndPreservesNewBundledSupportAfterRollback() {
        val root=generateSequence(File(System.getProperty("user.dir")).absoluteFile) {it.parentFile}
            .first {File(it,"compatibility/packs/v3/compatibility-pack.json").isFile}
        val trusted=CompatibilityPackVerifier(dev.leonidaremote.compatibility.CompatibilityPackKeys.trusted())
        val current=trusted.verify(File(root,"compatibility/packs/v3/compatibility-pack.json").readBytes())
        assertEquals(3,current.version)
        val profile=current.profiles.single {it.release=="v0.5b"}
        assertEquals(3,profile.revision)
        assertEquals("v05-basic",profile.commandAdapter)
        assertEquals(dev.leonidaremote.compatibility.CompatibilityProfiles.builtIn.single {it.release=="v0.5b"},profile)
        dev.leonidaremote.research.V05Setting.entries.forEach {
            dev.leonidaremote.compatibility.CapabilityRegistry(profile).requireCommand(it.feature,profile.loaderSha256)
        }
        val old=trusted.verify(File(root,"compatibility/packs/v2/compatibility-pack.json").readBytes())
        assertEquals(profile,dev.leonidaremote.compatibility.CompatibilityProfiles.merge(old.profiles,current.profiles)
            .single {it.release=="v0.5b"})
    }
}
