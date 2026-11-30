import dev.leonidaremote.research.*
import java.io.File
fun main(args: Array<String>) {
 val f = File(args[0]); val w = f.inputStream().use(WeaponLibrary::importElf)
 check(w.entries.size == 106)
 check(w.categories.size == 14)
 check(w.categories.values.sum() == 106)
 check(w.categories["Pistols"] == 8)
 check(w.categories["Melee"] == 28)
 check(w.categories["Equipment"] == 6)
 check(w.entries.map { it.ordinal } == (0 until 106).toList())
 check(w.search("hawK little").size == 3)
 check(w.search("", "Equipment").any { it.name == "Metal Detector" })
 check(w.search("not a game item").isEmpty())
 check(!w.liveEnabled)
 val bad=f.readBytes(); bad[0]=0; check(runCatching { WeaponLibrary.importElf(bad.inputStream()) }.isFailure)
 check(runCatching { WeaponLibrary.importElf(byteArrayOf(1).inputStream()) }.isFailure)
 println("13 checks passed; 106 entries, 14 original categories")
}
