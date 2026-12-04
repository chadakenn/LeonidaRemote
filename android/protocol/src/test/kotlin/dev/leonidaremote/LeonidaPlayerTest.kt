package dev.leonidaremote

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.loader.ByteSource
import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class LeonidaPlayerTest {
    private fun mp3()=ByteArray(417).also {byteArrayOf(0xff.toByte(),0xfb.toByte(),0x90.toByte(),0).copyInto(it)}
    private class Files:PlayerLibraryFiles {
        val bytes=mutableMapOf("Existing.mp3" to ByteArray(417))
        var corrupt=false;var renameFailure=false;var renames=0;var afterStore:(()->Unit)?=null
        override fun list()=bytes.map {PlayerTrack(it.key,it.value.size.toLong())}
        override fun store(filename:String,source:ByteSource) {bytes[filename]=source.openStream().use {it.readBytes()}.also {if(corrupt)it[it.lastIndex]=1};afterStore?.invoke()}
        override fun read(filename:String):InputStream=bytes.getValue(filename).inputStream()
        override fun rename(from:String,to:String) {renames++;bytes[to]=bytes.remove(from)!!;if(renameFailure)error("Lost reply")}
        override fun removeStaging(filename:String) {bytes.remove(filename)}
    }
    @Test fun mp3HeaderAndId3RangesRejectMalformedAndExecutableFiles() {
        LeonidaPlayer.validateMp3(ByteSource.of(mp3()))
        val tag=byteArrayOf(73,68,51,4,0,0,0,0,0,0)+mp3()
        LeonidaPlayer.validateMp3(ByteSource.of(tag))
        listOf(byteArrayOf(0x7f,69,76,70),mp3().copyOf(20),tag.copyOf().also {it[6]=0x80.toByte()},
            tag.copyOf().also {it[9]=100},mp3().also {it[2]=0},tag.copyOf().also {it[3]=99}).forEach {
            assertTrue(runCatching {LeonidaPlayer.validateMp3(ByteSource.of(it))}.isFailure)
        }
        assertFalse(LeonidaPlayer.acceptsName("../song.mp3"));assertFalse(LeonidaPlayer.acceptsName("loader.elf"))
        assertFalse(LeonidaPlayer.acceptsName(".staged.upload"));assertTrue(LeonidaPlayer.acceptsName("Song.MP3"))
    }
    @Test fun uploadVerifiesUniqueNewFileAndPreservesExistingSong() {
        val files=Files();val old=files.bytes.getValue("Existing.mp3").copyOf()
        val track=LeonidaPlayer.add(files,"../song.mp3",ByteSource.of(mp3())) {true}
        assertFalse(track.filename.contains('/'));assertTrue(track.filename.endsWith(".mp3"))
        assertArrayEquals(mp3(),files.bytes[track.filename]);assertArrayEquals(old,files.bytes["Existing.mp3"])
        assertEquals(1,files.renames);assertEquals(2,files.bytes.size)
    }
    @Test fun corruptUploadOrWithdrawnAuthorizationCannotCommitAndStagingIsCleaned() {
        for(corrupt in listOf(true,false)) {
            val files=Files();var allowed=true
            files.corrupt=corrupt;if(!corrupt)files.afterStore={allowed=false}
            assertTrue(runCatching {LeonidaPlayer.add(files,"Song.mp3",ByteSource.of(mp3())) {allowed}}.isFailure)
            assertEquals(0,files.renames);assertEquals(setOf("Existing.mp3"),files.bytes.keys)
        }
    }
    @Test fun lostRenameReplyIsNeverRetriedOrTreatedAsProvenFailure() {
        val files=Files();files.renameFailure=true
        assertTrue(runCatching {LeonidaPlayer.add(files,"Song.mp3",ByteSource.of(mp3())) {true}}.isFailure)
        assertEquals(1,files.renames);assertEquals(2,files.bytes.size)
    }
    @Test fun onlyReviewedOriginalCanUsePlayerAndCapacityIsEnforced() {
        val old=CompatibilityProfiles.builtIn.single {it.release=="v0.4b1"}
        val current=CompatibilityProfiles.builtIn.single {it.release=="v0.5b"}
        assertTrue(runCatching {LeonidaPlayer.requireProfile(old)}.isFailure)
        LeonidaPlayer.requireProfile(current)
        assertTrue(runCatching {LeonidaPlayer.requireProfile(current.copy(reviewed=false))}.isFailure)
        val files=Files();repeat(256) {files.bytes["song$it.mp3"]=mp3()}
        assertTrue(runCatching {LeonidaPlayer.add(files,"Another.mp3",ByteSource.of(mp3())) {true}}.isFailure)
        assertEquals(0,files.renames)
    }
}
