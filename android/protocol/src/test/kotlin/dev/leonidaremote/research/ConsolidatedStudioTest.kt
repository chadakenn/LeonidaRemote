package dev.leonidaremote.research

import org.junit.Test
import org.junit.Assert.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ConsolidatedStudioTest {
    @Test fun animationRouteMustContainExactDescendants() {
        val root=B1AnimationNode(0,14,2,"root")
        val leaf=B1AnimationNode(14,0x12345678,0,"clip")
        assertTrue(validB1AnimationRoute(listOf(root,leaf)))
        assertFalse(validB1AnimationRoute(listOf(root,leaf.copy(id=16))))
        assertFalse(validB1AnimationRoute(listOf(root)))
    }

    @Test fun staticSlidersAreControlsButNotActions() {
        val step=B1MenuStep(0,1,0x63430,3,0x7aa22,"Slider")
        assertTrue(validB1ControlRoute(listOf(step)))
        assertFalse(validB1ActionRoute(listOf(step)))
        assertFalse(validB1ControlRoute(listOf(step.copy(header=5))))
    }

    @Test fun unnamedVehicleUsesExactHashNotDisplayName() {
        val categories=ByteBuffer.allocate(24*12).order(ByteOrder.LITTLE_ENDIAN)
        categories.putShort(0,0.toShort()); categories.putShort(2,1.toShort()); categories.putInt(4,1)
        val rows=ByteBuffer.allocate(327*16).order(ByteOrder.LITTLE_ENDIAN)
        rows.putInt(8,0x12345678)
        val labels=byteArrayOf(0,67,97,114,0)
        val target=B1StudioTarget(B1StudioKind.VEHICLE,0,0,0,"Resolved label","Car",0x12345678)
        validateB1StudioResource(target,categories.array(),rows.array(),labels)
        assertThrows(IllegalArgumentException::class.java) {
            validateB1StudioResource(target.copy(modelHash=0),categories.array(),rows.array(),labels)
        }
    }

    @Test fun wardrobeRootHasAllCategoriesInOriginalOrder() {
        val rows=outfitRootRows()
        assertEquals((0..13).toList(),rows.map { it.index })
        assertEquals(outfitCategoryNames,rows.drop(4).map { it.label })
        assertEquals(22,outfitMenuRoute().last().submenu)
        assertEquals(62,outfitMenuRoute(true).last().submenu)
    }
}
