package dev.leonidaremote.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.leonidaremote.vice.ViceQr
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Live invitation scan. A decoded ID is returned for review and never joins a session. */
@Composable
internal fun ViceLiveScanner(onInvitation: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var message by remember { mutableStateOf("Point the camera at an invitation QR. Scanning does not connect.") }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) {
        if (!granted) request.launch(Manifest.permission.CAMERA)
    }
    if (!granted) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Camera permission is off. You can still scan an invitation image.", color = Muted)
            GhostButton("Close camera", onClose)
        }
        return
    }
    val delivered = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    Text(message, color = Cyan)
    AndroidView(
        factory = { viewContext ->
            val previewView = PreviewView(viewContext)
            val mainExecutor = ContextCompat.getMainExecutor(viewContext)
            val future = ProcessCameraProvider.getInstance(viewContext)
            future.addListener({
                val provider = runCatching { future.get() }.getOrElse {
                    message = "This camera could not be opened. Use Scan invitation from QR image instead."
                    return@addListener
                }
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { image ->
                    try {
                        if (delivered.get()) return@setAnalyzer
                        val plane = image.planes.firstOrNull() ?: return@setAnalyzer
                        val buffer = plane.buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        val id = ViceQr.decodeLuminance(image.width, image.height, plane.rowStride, bytes)
                        if (delivered.compareAndSet(false, true)) mainExecutor.execute { onInvitation(id) }
                    } catch (_: Exception) {
                        // The next frame is another attempt. Malformed codes stay rejected.
                    } finally {
                        image.close()
                    }
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }.onFailure { message = "No camera is available. Use Scan invitation from QR image instead." }
            }, ContextCompat.getMainExecutor(viewContext))
            previewView
        },
        modifier = Modifier.fillMaxWidth().height(240.dp),
        onRelease = { view ->
            runCatching { ProcessCameraProvider.getInstance(view.context).get().unbindAll() }
        },
    )
    GhostButton("Close camera", onClose)
}
