package dev.leonidaremote.research

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class CatalogFeature(
    val id: String,
    val category: String,
    val label: String,
    val kind: String,
    val symbols: List<String>,
    val evidence: String,
    val liveEnabled: Boolean,
)

data class StaticCatalog(
    val menuVersion: String,
    val loaderSha256: String,
    val menuSha256: String,
    val status: String,
    val features: List<CatalogFeature>,
)

data class NamedCount(val label: String, val count: Int)

data class VehicleClassPreview(
    val label: String,
    val count: Int,
    val staticNames: List<String>,
    val runtimeNamesPending: Int,
)

data class SelectionPreview(
    val menuVersion: String,
    val loaderSha256: String,
    val liveEnabled: Boolean,
    val vehicleClasses: List<VehicleClassPreview>,
    val weatherPresets: List<String>,
    val customizationGroups: List<String>,
)

data class CharacterPreview(
    val menuVersion: String,
    val loaderSha256: String,
    val liveEnabled: Boolean,
    val modelCount: Int,
    val uniqueDisplayNames: Int,
    val modelCategories: List<NamedCount>,
    val wardrobeGroups: List<String>,
    val wardrobeRoots: List<String>,
    val outfitLabels: List<String>,
    val animationCategories: List<NamedCount>,
    val animationMenuLabels: List<String>,
    val animationAdvertisedCount: Int,
    val fullAnimationRecordsDecoded: Boolean,
)

private val json = Json { ignoreUnknownKeys = true }

fun parseStaticCatalog(text: String): StaticCatalog {
    val obj = json.parseToJsonElement(text).jsonObject
    val features = obj.array("features").map { row ->
        val item = row.jsonObject
        CatalogFeature(
            id = item.str("id"),
            category = item.str("category"),
            label = item.str("label"),
            kind = item.str("kind"),
            symbols = item.array("candidate_symbols").map { it.jsonPrimitive.content },
            evidence = item.str("evidence"),
            liveEnabled = item.bool("live_enabled"),
        )
    }
    return StaticCatalog(
        menuVersion = obj.str("menu_version"),
        loaderSha256 = obj.str("loader_sha256"),
        menuSha256 = obj.str("menu_sha256"),
        status = obj.str("status"),
        features = features,
    )
}

fun parseSelectionPreview(text: String): SelectionPreview {
    val obj = json.parseToJsonElement(text).jsonObject
    return SelectionPreview(
        menuVersion = obj.str("menu_version"),
        loaderSha256 = obj.str("loader_sha256"),
        liveEnabled = obj.bool("live_enabled"),
        vehicleClasses = obj.array("vehicle_classes").map { row ->
            val item = row.jsonObject
            VehicleClassPreview(
                label = item.str("label"),
                count = item.int("count"),
                staticNames = item.array("static_names").map { it.jsonPrimitive.content },
                runtimeNamesPending = item.int("runtime_names_pending"),
            )
        },
        weatherPresets = obj.array("weather_presets").map { it.jsonPrimitive.content },
        customizationGroups = obj.array("customization_groups").map { it.jsonPrimitive.content },
    )
}

fun parseCharacterPreview(text: String): CharacterPreview {
    val obj = json.parseToJsonElement(text).jsonObject
    return CharacterPreview(
        menuVersion = obj.str("menu_version"),
        loaderSha256 = obj.str("loader_sha256"),
        liveEnabled = obj.bool("live_enabled"),
        modelCount = obj.int("model_count"),
        uniqueDisplayNames = obj.int("unique_display_names"),
        modelCategories = obj.array("model_categories").map { namedCount(it.jsonObject, "count") },
        wardrobeGroups = obj.array("wardrobe_groups").map { it.jsonPrimitive.content },
        wardrobeRoots = obj.array("wardrobe_roots").map { it.jsonPrimitive.content },
        outfitLabels = obj.array("outfit_menu_labels").map { it.jsonPrimitive.content },
        animationCategories = obj.array("animation_categories").map { namedCount(it.jsonObject, "advertised_count") },
        animationMenuLabels = obj.array("animation_menu_labels").map { it.jsonPrimitive.content },
        animationAdvertisedCount = obj.int("animation_advertised_count_sum"),
        fullAnimationRecordsDecoded = obj.bool("full_animation_records_decoded"),
    )
}

private fun namedCount(obj: JsonObject, countKey: String) = NamedCount(obj.str("label"), obj.int(countKey))

private fun JsonObject.str(key: String): String =
    ((this[key] as? JsonPrimitive)?.contentOrNull) ?: throw IllegalArgumentException("Missing $key")

private fun JsonObject.bool(key: String): Boolean =
    ((this[key] as? JsonPrimitive)?.booleanOrNull) ?: throw IllegalArgumentException("Missing $key")

private fun JsonObject.int(key: String): Int =
    ((this[key] as? JsonPrimitive)?.intOrNull) ?: throw IllegalArgumentException("Missing $key")

private fun JsonObject.array(key: String): JsonArray =
    (this[key] as? JsonArray) ?: throw IllegalArgumentException("Missing $key")
