package dev.leonidaremote.research

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

data class SavedSetting(val group: String, val key: String, val label: String)
enum class SavedChoice { DEFAULT, ON, OFF }

/** Documented v0.4b1 config keys only; no live commands. */
object SavedSettingsSchema {
    val rows = listOf(
        SavedSetting("Player", "godMode", "God Mode"),
        SavedSetting("Player", "infiniteHealth", "Infinite health (ragdoll)"),
        SavedSetting("Player", "noRagdoll", "No ragdoll"),
        SavedSetting("Player", "infiniteBreath", "Infinite breath"),
        SavedSetting("Player", "infiniteStamina", "Infinite stamina"),
        SavedSetting("Player", "infiniteFocus", "Infinite focus"),
        SavedSetting("Wanted level", "neverWanted", "Never wanted"),
        SavedSetting("Wanted level", "policeIgnoreMe", "Police ignore me"),
        SavedSetting("Wanted level", "crimesAddNoStars", "Crimes add no stars"),
        SavedSetting("Vehicles", "vehicleGodMode", "Vehicle God Mode"),
        SavedSetting("Vehicles", "noVisualDamage", "No visual damage"),
        SavedSetting("Vehicles", "bulletproofTyres", "Bulletproof tires"),
        SavedSetting("Vehicles", "infiniteFuel", "Infinite fuel"),
        SavedSetting("Vehicles", "autoFlip", "Auto flip"),
        SavedSetting("Vehicles", "speedometer", "Speedometer"),
        SavedSetting("Spawn options", "spawnInside", "Spawn inside"),
        SavedSetting("Spawn options", "deletePreviousSpawn", "Delete previous spawn"),
        SavedSetting("Spawn options", "randomStyle", "Random style"),
        SavedSetting("Spawn options", "spawnCustomized", "Spawn customized"),
        SavedSetting("Weapons", "infiniteAmmo", "Infinite ammo"),
        SavedSetting("Weapons", "noReload", "No reload"),
        SavedSetting("Screen effects", "noVignette", "No vignette"),
        SavedSetting("Screen effects", "noDepthOfField", "No depth of field"),
        SavedSetting("Screen effects", "noDarkEdges", "No dark edges"),
        SavedSetting("Screen effects", "noLensFlare", "No lens flare"),
        SavedSetting("Startup", "loadOnStart", "Load on start"),
    )
    internal val keys = rows.map { it.key }.toSet()
}

class SavedSettings private constructor(private val values: Map<String, JsonElement>) {
    val unknownCount get() = values.keys.count { it !in SavedSettingsSchema.keys }
    fun choice(key: String): SavedChoice {
        require(key in SavedSettingsSchema.keys)
        return when ((values[key] as? JsonPrimitive)?.booleanOrNull) {
            true -> SavedChoice.ON
            false -> SavedChoice.OFF
            null -> SavedChoice.DEFAULT
        }
    }

    fun withChoice(key: String, choice: SavedChoice): SavedSettings {
        require(key in SavedSettingsSchema.keys)
        val updated = values.toMutableMap()
        when (choice) {
            SavedChoice.DEFAULT -> updated.remove(key)
            SavedChoice.ON -> updated[key] = JsonPrimitive(true)
            SavedChoice.OFF -> updated[key] = JsonPrimitive(false)
        }
        return SavedSettings(updated.toMap())
    }

    /** Preserve unknown console keys when preparing a preset for transfer. */
    fun withUnknownFrom(original: SavedSettings): SavedSettings =
        SavedSettings(values + original.values.filterKeys { it !in SavedSettingsSchema.keys })

    fun export(): String = Json { prettyPrint = true }
        .encodeToString(JsonObject.serializer(), JsonObject(values.toSortedMap())) + "\n"

    companion object {
        const val MAX_BYTES = 262144
        fun empty() = SavedSettings(emptyMap())
        fun parse(source: String): SavedSettings {
            require(source.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "Config is too large for this editor" }
            val obj = Json.parseToJsonElement(source) as? JsonObject
                ?: throw IllegalArgumentException("Expected a JSON object")
            for ((key, value) in obj) {
                if (key !in SavedSettingsSchema.keys) continue
                require(value is JsonPrimitive && !value.isString && value.booleanOrNull != null) {
                    "$key must be true or false"
                }
            }
            return SavedSettings(obj.toMap())
        }
    }
}
