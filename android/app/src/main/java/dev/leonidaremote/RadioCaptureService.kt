package dev.leonidaremote

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import dev.leonidaremote.research.RadioPcm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User-consented Android playback capture. No microphone, screen frames or saved recordings. */
class RadioCaptureService : Service() {
    data class Status(val active: Boolean = false, val message: String = "Android playback not streaming.")
    companion object {
        private const val START = "dev.leonidaremote.radio.START"
        private const val STOP = "dev.leonidaremote.radio.STOP"
        private const val CHANNEL = "leonida_radio_capture"
        private const val NOTIFICATION = 1261
        private val mutableStatus = MutableStateFlow(Status())
        val status = mutableStatus.asStateFlow()

        fun start(context: Context, host: String, resultCode: Int, data: Intent) {
            require(Build.VERSION.SDK_INT >= 29 && resultCode == Activity.RESULT_OK)
            require(ManagerLan.onSubnet(context, host))
            check(!status.value.active) { "A radio capture session is already active" }
            val intent = Intent(context, RadioCaptureService::class.java).setAction(START)
                .putExtra("host", host).putExtra("result", resultCode).putExtra("consent", data)
            ContextCompat.startForegroundService(context, intent)
        }
        fun stop(context: Context) {
            context.startService(Intent(context, RadioCaptureService::class.java).setAction(STOP))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var stopRequested = false
    @Volatile private var destroyed = false
    private var projection: MediaProjection? = null
    private var worker: Thread? = null
    private val callback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopRequested = true
            if (!destroyed && worker == null) finish("Android ended playback sharing.")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java) ?: error("Notification service unavailable")
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Leonida radio", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0,
            Intent(this, RadioCaptureService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("LeonidaRemote radio")
            .setContentText("Sharing permitted Android media audio with your PS5")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_pause, "Stop sharing", stop).build())
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            stopRequested = true
            projection?.stop()
            if (worker == null) finish("Playback sharing stopped.")
            else mutableStatus.value = Status(true, "Stopping playback sharing…")
            return START_NOT_STICKY
        }
        if (intent == null || intent.action != START) { stopSelf(); return START_NOT_STICKY }
        if (worker != null) return START_NOT_STICKY
        try {
            check(Build.VERSION.SDK_INT >= 29) { "Android 10 or newer required" }
            // Android 14+ requires foreground mediaProjection service before obtaining the token.
            startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            check(checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                "Android audio permission was not granted"
            }
            val host = intent.getStringExtra("host").orEmpty()
            check(ManagerLan.onSubnet(this, host)) { "Confirmed PS5 is not on home Wi-Fi" }
            val wifi = ManagerLan.wifi(this) ?: error("Wi-Fi unavailable")
            val resultCode = intent.getIntExtra("result", Activity.RESULT_CANCELED)
            val data = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra("consent", Intent::class.java)
                else intent.getParcelableExtra<Intent>("consent")
            check(resultCode == Activity.RESULT_OK && data != null) { "Playback sharing was not approved" }
            val manager = getSystemService(MediaProjectionManager::class.java) ?: error("Media projection unavailable")
            val session = manager.getMediaProjection(resultCode, data) ?: error("Android refused playback sharing")
            projection = session
            session.registerCallback(callback, handler)
            stopRequested = false
            mutableStatus.value = Status(true, "Connecting to LeonidaVI…")
            worker = Thread({
                val result = try {
                    capture(host, wifi, session)
                    "Playback sharing stopped."
                } catch (e: Exception) {
                    if (stopRequested) "Playback sharing stopped." else e.message ?: "Android audio streaming failed."
                }
                handler.post { if (!destroyed) finish(result) }
            }, "leonida-radio-capture").apply { start() }
        } catch (e: Exception) {
            finish(e.message ?: "Could not start playback capture.")
        }
        return START_NOT_STICKY
    }

    @android.annotation.TargetApi(29)
    @Suppress("MissingPermission")
    private fun capture(host: String, wifi: ManagerLan.Wifi, session: MediaProjection) {
        val config = AudioPlaybackCaptureConfiguration.Builder(session)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .build()
        val format = AudioFormat.Builder().setSampleRate(RadioPcm.RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val minimum = AudioRecord.getMinBufferSize(RadioPcm.RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        check(minimum > 0) { "Android cannot provide compatible stereo audio capture" }
        val record = AudioRecord.Builder().setAudioFormat(format)
            .setAudioPlaybackCaptureConfig(config).setBufferSizeInBytes(maxOf(minimum, RadioPcm.BYTES * 4)).build()
        try {
            check(record.state == AudioRecord.STATE_INITIALIZED && record.sampleRate == RadioPcm.RATE &&
                record.channelCount == 2 && record.audioFormat == AudioFormat.ENCODING_PCM_16BIT) {
                "Android audio capture format not supported"
            }
            if (stopRequested) return
            RadioStream(wifi.network, host).use { stream ->
                stream.start()
                if (stopRequested) return
                record.startRecording()
                check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Android audio capture did not start" }
                if (!stopRequested && !destroyed) mutableStatus.value = Status(true,
                    "Streaming permitted media. Open your music app; apps that block capture may be silent.")
                val bytes = ByteArray(RadioPcm.BYTES)
                while (!stopRequested && !destroyed) {
                    check(ManagerLan.wifi(this)?.network == wifi.network && ManagerLan.onSubnet(this, host)) {
                        "Wi-Fi or console route changed; sharing stopped"
                    }
                    var filled = 0
                    val deadline = System.nanoTime() + 3000000000L
                    while (filled < bytes.size && !stopRequested && !destroyed) {
                        val n = record.read(bytes, filled, bytes.size - filled, AudioRecord.READ_NON_BLOCKING)
                        check(n >= 0) { "Android audio capture ended ($n)" }
                        if (n == 0) {
                            check(System.nanoTime() < deadline) { "No playback capture data" }
                            Thread.sleep(5)
                        } else filled += n
                    }
                    if (filled != bytes.size || stopRequested || destroyed) break
                    stream.send(bytes)
                }
            }
        } finally {
            runCatching { record.stop() }
            record.release()
        }
    }

    private fun finish(message: String) {
        stopRequested = true
        worker = null
        projection?.let { session ->
            runCatching { session.unregisterCallback(callback) }
            runCatching { session.stop() }
        }
        projection = null
        mutableStatus.value = Status(false, message)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        destroyed = true
        stopRequested = true
        projection?.let {
            runCatching { it.unregisterCallback(callback) }
            runCatching { it.stop() }
        }
        projection = null
        if (mutableStatus.value.active) mutableStatus.value = Status(false, "Playback sharing stopped.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
