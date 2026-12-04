package dev.leonidaremote.ui

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.leonidaremote.AppUi
import dev.leonidaremote.ManagerLan
import dev.leonidaremote.RadioStream
import dev.leonidaremote.research.RadioPcm
import dev.leonidaremote.research.RadioWave
import kotlinx.coroutines.*

@Composable
internal fun LocalRadioPage(ui: AppUi, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var file by remember { mutableStateOf<android.net.Uri?>(null) }
    var requested by remember(ui.host) { mutableStateOf(false) }
    var playing by remember(ui.host) { mutableStateOf(false) }
    var message by remember(ui.host) { mutableStateOf("Select a local audio file from your phone.") }
    val latestUi by rememberUpdatedState(ui)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (!playing && uri != null) { file = uri; message = "File selected. Ready to stream." }
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) requested = false }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    BackHandler { if (playing) requested = false else onBack() }
    LaunchedEffect(requested, ui.host, ui.hostConfirmed) {
        if (!requested || !ui.hostConfirmed) return@LaunchedEffect
        playing = true
        val host = ui.host
        val uri = file
        try {
            check(uri != null && ManagerLan.onSubnet(context,host)) { "Select a file and confirm PS5 on home Wi-Fi" }
            val wifi = ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
            message = "Opening radio stream…"
            withContext(Dispatchers.IO) {
                openRadioAudio(context, uri).use { wave ->
                        RadioStream(wifi.network,host).use { stream ->
                            stream.start()
                            withContext(Dispatchers.Main) { message = "Sending PCM audio. Check the AirPlay station in-game." }
                            val start = System.nanoTime()
                            var frames = 0L
                            while (true) {
                                ensureActive()
                                check(latestUi.hostConfirmed && latestUi.host == host &&
                                    ManagerLan.wifi(context)?.network == wifi.network) { "Console connection changed" }
                                val pcm = wave.next() ?: break
                                stream.send(pcm)
                                frames += RadioPcm.FRAMES
                                val deadline = start + (frames * 1000000000L / RadioPcm.RATE)
                                val wait = deadline - System.nanoTime()
                                if (wait > 0) delay((wait + 999999) / 1000000)
                                if (wait < -1000000000L) error("Stream timing fell behind")
                            }
                        }
                }
            }
            message = "File sent. Verify audio on your PS5."
        } catch (e: CancellationException) { message = "Playback stopped."; throw e }
        catch (e: Exception) { message = e.message ?: "Radio failed" }
        finally { playing = false; requested = false }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.MusicNote, "Local music")
        GhostButton("Back to radio", { if (playing) requested = false else onBack() })
        Section("Native PCM sender · Experimental") {
            Text("Enable the original custom station and select AirPlay in the car. Stop other AirPlay senders first.", color = Muted)
            Text("Choose local MP3, AAC/M4A, FLAC or PCM WAV. Supported formats depend on your Android decoder. No streaming-app capture, metadata, artwork or background playback yet.", color = Muted)
            GhostButton("Choose audio", { picker.launch(arrayOf("audio/*")) }, enabled = !playing)
            NeonButton(if (playing) "Stop" else "Play on LeonidaVI", { requested = !playing },
                modifier = Modifier.fillMaxWidth(), enabled = playing || (ui.hostConfirmed && file != null))
            Text(message, color = Cyan)
            Text("Audio is unencrypted on the trusted local network. No microphone or playback capture is used.", color = Muted)
        }
    }
}


/** A bounded source of receiver-sized 44.1 kHz stereo PCM packets. */
private interface RadioAudio : AutoCloseable {
    fun next(): ByteArray?
}

private fun openRadioAudio(context: Context, uri: Uri): RadioAudio {
    val source = context.contentResolver.openInputStream(uri) ?: error("Cannot open audio file")
    // Keep the previously implemented direct WAV path; other formats use Android's decoder.
    val wave = try { RadioWave(source) } catch (e: Exception) {
        source.close()
        return DecodedRadioAudio(context, uri)
    }
    return object : RadioAudio {
        override fun next() = wave.next()
        override fun close() = wave.close()
    }
}

/** Local-file decoding only. No capture permissions, DRM bypass or whole-file buffering. */
private class DecodedRadioAudio(context: Context, uri: Uri) : RadioAudio {
    private val extractor = MediaExtractor()
    private lateinit var decoder: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var inputEnded = false
    private var outputEnded = false
    private var pcm = ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)
    private var rate = 0
    private var channels = 0
    private var phase = 0
    private var copies = 0
    private var left: Short = 0
    private var right: Short = 0

    init {
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio track found")
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Missing audio format")
            extractor.selectTrack(track)
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(format, null, null, 0)
            decoder.start()
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    private fun setFormat(format: MediaFormat) {
        val newRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val newChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
            format.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
        check(newRate in 8000..192000 && newChannels in 1..2 &&
            encoding == AudioFormat.ENCODING_PCM_16BIT) { "Unsupported decoded PCM format (requires mono/stereo 16-bit)" }
        check(rate == 0 || (rate == newRate && channels == newChannels)) { "Audio format changed during playback" }
        rate = newRate
        channels = newChannels
    }

    private fun fill(): Boolean {
        if (pcm.hasRemaining()) return true
        val deadline = System.nanoTime() + 4000000000L
        while (!outputEnded) {
            check(System.nanoTime() < deadline) { "Audio decoder timed out" }
            if (!inputEnded) {
                val slot = decoder.dequeueInputBuffer(10000)
                if (slot >= 0) {
                    val buffer = decoder.getInputBuffer(slot) ?: error("Missing decoder input")
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded = true
                    } else {
                        decoder.queueInputBuffer(slot, 0, size, maxOf(0L, extractor.sampleTime), 0)
                        extractor.advance()
                    }
                }
            }
            when (val slot = decoder.dequeueOutputBuffer(info, 10000)) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> setFormat(decoder.outputFormat)
                else -> if (slot >= 0) {
                    try {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            if (rate == 0) setFormat(decoder.outputFormat)
                            check(info.size <= 2 * 1024 * 1024 && info.size % (channels * 2) == 0) {
                                "Invalid decoder PCM buffer"
                            }
                            val buffer = decoder.getOutputBuffer(slot) ?: error("Missing decoder output")
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val bytes = ByteArray(info.size)
                            buffer.get(bytes)
                            pcm = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                        }
                        outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    } finally {
                        decoder.releaseOutputBuffer(slot, false)
                    }
                    if (pcm.hasRemaining()) return true
                }
            }
        }
        return false
    }

    override fun next(): ByteArray? {
        val out = ByteBuffer.allocate(RadioPcm.BYTES).order(ByteOrder.LITTLE_ENDIAN)
        // Phase-accumulator conversion keeps sample count exact across packet boundaries.
        // Initial beta uses nearest-sample conversion, not a high-quality filtered resampler.
        while (out.remaining() >= 4) {
            if (copies > 0) {
                out.putShort(left).putShort(right)
                copies--
            } else {
                if (!fill()) break
                left = pcm.short
                right = if (channels == 2) pcm.short else left
                phase += RadioPcm.RATE
                copies = phase / rate
                phase %= rate
            }
        }
        return if (out.position() == 0) null else out.array()
    }

    override fun close() {
        if (::decoder.isInitialized) {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
        }
        runCatching { extractor.release() }
    }
}
