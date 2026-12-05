package dev.leonidaremote

import dev.leonidaremote.compatibility.CapabilityRegistry
import dev.leonidaremote.compatibility.CompatibilityProfile
import dev.leonidaremote.compatibility.CompatibilityProfiles
import dev.leonidaremote.research.ReleaseInstallation
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V06BoundaryTest {
    private fun rejected(block: () -> Unit) {
        val error = runCatching(block).exceptionOrNull()
        assertTrue("Expected rejection but got $error", error is IllegalArgumentException)
    }

    private fun candidate(): File {
        var dir = File(System.getProperty("user.dir")).absoluteFile
        for (step in 0 until 6) {
            val file = File(dir, "compatibility/candidates/leonida-v0.6.unreviewed.json")
            if (file.isFile) return file
            dir = dir.parentFile ?: break
        }
        error("v0.6 candidate was not found from ${System.getProperty("user.dir")}")
    }

    @Test fun unreviewedV06CandidateCannotInstallOrRunCommands() {
        val profile = CompatibilityProfiles.parse(candidate().readText())
        val previous = CompatibilityProfiles.builtIn.single { it.release == "v0.5b" }
        assertEquals(setOf("v0.4b1", "v0.5b"), CompatibilityProfiles.builtIn.map { it.release }.toSet())
        assertFalse(profile.reviewed)
        assertEquals("none", profile.commandAdapter)
        assertEquals("v0.6", profile.release)
        assertEquals("1.9", profile.loaderVersion)
        assertEquals(15_808_504, profile.loaderSize)
        assertTrue(profile.loaderSize <= CompatibilityProfile.MAX_LOADER_SIZE)
        assertEquals(968_712, CompatibilityProfile.MAX_LOADER_SIZE - profile.loaderSize)
        assertEquals("c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0", profile.loaderSha256)
        assertNull(CompatibilityProfiles.detect(profile.loaderSha256))
        assertFalse(javaClass.getResourceAsStream("/compatibility/profiles.json")!!.bufferedReader().use { it.readText() }
            .contains(profile.loaderSha256))
        assertEquals(setOf("animations", "data", "objects"), profile.resources.map { it.id }.toSet())
        profile.resources.forEach { resource ->
            val known = previous.resources.single { it.id == resource.id }
            assertEquals(known.sha256, resource.sha256)
            assertEquals(known.size, resource.size)
            assertNotEquals(known.offset, resource.offset)
        }
        assertTrue(profile.capabilities.all { it.status == "unsupported" || it.status == "review_required" })
        assertEquals("review_required", profile.capabilities.single { it.id == "command.direct" }.status)
        assertEquals("review_required", profile.capabilities.single { it.id == "catalog.ipl" }.status)
        assertTrue(profile.capabilities.single { it.id == "catalog.ipl" }.reason.contains("1729"))
        assertTrue(profile.capabilities.single { it.id == "catalog.ipl" }.reason.contains("1689"))
        assertTrue(profile.capabilities.single { it.id == "catalog.ipl" }.reason.contains("40 exact duplicate rows"))
        assertFalse(candidate().readText().contains("Street"))
        rejected { ReleaseInstallation.filename(profile) }
        rejected { ReleaseInstallation.filename(profile.copy(reviewed = true)) }
        rejected { CapabilityRegistry(profile).requireCommand("command.direct", profile.loaderSha256) }
        rejected { CapabilityRegistry(profile.copy(reviewed = true)).requireCommand("command.direct", profile.loaderSha256) }
    }
}
