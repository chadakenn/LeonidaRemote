package dev.leonidaremote.research

/** Local demo appearance drafts only; never sends or applies console commands. */
data class ShapeItem(val label: String, val visible: Boolean)
data class ShapeGroup(val label: String, val items: List<ShapeItem>)
data class ShapeCatalog(val loaderHash: String, val groups: List<ShapeGroup>) {
    init {
        require(loaderHash.matches(Regex("[0-9a-f]{64}")))
        val labels = groups.flatMap { it.items }.map { it.label }
        require(groups.map { it.label }.distinct().size == groups.size)
        require(labels.size == 39 && labels.distinct().size == labels.size)
        require(groups.flatMap { it.items }.count { it.visible } == 37)
    }
    fun visibleGroups(query: String = ""): List<ShapeGroup> = groups.map { group ->
        group.copy(items = group.items.filter { it.visible &&
            (it.label.contains(query.trim(), true) || group.label.contains(query.trim(), true)) })
    }.filter { it.items.isNotEmpty() }
}

data class DemoPreset(val name: String, val modelKey: String, val loaderHash: String,
                      val choices: Map<String, Int>)

class CharacterStudioDraft(private val catalog: ShapeCatalog) {
    private var modelKey: String? = null
    private var variants: Map<String, Int> = emptyMap()
    private var selections: Map<String, Int> = emptyMap()
    val liveEnabled = false
    fun selectDemoModel(key: String, demoCounts: Map<String, Int>) {
        require(key.isNotBlank())
        val visible = catalog.visibleGroups().flatMap { it.items }.map { it.label }.toSet()
        require(demoCounts.all { (label, count) -> label in visible && count in 0..32 })
        modelKey = key
        variants = demoCounts.filterValues { it >= 2 }
        selections = emptyMap()
    }
    fun available(): Map<String, Int> = variants.toMap()
    fun choices(): Map<String, Int> = selections.toMap()
    fun choose(label: String, index: Int) {
        val count = variants[label] ?: throw IllegalArgumentException("Unavailable demo variant")
        require(index in 0 until count)
        selections = selections + (label to index)
    }
    fun resetDraft() { selections = emptyMap() }
    fun saveDraft(name: String): DemoPreset {
        require(name.isNotBlank() && name.length <= 80)
        return DemoPreset(name.trim(), requireNotNull(modelKey), catalog.loaderHash, choices())
    }
    fun restoreDraft(preset: DemoPreset) {
        require(preset.modelKey == modelKey && preset.loaderHash == catalog.loaderHash)
        require(preset.choices.all { (label, index) -> variants[label]?.let { index in 0 until it } == true })
        selections = preset.choices.toMap()
    }
}
