package dev.leonidaremote.research

import dev.leonidaremote.compatibility.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** v0.6 port of the original B1 wardrobe and dictionary mailbox lifecycles.
 * Resource IDs are resolved against the imported original before any console access. */
internal object V06WardrobeAnimationLayout {
    val wardrobe = listOf(
        CodeWindow(0xaba66, 92, "4202209e77553c20d0d8550aa2e08a2ae4b4ccf2a851da81b812da481ff2509e"),
        CodeWindow(0x2617f, 809, "6c6f07215856fd0965d7058fa38242c722b760a1c2795e1d0432c805062ea591"),
        CodeWindow(0xac0ee, 45, "43ca4515005967072e5e87c81bbc5e756e7fffa79f0ba22995316ba58c3c94ec"),
        CodeWindow(0x2651d, 2020, "fa46d04fc454bb48cfaf9771db7e216dba12b6931cf0941c6bb1e79aa048d59b"),
        CodeWindow(0x5d303, 203, "408c56764d075b7118189669ff879112f4364f1d14cbd8849779df910d155448"),
        CodeWindow(0x5c598, 173, "d29471b51278eb683d4e99f63447d2aa36781c642e009049961382c3b00037c8"),
    )
    val animations = listOf(
        CodeWindow(0x4ac4a, 69, "95449c442933df141c713fd1fed5aebd3f32b08867c97801ff111f56d46239c1"),
        CodeWindow(0x1d8eb, 418, "e17221e5bfa35590420b473baf218e8c90b5b34437918376918284fa480c70a0"),
        CodeWindow(0x1eaf4, 324, "0eb4bf22c3e8d84fa7ec0e1bb7b403a2bc406030f33e49e3d608060c6eee6850"),
        CodeWindow(0x1cc27, 401, "961a451f4bc048778a70b20a18db9b865dbdd9300d47f0b89d129fc0c4a48c3a"),
        CodeWindow(0x1d0e8, 2051, "eb6098c3349f4a7da3bf2f718d945ccb57abf7ed9dab401ae36c626750e79fe7"),
        CodeWindow(0x71805, 25, "2cb51da224480f8935ee05a0cee1fca326b1c824125edbaab872d481b917ba91"),
        CodeWindow(0x71949, 368, "662a42e5d1d8fbaf1fabc2385a282ebf0797316ce99f3ead2f534c0be530c587"),
        CodeWindow(0x71ab9, 403, "871ca047a0f09a967245a89416d6042b34d39f6d55d7d8314b7e4979eec2b4d2"),
    )
    const val OUTFIT = 0x1289c8
    const val GARMENT = 0x128d60
    const val HASH = 0x1189f4
    const val COUNT = 0x1189f8
    const val NAME_PROGRESS = 0x1189fc
    const val NAME_BATCH = 0x118a00
    const val STATE = 0x118a08
    const val TICKS = 0x118a0c
    // The enumerator writes clip hashes at this buffer. The following dword is not the first clip.
    const val HASHES = 0x118a2c
    const val NAMES = 0x15b6b0
    const val PAGE = 0x128760
    const val COMMAND = 0x15b5e8
    const val BROWSER_BUSY = 0x1188f4
}

internal fun v06WardrobeAnimationWordAllowed(offset: Int, value: Int): Boolean = when (offset) {
    V06WardrobeAnimationLayout.OUTFIT, V06WardrobeAnimationLayout.GARMENT, V06WardrobeAnimationLayout.HASH -> value != 0
    V06WardrobeAnimationLayout.COUNT, V06WardrobeAnimationLayout.NAME_PROGRESS,
    V06WardrobeAnimationLayout.NAME_BATCH, V06WardrobeAnimationLayout.TICKS -> value == 0
    V06WardrobeAnimationLayout.STATE -> value in 0..1
    V06WardrobeAnimationLayout.PAGE -> value == 0 || value == 71
    V06WardrobeAnimationLayout.COMMAND -> value in 0x1000..0x10ff
    else -> false
}

internal fun V06ModCommands.applyWardrobe(entry: WardrobeResource, allowed: () -> Boolean): B1DirectReceipt {
    val canonical = V05Resources.wardrobe(release).singleOrNull { it.identity == entry.identity }
    require(canonical == entry && entry.hash != 0) { "Wardrobe selection is not from the verified original" }
    val mailbox = if (entry.kind == WardrobeResourceKind.GARMENT) V06WardrobeAnimationLayout.GARMENT else V06WardrobeAnimationLayout.OUTFIT
    fun ready(s: V06ModSession): Boolean {
        // The new original supports multiple wardrobe targets. Restrict this path to the player.
        check(s.word(0x1289f4) == 0 && s.word(0x14a0e0) == 0) { "Select the player as the original wardrobe target" }
        return listOf(0x1289c8, 0x1289cc, 0x1289d0, 0x128d60, 0x128d64, 0x128d68,
            0x128d28, 0x128918, 0x1288e8, 0x128978).all { s.word(it) == 0 }
    }
    val s = session("command.wardrobe", V06WardrobeAnimationLayout.wardrobe, allowed = allowed) {
        check(ready(it)) { "Wait for the original wardrobe or model operation to finish" }
    }
    s.guard()
    check(ready(s)) { "Wait for the original wardrobe or model operation to finish" }
    return s.publish(mailbox, entry.hash, 0, entry.label) { ready(s) }
}

private fun V06ModCommands.dictionaryHash(entryId: String): Int {
    require(entryId.matches(Regex("dict:[0-9]+")))
    require(UniversalCatalog.read(release, "animations").any { it.id == entryId }) { "Unknown original animation dictionary" }
    val index = entryId.substringAfter(':').toInt()
    val b = ByteBuffer.wrap(release.resource("animations")).order(ByteOrder.LITTLE_ENDIAN)
    val nodes = b.getInt(8)
    val start = b.getInt(12)
    require(index in 0 until nodes && start == 64)
    val at = start + index * 32
    require(b.getInt(at + 4) == 0) { "Choose a terminal dictionary" }
    return b.getInt(at).also { require(it != 0) }
}

private fun V06ModSession.clipList(dictionary: Int): B1DirectClipList {
    val layout = V06WardrobeAnimationLayout
    guard()
    check(word(layout.HASH) == dictionary && word(layout.STATE) == 2) { "Original dictionary is not ready" }
    val count = word(layout.COUNT)
    check(count in 0..256) { "Unexpected original clip count" }
    val clips = if (count == 0) emptyList() else {
        val hashes = ByteBuffer.wrap(bytes(layout.HASHES, count * 4)).order(ByteOrder.LITTLE_ENDIAN)
        val names = bytes(layout.NAMES, count * 32)
        (0 until count).map { index ->
            val hash = hashes.int
            val raw = names.copyOfRange(index * 32, (index + 1) * 32)
            val length = raw.indexOf(0).let { if (it < 0) 32 else it }
            val label = String(raw, 0, length, Charsets.UTF_8).takeIf {
                it.isNotBlank() && it.none { c -> c.isISOControl() || c == '\uFFFD' }
            } ?: "Clip 0x%08X".format(hash)
            B1DirectClip(index, hash, label)
        }
    }
    guard()
    check(word(layout.HASH) == dictionary && word(layout.STATE) == 2 && word(layout.COUNT) == count) {
        "Dictionary changed while reading clips"
    }
    return B1DirectClipList(identity, dictionary, clips)
}

internal fun V06ModCommands.loadV06Dictionary(entryId: String, allowed: () -> Boolean): B1DirectClipList {
    val dictionary = dictionaryHash(entryId)
    val layout = V06WardrobeAnimationLayout
    val s = session("command.animation", layout.animations, allowed = allowed)
    if (s.word(layout.HASH) == dictionary && s.word(layout.STATE) == 2) return s.clipList(dictionary)
    check(s.word(layout.PAGE) == 0 && s.word(layout.STATE) != 1 &&
        s.word(layout.BROWSER_BUSY) == 0 && s.word(layout.COMMAND) == 0) {
        "Original animation browser is busy or not at its closed root"
    }
    var staged = false
    var leased = false
    try {
        // Same staged-field lease as B1, with independently decoded v0.6 fields.
        s.stage(layout.HASH, dictionary)
        s.stage(layout.COUNT, 0)
        s.stage(layout.NAME_PROGRESS, 0)
        s.stage(layout.NAME_BATCH, 0)
        s.stage(layout.TICKS, 0)
        staged = true
        s.stage(layout.STATE, 1)
        check(s.word(layout.PAGE) == 0) { "Original page changed before dictionary load" }
        leased = true
        s.put(layout.PAGE, 71)
        repeat(90) {
            s.pause(); s.guard()
            check(s.word(layout.PAGE) == 71 && s.word(layout.HASH) == dictionary) { "Original dictionary session changed" }
            when (s.word(layout.STATE)) {
                2 -> {
                    val count = s.word(layout.COUNT)
                    check(count in 0..256) { "Unexpected original clip count" }
                    if (count == 0 || s.word(layout.NAME_PROGRESS) >= count) return s.clipList(dictionary)
                }
                -1, -2 -> error("Original game could not load this dictionary")
            }
        }
        error("Original dictionary did not finish loading")
    } finally {
        // Only cleanup words, never gameplay retries, may outlive UI authorization.
        // The shared cleanup function independently checks foreground and offline guards.
        fun owns() = s.word(layout.HASH) == dictionary
        if (leased) s.cleanup(layout.PAGE, 71, 0, ::owns)
        if (staged && s.word(layout.PAGE) == 0 && s.word(layout.HASH) == dictionary)
            s.cleanup(layout.STATE, 1, 0, ::owns)
    }
}

internal fun V06ModCommands.playV06Clip(expected: B1DirectClipList, clip: B1DirectClip,
                                      allowed: () -> Boolean): B1DirectReceipt {
    require(clip.index in 0..255 && clip in expected.clips)
    val s = session("command.animation", V06WardrobeAnimationLayout.animations, allowed = allowed)
    check(expected.identity == s.identity) { "Original animation session changed" }
    val current = s.clipList(expected.dictionary)
    check(current.clips.getOrNull(clip.index)?.hash == clip.hash &&
        current.clips.map { it.hash } == expected.clips.map { it.hash }) { "Original dictionary changed; reload before playing" }
    return s.publish(V06WardrobeAnimationLayout.COMMAND, 0x1000 + clip.index, 0, clip.label) {
        s.word(V06WardrobeAnimationLayout.HASH) == expected.dictionary &&
            s.word(V06WardrobeAnimationLayout.STATE) == 2 &&
            s.word(V06WardrobeAnimationLayout.COUNT) == expected.clips.size &&
            s.word(V06WardrobeAnimationLayout.HASHES + clip.index * 4) == clip.hash
    }
}
