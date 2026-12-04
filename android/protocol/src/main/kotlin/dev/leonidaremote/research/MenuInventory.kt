package dev.leonidaremote.research

import dev.leonidaremote.bridge.Catalog
import dev.leonidaremote.bridge.ModKind
import kotlinx.serialization.json.*

data class MenuRow(val ordinal: Int, val label: String, val kind: String, val liveEnabled: Boolean = false)

data class MenuPage(val table: String, val rows: List<MenuRow>)

/** Display checklist copied from the pinned static tables. Not a command adapter. */
data class MenuInventory(
    val loaderHash: String,
    val menuHash: String,
    val pages: List<MenuPage>,
) {
    val liveEnabled = false
    fun page(table: String) = pages.first { it.table == table }
    val rowCount get() = pages.sumOf { it.rows.size }
}

data class BridgeRowLink(
    val table: String,
    val ordinal: Int,
    val label: String,
    val kind: String,
    val catalogId: String,
)

data class SubmenuLink(
    val table: String,
    val ordinal: Int,
    val label: String,
    val page: String? = null,
    val studio: String? = null,
)

data class ParitySummary(
    val pages: Int,
    val rows: Int,
    val bridgeLinks: Int,
    val disabledRows: Int,
    val kinds: Map<String, Int>,
)

sealed interface MenuDestination {
    data class Page(val table: String) : MenuDestination
    data object Weapons : MenuDestination
}

object MenuParity {
    /** Original rows that already exist in the bridge allowlist. Matched by table, ordinal, label and type. */
    val bridgeLinks = listOf(
        BridgeRowLink("kSelf", 1, "God mode", "toggle", "player.god"),
        BridgeRowLink("kWantedPage", 9, "Never wanted", "toggle", "player.never_wanted"),
        BridgeRowLink("kVehicle", 13, "God mode", "toggle", "vehicle.god"),
        BridgeRowLink("kVehicle", 7, "Repair vehicle", "action", "vehicle.repair"),
        BridgeRowLink("kTeleport", 0, "Teleport to waypoint", "action", "world.teleport_waypoint"),
    )

    /** Static page navigation only. Unlisted submenus are generated on the console. */
    val submenuLinks = listOf(
        SubmenuLink("kMain", 0, "Self Menu", page = "kSelf"),
        SubmenuLink("kMain", 1, "Stats Menu", page = "kStats"),
        SubmenuLink("kMain", 2, "Wanted Level Menu", page = "kWantedPage"),
        SubmenuLink("kMain", 3, "Teleport Menu", page = "kTeleport"),
        SubmenuLink("kMain", 4, "Player Model Menu", page = "kPlayer"),
        SubmenuLink("kMain", 5, "Animations Menu", page = "kAnim"),
        SubmenuLink("kMain", 6, "Bodyguard Menu", page = "kPdBodyguard"),
        SubmenuLink("kMain", 7, "Vehicle Menu", page = "kVehicle"),
        SubmenuLink("kMain", 8, "Weapon Menu", page = "kWeapon"),
        SubmenuLink("kMain", 9, "World Menu", page = "kWorld"),
        SubmenuLink("kMain", 10, "Fun Menu", page = "kFun"),
        SubmenuLink("kMain", 11, "Misc Menu", page = "kMisc"),
        SubmenuLink("kMain", 13, "Debug Menu", page = "kDebug"),
        SubmenuLink("kDebug", 0, "Preview", page = "kPreview"),
        SubmenuLink("kDebug", 1, "Notification Menu", page = "kNotify"),
        SubmenuLink("kDebug", 2, "ESP", page = "kEsp"),
        SubmenuLink("kDebug", 5, "Textures", page = "kTextures"),
        SubmenuLink("kPreview", 11, "Sub Menu", page = "kNested"),
        SubmenuLink("kPlayer", 2, "Outfit presets", page = "kOfp"),
        SubmenuLink("kWorld", 0, "Spawner", page = "kSpawner"),
        SubmenuLink("kWorld", 1, "Weather Menu", page = "kWeatherPage"),
        SubmenuLink("kWorld", 2, "Time Menu", page = "kTime"),
        SubmenuLink("kWorld", 3, "Water Menu", page = "kWater"),
        SubmenuLink("kMisc", 8, "Post Effects Camera Menu", page = "kPostFx"),
        SubmenuLink("kMisc", 9, "ESP", page = "kEsp"),
        SubmenuLink("kVehicle", 31, "Paint", page = "kVehPaint"),
        SubmenuLink("kWeapon", 0, "Give weapon", studio = "weapons"),
    )

    fun bridgeId(table: String, row: MenuRow): String? =
        bridgeLinks.singleOrNull {
            it.table == table && it.ordinal == row.ordinal && it.label == row.label && it.kind == row.kind
        }?.catalogId

    fun destination(table: String, row: MenuRow): MenuDestination? {
        if (row.kind != "submenu") return null
        val link = submenuLinks.singleOrNull {
            it.table == table && it.ordinal == row.ordinal && it.label == row.label
        } ?: return null
        return when {
            link.page != null && link.studio == null -> MenuDestination.Page(link.page)
            link.studio == "weapons" && link.page == null -> MenuDestination.Weapons
            else -> null
        }
    }

    fun audit(inventory: MenuInventory): ParitySummary {
        require(inventory.pages.map { it.table } == TABLES)
        require(inventory.rowCount == 461)
        require(!inventory.liveEnabled && inventory.pages.all { page -> page.rows.all { !it.liveEnabled } })
        val kinds = inventory.pages.flatMap { it.rows }.groupingBy { it.kind }.eachCount()
        require(kinds == EXPECTED_KINDS)
        require(bridgeLinks.map { it.catalogId }.toSet() == Catalog.wireIds)
        require(bridgeLinks.map { it.table to it.ordinal }.distinct().size == bridgeLinks.size)
        for (link in bridgeLinks) {
            val row = inventory.page(link.table).rows[link.ordinal]
            require(row.label == link.label && row.kind == link.kind && row.ordinal == link.ordinal)
            val mod = requireNotNull(Catalog.find(link.catalogId))
            require(mod.onWire)
            require(mod.kind == if (link.kind == "toggle") ModKind.TOGGLE else ModKind.ACTION)
            require(bridgeId(link.table, row) == link.catalogId)
        }
        require(submenuLinks.map { it.table to it.ordinal }.distinct().size == submenuLinks.size)
        for (link in submenuLinks) {
            val row = inventory.page(link.table).rows[link.ordinal]
            require(row.kind == "submenu" && row.label == link.label)
            require((link.page != null) xor (link.studio != null))
            if (link.page != null) require(link.page in TABLES)
            require(destination(link.table, row) != null)
        }
        val hotkeyGod = inventory.page("kHotkeys").rows.first { it.label == "God mode" }
        require(hotkeyGod.kind == "selector" && bridgeId("kHotkeys", hotkeyGod) == null)
        return ParitySummary(TABLES.size, inventory.rowCount, bridgeLinks.size, inventory.rowCount - bridgeLinks.size, kinds)
    }
}

private val EXPECTED_KINDS = mapOf(
    "submenu" to 67,
    "heading" to 63,
    "toggle" to 111,
    "slider" to 54,
    "selector" to 42,
    "action" to 111,
    "other" to 13,
)

private val TABLES = listOf(
    "kMain", "kDebug", "kPreview", "kNested", "kTextures", "kTeleport", "kPlayer", "kNotify", "kEsp",
    "kWorld", "kWeatherPage", "kTime", "kMisc", "kPostFx", "kWater", "kVehicle", "kVehPaint", "kWeapon",
    "kSelf", "kStats", "kWantedPage", "kLayout", "kHotkeys", "kOfp", "kAnim", "kSpawner", "kPdBodyguard", "kFun",
)

fun parseMenuInventory(text: String): MenuInventory {
    val root = Json.parseToJsonElement(text).jsonObject
    require(root.getValue("schema_version").jsonPrimitive.int == 1)
    require(root.getValue("loader_sha256").jsonPrimitive.content == WeaponLibrary.LOADER_HASH)
    require(root.getValue("menu_sha256").jsonPrimitive.content ==
        "db670f66e0e8378650a7a671eb27753aed8ca64594f85eff8e75e319fb4332c3")
    require(!root.getValue("live_enabled").jsonPrimitive.boolean)
    require(root.getValue("coverage").jsonPrimitive.content ==
        "28 known static page tables; dynamic submenus not enumerated")
    require(root.getValue("entries").jsonPrimitive.int == 461)
    val declared = root.getValue("kinds").jsonObject
    require(declared.keys == EXPECTED_KINDS.keys)
    for ((kind, count) in EXPECTED_KINDS) require(declared.getValue(kind).jsonPrimitive.int == count)
    val pages = root.getValue("pages").jsonArray.map { node ->
        val page = node.jsonObject
        val table = page.getValue("table").jsonPrimitive.content
        val rows = page.getValue("rows").jsonArray.mapIndexed { index, rowNode ->
            val row = rowNode.jsonObject
            val ordinal = row.getValue("ordinal").jsonPrimitive.int
            require(ordinal == index)
            val kind = row.getValue("kind").jsonPrimitive.content
            require(kind in EXPECTED_KINDS.keys)
            require(!row.getValue("live_enabled").jsonPrimitive.boolean)
            MenuRow(ordinal, displayLabel(row.getValue("label").jsonPrimitive.content), kind)
        }
        require(rows.isNotEmpty())
        MenuPage(table, rows)
    }
    require(pages.map { it.table } == TABLES)
    val inventory = MenuInventory(
        root.getValue("loader_sha256").jsonPrimitive.content,
        root.getValue("menu_sha256").jsonPrimitive.content,
        pages,
    )
    MenuParity.audit(inventory)
    return inventory
}

private fun displayLabel(raw: String): String {
    val encodedAmp = "&" + "amp;"
    val label = raw.replace(encodedAmp, "&")
    require(label.isNotBlank() && encodedAmp !in label)
    return label
}
