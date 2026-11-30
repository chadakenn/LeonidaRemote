import dev.leonidaremote.research.*
import java.io.File
import java.nio.file.Files
fun main(args: Array<String>) {
 val file=File(args[0]); val l=file.inputStream().use(AnimationLibrary::importElf)
 check(l.size==70119); check(l.categories.size==14); check(l.categories.values.sum()==l.size); check(!l.liveEnabled)
 val p=l.search(); check(p.total==70119 && p.rows.size==50)
 val p2=l.search(offset=50); check(p.rows.map{it.id}.intersect(p2.rows.map{it.id}.toSet()).isEmpty())
 val t=System.nanoTime(); val hits=l.search("walk"); val ms=(System.nanoTime()-t)/1e6
 check(hits.total>0); check(l.search("WALK").total==hits.total)
 val cat=l.categories.keys.first(); check(l.search(category=cat).total==l.categories[cat]); check(l.search("zzzzzzzzzz").total==0)
 check(runCatching{l.search(limit=201)}.isFailure); check(l.search(offset=Int.MAX_VALUE).rows.isEmpty())
 val dir=Files.createTempDirectory("anim-test"); try {
 val path=dir.resolve("favorites"); val f=AnimationFavorites(path,l); val id=p.rows.first().id
 check(f.list().isEmpty()); check(f.setFavorite(id,true)==setOf(id)); check(AnimationFavorites(path,l).list()==setOf(id)); check(l.search(favorites=f.list()).total==1)
 check(f.setFavorite(id,false).isEmpty()); check(runCatching{f.setFavorite(-1,true)}.isFailure)
 Files.writeString(path,"bad"); check(runCatching{f.setFavorite(id,true)}.isFailure); check(Files.readString(path)=="bad")
 } finally {dir.toFile().deleteRecursively()}
 val bad=file.readBytes(); bad[0]=0; check(runCatching{AnimationLibrary.importElf(bad.inputStream())}.isFailure)
 println("21 checks passed; ${l.size} entries; walk hits=${hits.total}; search=${ms}ms (host only)")
}
