package dev.leonidaremote.research

import kotlinx.serialization.json.*

/** Parses the pinned display-only catalog, never a live capability profile. */
fun parseShapeCatalog(text: String): ShapeCatalog {
    val root = Json.parseToJsonElement(text).jsonObject
    require(root.getValue("schema_version").jsonPrimitive.int == 1)
    require(root.getValue("menu_version").jsonPrimitive.content == "0.3 beta")
    require(root.getValue("loader_sha256").jsonPrimitive.content ==
        "3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c")
    require(root.getValue("live_enabled").jsonPrimitive.boolean == false)
    require(root.getValue("category_count").jsonPrimitive.int == 39)
    require(root.getValue("control_kind").jsonPrimitive.content == "model-specific discrete variant")
    val groups = root.getValue("groups").jsonArray.map { node ->
        val group = node.jsonObject
        ShapeGroup(group.getValue("label").jsonPrimitive.content,
            group.getValue("items").jsonArray.map { row ->
                val item = row.jsonObject
                require(!item.getValue("live_enabled").jsonPrimitive.boolean)
                require(item.getValue("variant_count") == JsonNull)
                val name = item.getValue("label").jsonPrimitive.content
                val visible = item.getValue("show_in_ui").jsonPrimitive.boolean
                require(!visible || '?' !in name)
                ShapeItem(name, visible)
            })
    }
    return ShapeCatalog(root.getValue("loader_sha256").jsonPrimitive.content, groups)
}
