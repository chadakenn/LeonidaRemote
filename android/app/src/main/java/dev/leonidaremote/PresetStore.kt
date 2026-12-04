package dev.leonidaremote

import android.content.Context
import dev.leonidaremote.research.SavedSettings
import org.json.JSONObject

/** App-private named presets; no writes to the console. */
internal class PresetStore(context: Context) {
    private val prefs = context.getSharedPreferences("saved_mod_presets", Context.MODE_PRIVATE)
    private fun read(): JSONObject = JSONObject(prefs.getString("library", "{}") ?: "{}")
    fun names(): List<String> = read().keys().asSequence().toList().sortedBy { it.lowercase() }
    fun load(name: String): SavedSettings = SavedSettings.parse(read().getString(name))
    fun save(rawName: String, config: SavedSettings) {
        val name = rawName.trim()
        require(name.length in 1..48 && name.none { it.isISOControl() }) { "Enter a name of 1–48 characters" }
        val all = read()
        require(!all.has(name)) { "Name already exists; choose a new name" }
        require(all.length() < 30) { "Preset library is full (30 presets)" }
        val source = config.export()
        SavedSettings.parse(source)
        all.put(name, source)
        require(all.toString().toByteArray(Charsets.UTF_8).size <= 1048576) { "Preset library size limit reached" }
        check(prefs.edit().putString("library", all.toString()).commit()) { "Could not save preset" }
    }
    fun delete(name: String) {
        val all = read()
        all.remove(name)
        check(prefs.edit().putString("library", all.toString()).commit()) { "Could not delete preset" }
    }
}
