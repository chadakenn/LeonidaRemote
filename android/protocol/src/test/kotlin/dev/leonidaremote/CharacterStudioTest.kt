package dev.leonidaremote.research

import org.junit.Assert.*
import org.junit.Test

class CharacterStudioTest {
    private val catalog = ShapeCatalog("a".repeat(64), listOf(
        ShapeGroup("Build", (0..38).map { ShapeItem("Shape $it", it < 37) })))
    @Test fun searchAndVisibility() {
        assertEquals(37, catalog.visibleGroups().sumOf { it.items.size })
        assertEquals(11, catalog.visibleGroups("Shape 1").sumOf { it.items.size })
        assertTrue(catalog.visibleGroups("Shape 38").isEmpty())
    }
    @Test fun variantsAndBounds() {
        val s = CharacterStudioDraft(catalog)
        s.selectDemoModel("adult-demo-a", mapOf("Shape 0" to 5, "Shape 1" to 1))
        assertEquals(mapOf("Shape 0" to 5), s.available())
        s.choose("Shape 0", 4)
        assertTrue(runCatching { s.choose("Shape 0", 5) }.isFailure)
        assertTrue(runCatching { s.choose("Shape 1", 0) }.isFailure)
        assertFalse(s.liveEnabled)
    }
    @Test fun restoreAndModelChange() {
        val s = CharacterStudioDraft(catalog)
        s.selectDemoModel("adult-demo-a", mapOf("Shape 0" to 5))
        s.choose("Shape 0", 4)
        val p = s.saveDraft("test")
        s.resetDraft(); assertTrue(s.choices().isEmpty())
        s.restoreDraft(p); assertEquals(mapOf("Shape 0" to 4), s.choices())
        s.selectDemoModel("adult-demo-b", mapOf("Shape 0" to 5))
        assertTrue(s.choices().isEmpty())
        assertTrue(runCatching { s.restoreDraft(p) }.isFailure)
    }
    @Test fun pinnedPreviewParses() {
        val text = java.io.File("../../profiles/body-shape-preview.json").readText()
        val catalog = parseShapeCatalog(text)
        assertEquals(37, catalog.visibleGroups().sumOf { it.items.size })
        assertEquals(39, catalog.groups.sumOf { it.items.size })
    }
}
