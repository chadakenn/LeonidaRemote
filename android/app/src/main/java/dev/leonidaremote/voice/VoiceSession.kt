package dev.leonidaremote.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlin.math.abs

/** Local, foreground microphone test. No peer, socket, file, or media projection. */
internal class VoiceMic(context: Context) : WebRtc {
    private val context = context.applicationContext
    private var attached = false
    private var recorder: AudioRecord? = null
    private val samples = ShortArray(640)

    override fun attach() { attached = true }
    override fun detach() {
        attached = false
        stopCapture()
    }
    override fun setLocalStream(stream: VoiceStream?) {
        if (stream == null) stopCapture()
    }
    override fun setRemoteStreams(streams: List<VoiceStream>) = Unit
    override fun onTrack(stream: VoiceStream) { startCapture() }

    @SuppressLint("MissingPermission")
    private fun startCapture() {
        check(attached)
        check(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        if (recorder != null) return
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(min > 0)
        val audio = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 2, 3200))
        try {
            check(audio.state == AudioRecord.STATE_INITIALIZED)
            audio.startRecording()
            check(audio.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            recorder = audio
        } catch (failure: Exception) {
            runCatching { audio.release() }
            throw failure
        }
    }

    /** Nonblocking local level measurement; samples never leave this object. */
    fun level(): Float {
        val audio = recorder ?: return 0f
        try {
            val n = audio.read(samples, 0, samples.size, AudioRecord.READ_NON_BLOCKING)
            check(n >= 0)
            var peak = 0
            for (i in 0 until n) peak = maxOf(peak, abs(samples[i].toInt()))
            return (peak / 32768f).coerceIn(0f, 1f)
        } finally {
            samples.fill(0)
        }
    }

    fun stopCapture() {
        val audio = recorder
        recorder = null
        if (audio != null) {
            runCatching { audio.stop() }
            runCatching { audio.release() }
        }
        samples.fill(0)
    }
}
