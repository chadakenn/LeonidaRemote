package dev.leonidaremote

import dev.leonidaremote.research.CommunityXml
import org.junit.Assert.*
import org.junit.Test

class CommunityXmlTest {
    private fun parse(text: String) = CommunityXml.parse(text.toByteArray(Charsets.UTF_8))
    private fun rejected(block: () -> Unit) {
        val error = runCatching(block).exceptionOrNull()
        assertTrue("Expected IllegalArgumentException but got $error", error is IllegalArgumentException)
    }

    @Test fun outfitGarageAndFavoritesExtractMetadata() {
        val outfit = parse("""
            <?xml version="1.0" encoding="UTF-8"?>
            <!-- Leonida Outfit. Share it: copy this file into /data/leonida/xml/outfits/ -->
            <Outfit version="1" name="Beach day" author="AlexZero" model="0x3907B800D6180FB1" base="0x1A2B3C4D">
              <Item hash="0x12345678" variant="0x9ABCDEF0"/>
              <Item hash="0x0BADF00D" variant="0x00000000"/>
              <Item hash="0xF0F10001"/>
              <Note>ignored</Note>
            </Outfit>
        """.trimIndent()) as CommunityXml.Document.Outfit
        assertEquals("Beach day", outfit.name)
        assertEquals("AlexZero", outfit.author)
        assertEquals(0x3907B800D6180FB1uL, outfit.model)
        assertEquals(0x1A2B3C4DuL, outfit.base)
        assertEquals(3, outfit.entries)
        assertEquals(0x9ABCDEF0uL, outfit.items[0].variant)
        assertEquals(0uL, outfit.items[1].variant)
        assertFalse(outfit.items[0].tagMap)
        assertTrue(outfit.items[2].tagMap)

        val garage = parse("""
            <Vehicle version="1" name="Komodo GT" author="A &amp; B" model="0012" neon="2">
              <Part hash="0x12345678"/>
              <Part hash="0xFEEC00FA"/>
            </Vehicle>
        """.trimIndent()) as CommunityXml.Document.Garage
        assertEquals("Komodo GT", garage.name)
        assertEquals("A & B", garage.author)
        assertEquals(12uL, garage.model)
        assertEquals(2, garage.neon)
        assertFalse(garage.parts[0].handling)
        assertTrue(garage.parts[1].handling)
        assertEquals(0xFEEC00FAuL, garage.parts[1].hash)

        val favorites = parse("""
            <Favorites name="Gang members" author="AlexZero">
              <Model hash="0X10"/>
            </Favorites>
        """.trimIndent()) as CommunityXml.Document.Favorites
        assertEquals(16uL, favorites.models.single())
        assertEquals(1, favorites.entries)
    }

    @Test fun spoonerMapAndVehicleBuildKeepAttachmentsAndIgnoreUnknownElements() {
        val map = parse("""
            <SpoonerPlacements version="1" name="Ramp park" author="AlexZero">
              <ReferenceCoords><X>-1155.7462</X><Y>-127.0007</Y><Z>2.0410</Z></ReferenceCoords>
              <Placement>
                <ModelHash>0x54FB846B4B7D7821</ModelHash>
                <Type>3</Type>
                <HashName>Bike_ramp</HashName>
                <InitialHandle>2</InitialHandle>
                <FrozenPos>true</FrozenPos>
                <Scale>1.50</Scale>
                <PositionRotation><X>-1150.2</X><Y>-130.0</Y><Z>1.1</Z><Pitch>0</Pitch><Roll>0</Roll><Yaw>90</Yaw></PositionRotation>
                <Attachment isAttached="false"/>
                <Dynamic>ignored</Dynamic>
                <BoneIndex>0</BoneIndex>
              </Placement>
              <Placement>
                <ModelHash>0x1</ModelHash>
                <Type>3</Type>
                <InitialHandle>3</InitialHandle>
                <Attachment isAttached="true">
                  <AttachedTo>02</AttachedTo>
                  <X>-0.6</X><Y>1.2</Y><Z>1.2</Z><Pitch>20</Pitch><Roll>0</Roll><Yaw>45</Yaw>
                </Attachment>
              </Placement>
            </SpoonerPlacements>
        """.trimIndent()) as CommunityXml.Document.Map
        assertEquals(-1155.7462, map.x!!, 0.0001)
        assertEquals(2, map.entries)
        assertEquals("Bike_ramp", map.placements[0].hashName)
        assertTrue(map.placements[0].frozen)
        assertTrue(map.placements[0].visible)
        assertEquals(1.5, map.placements[0].scale, 0.0001)
        assertEquals(90.0, map.placements[0].yaw, 0.0001)
        assertFalse(map.placements[0].attached)
        assertEquals(2L, map.placements[1].attachedTo?.toLong())
        assertEquals(-0.6, map.placements[1].offsetX, 0.0001)
        assertEquals(45.0, map.placements[1].offsetYaw, 0.0001)

        val build = parse("""
            <Vehicle version="1" name="Ramp truck" author="AlexZero">
              <ModelHash>0x81BDC927EE9C8D03</ModelHash>
              <Type>2</Type>
              <InitialHandle>1</InitialHandle>
              <PlayerInvisible>true</PlayerInvisible>
              <PlayerAlpha>40</PlayerAlpha>
              <VehicleProperties neon="0">
                <Part hash="0x12345678"/>
                <Part hash="0xFEEC00FA"/>
              </VehicleProperties>
              <SpoonerAttachments>
                <Attachment>
                  <ModelHash>0x54FB846B4B7D7821</ModelHash>
                  <Type>3</Type>
                  <HashName>Bike_ramp</HashName>
                  <InitialHandle>2</InitialHandle>
                  <Scale>1.00</Scale>
                  <Attachment isAttached="true">
                    <AttachedTo>VEHICLE</AttachedTo>
                    <BoneIndex>1</BoneIndex>
                    <CollisionWhileAttached>false</CollisionWhileAttached>
                    <X>0</X><Y>-1.5</Y><Z>0.6</Z><Pitch>0</Pitch><Roll>0</Roll><Yaw>180</Yaw>
                  </Attachment>
                </Attachment>
              </SpoonerAttachments>
            </Vehicle>
        """.trimIndent()) as CommunityXml.Document.VehicleBuild
        assertEquals(2, build.vehicle.type)
        assertTrue(build.playerInvisible)
        assertEquals(40, build.playerAlpha)
        assertEquals(2, build.vehicle.parts.size)
        assertTrue(build.vehicle.parts[1].handling)
        assertEquals(1, build.attachments.size)
        assertEquals("VEHICLE", build.attachments.single().attachedTo)
        assertEquals(-1.5, build.attachments.single().offsetY, 0.0001)
        assertTrue(build.attachments.single().attached)
    }

    @Test fun teleportsAcceptVersionTwoWithOrWithoutCoordinates() {
        val placed = parse("""
            <Teleports version="2">
              <Location name="Pier" author="Alex"><X>1.5</X><Y>-2</Y><Z>3</Z></Location>
              <Location name="Alley" author=""></Location>
            </Teleports>
        """.trimIndent()) as CommunityXml.Document.Teleports
        assertEquals(2, placed.entries)
        assertEquals(1.5, placed.locations[0].x!!, 0.0001)
        assertEquals(-2.0, placed.locations[0].y!!, 0.0001)
        assertNull(placed.locations[1].x)
        assertEquals("", placed.locations[1].author)
        rejected { parse("""<Teleports version="1"><Location name="Pier" author="Alex"></Location></Teleports>""") }
        rejected { parse("""<Teleports><Location name="Pier" author="Alex"></Location></Teleports>""") }
        rejected { parse("""<Teleports version="2"></Teleports>""") }
        rejected { parse("""<Teleports version="2"><Location author="Alex"></Location></Teleports>""") }
        rejected { parse("""<Teleports version="2"><Location name="Pier" author="Alex"><X>1</X><Y>2</Y></Location></Teleports>""") }
        rejected { parse("""<Teleports version="2"><Location name="Pier" author="Alex"><X>12000.1</X><Y>0</Y><Z>0</Z></Location></Teleports>""") }
        rejected { parse("""<Teleports version="2"><Location name="Pier" author="Alex"><X>0</X><Y>0</Y><Z>3001</Z></Location></Teleports>""") }
        val edge = parse("""<Teleports version="2"><Location name="Edge" author="A"><X>-12000</X><Y>12000</Y><Z>-200</Z></Location></Teleports>""")
            as CommunityXml.Document.Teleports
        assertEquals(-200.0, edge.locations.single().z!!, 0.0001)
    }

    @Test fun unsafeXmlHashesPathsAndCountsAreRejected() {
        rejected { parse("""<!DOCTYPE Outfit [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><Outfit name="A" model="0x1">&xxe;</Outfit>""") }
        rejected { parse("""<!ENTITY x "1"><Outfit name="A" model="0x1"/>""") }
        rejected { parse("""<Outfit name="A" model="0x1"><![CDATA[secret]]></Outfit>""") }
        rejected { parse("""<Outfit name="A" model="0"/>""") }
        rejected { parse("""<Outfit name="A" model="0x0"/>""") }
        rejected { parse("""<Outfit name="A" model="0x1"><Item hash="0"/></Outfit>""") }
        rejected { parse("""<Outfit name="A" model="0x1"><Item hash="0x100000000"/></Outfit>""") }
        rejected { parse("""<Outfit name="../secret" model="0x1"/>""") }
        rejected { parse("""<Outfit name="a\b" model="0x1"/>""") }
        rejected { parse("""<Outfit name="/tmp/x" model="0x1"/>""") }
        rejected { parse("""<Outfit name="http://x" model="0x1"/>""") }
        rejected { parse("""<Outfit name="A &lt; B" model="0x1"/>""") }
        rejected { parse("""<Outfit name="${"n".repeat(32)}" model="0x1"/>""") }
        rejected { parse("""<Outfit name="${"\u00e9".repeat(16)}" model="0x1"/>""") }
        assertEquals(31, (parse("""<Outfit name="${"n".repeat(31)}" model="0x1"/>""") as CommunityXml.Document.Outfit).name.length)
        rejected { parse("""<Outfit name="A" model="0x1"><Item hash="1">text</Item></Outfit>""") }
        rejected { parse("""<Outfit name="A" model="0x1" model="0x2"/>""") }
        rejected { parse("<Outfit name=\"A\" model=\"0x1\">") }
        rejected { parse("<Outfit name=\"A\" model=\"0x1\"></Favorites>") }
        rejected { parse("<?xml version=\"1.0\" encoding=\"UTF-16\"?><Outfit name=\"A\" model=\"0x1\"/>") }
        rejected { CommunityXml.parse(byteArrayOf(0)) }
        rejected { CommunityXml.parse(byteArrayOf(0xC3.toByte(), 0x28)) }
        rejected { parse("""<Vehicle name="A" model="0x1"><ModelHash>0x2</ModelHash></Vehicle>""") }
        rejected { parse("""<Outfit name="A" model="0x1">${(1..256).joinToString("") { "<Item hash=\"$it\"/>" }}</Outfit>""") }
        assertEquals(255, (parse("""<Outfit name="A" model="0x1">${(1..255).joinToString("") { "<Item hash=\"$it\"/>" }}</Outfit>""")
            as CommunityXml.Document.Outfit).entries)
        rejected { parse("""<Vehicle name="A" model="0x1">${(1..251).joinToString("") { "<Part hash=\"$it\"/>" }}</Vehicle>""") }
        rejected { parse("""<SpoonerPlacements><Placement><ModelHash>0x1</ModelHash><Type>3</Type>
            <PositionRotation><X>nan</X><Y>0</Y><Z>0</Z></PositionRotation></Placement></SpoonerPlacements>""") }
        rejected { parse("""<SpoonerPlacements><Placement><ModelHash>0x1</ModelHash><Type>3</Type>
            <PositionRotation><X>1</X><Y>2</Y></PositionRotation></Placement></SpoonerPlacements>""") }
        rejected { parse("""<SpoonerPlacements><Placement><ModelHash>0x1</ModelHash><Type>1</Type><Scale>2</Scale></Placement></SpoonerPlacements>""") }
        rejected { parse("""<SpoonerPlacements>${(1..33).joinToString("") { objectAt(it) }}</SpoonerPlacements>""") }
        rejected { parse("""<SpoonerPlacements>${(1..33).joinToString("") { pedAt(it) }}</SpoonerPlacements>""") }
        rejected { parse("""<SpoonerPlacements>${(1..9).joinToString("") { vehicleAt(it) }}</SpoonerPlacements>""") }
        rejected { parse("""<SpoonerPlacements>
            <Placement><ModelHash>0x1</ModelHash><Type>3</Type><InitialHandle>1</InitialHandle>
              <Attachment isAttached="true"><AttachedTo>2</AttachedTo><X>0</X><Y>0</Y><Z>0</Z></Attachment></Placement>
            <Placement><ModelHash>0x1</ModelHash><Type>3</Type><InitialHandle>2</InitialHandle>
              <Attachment isAttached="true"><AttachedTo>1</AttachedTo><X>0</X><Y>0</Y><Z>0</Z></Attachment></Placement>
            </SpoonerPlacements>""") }
        rejected { parse("""<SpoonerPlacements>
            <Placement><ModelHash>0x1</ModelHash><Type>3</Type><InitialHandle>1</InitialHandle>
              <Attachment isAttached="true"><AttachedTo>1</AttachedTo><X>0</X><Y>0</Y><Z>0</Z></Attachment></Placement>
            </SpoonerPlacements>""") }
        rejected { parse("""<SpoonerPlacements><Placement><ModelHash>0x1</ModelHash><Type>3</Type><InitialHandle>1</InitialHandle>
            <Attachment isAttached="true"><AttachedTo>99</AttachedTo><X>0</X><Y>0</Y><Z>0</Z></Attachment></Placement></SpoonerPlacements>""") }
        rejected { parse("""<SpoonerPlacements><Placement><ModelHash>0x1</ModelHash><Type>3</Type><InitialHandle>1</InitialHandle>
            <InitialHandle>1</InitialHandle></Placement></SpoonerPlacements>""") }
        rejected { parse("""<Vehicle><ModelHash>0x1</ModelHash><Type>2</Type><SpoonerAttachments>
            <Attachment><ModelHash>0x1</ModelHash><Type>3</Type><Attachment isAttached="false"/></Attachment>
            </SpoonerAttachments></Vehicle>""") }
        rejected { parse("""<SpoonerPlacements><Placement><ModelHash>0x1</ModelHash><Type>3</Type>
            <Attachment isAttached="true"><AttachedTo>VEHICLE</AttachedTo><Bone>root</Bone><X>0</X><Y>0</Y><Z>0</Z></Attachment>
            </Placement></SpoonerPlacements>""") }
        val worn = parse("""<SpoonerPlacements><Placement><ModelHash>0x1</ModelHash><Type>3</Type>
            <Attachment isAttached="true"><AttachedTo>PLAYER</AttachedTo><Bone>skel_head</Bone><X>500</X><Y>-500</Y><Z>0</Z></Attachment>
            </Placement></SpoonerPlacements>""") as CommunityXml.Document.Map
        assertEquals("skel_head", worn.placements.single().bone)
        assertEquals(500.0, worn.placements.single().offsetX, 0.0001)
        rejected { parse("""<SpoonerPlacements><Placement><ModelHash>0x1</ModelHash><Type>3</Type>
            <Attachment isAttached="true"><AttachedTo>PLAYER</AttachedTo><X>500.1</X><Y>0</Y><Z>0</Z></Attachment>
            </Placement></SpoonerPlacements>""") }
    }

    @Test fun sizeLimitsFollowTheDocumentedKind() {
        val outfit = "<Outfit name=\"A\" model=\"0x1\"/>"
        val map = "<SpoonerPlacements><Placement><ModelHash>0x1</ModelHash><Type>3</Type></Placement></SpoonerPlacements>"
        val padded = "<!--" + "a".repeat(CommunityXml.MAX_SIMPLE) + "-->"
        rejected { parse(padded + outfit) }
        assertTrue(parse(padded + map) is CommunityXml.Document.Map)
        rejected { CommunityXml.parse(("<!--" + "a".repeat(CommunityXml.MAX_SPOONER) + "-->").toByteArray()) }
        rejected { parse("<A>".repeat(33) + "</A>".repeat(33)) }
        val full = (1..32).joinToString("") { objectAt(it) } + (33..64).joinToString("") { pedAt(it) } + (65..72).joinToString("") { vehicleAt(it) }
        val accepted = parse("<SpoonerPlacements>$full</SpoonerPlacements>") as CommunityXml.Document.Map
        assertEquals(72, accepted.entries)
    }

    private fun objectAt(handle: Int) =
        "<Placement><ModelHash>0x1</ModelHash><Type>3</Type><InitialHandle>$handle</InitialHandle></Placement>"
    private fun pedAt(handle: Int) =
        "<Placement><ModelHash>0x1</ModelHash><Type>1</Type><InitialHandle>$handle</InitialHandle></Placement>"
    private fun vehicleAt(handle: Int) =
        "<Placement><ModelHash>0x1</ModelHash><Type>2</Type><InitialHandle>$handle</InitialHandle></Placement>"
}
