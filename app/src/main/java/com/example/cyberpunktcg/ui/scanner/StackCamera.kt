package com.example.cyberpunktcg.ui.scanner

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.cyberpunktcg.R
import java.util.concurrent.Executors
import kotlin.math.min

private const val GUIDE = 0.92f
private const val CARD_RATIO = 0.716f

// Sample only the guide on the Y plane. Allocate upright, cropped RGB pixels only on acceptance.
private class StackAnalyzer(
    private val ready: (Bitmap) -> Unit,
    private val failure: () -> Unit,
) : ImageAnalysis.Analyzer {
    private val motion = CardMotion()
    override fun analyze(image: ImageProxy) {
        try {
            val rotation = image.imageInfo.rotationDegrees
            val landscape = rotation == 90 || rotation == 270
            val ratio = if (landscape) 1f / CARD_RATIO else CARD_RATIO
            val w = (min(image.width.toFloat(), image.height * ratio) * GUIDE).toInt()
            val h = (w / ratio).toInt()
            val left = (image.width - w) / 2
            val top = (image.height - h) / 2
            val crop = Rect(left, top, left + w, top + h)
            val plane = image.planes[0]
            val data = plane.buffer
            val cols = if (landscape) CardMotion.HEIGHT else CardMotion.WIDTH
            val rows = if (landscape) CardMotion.WIDTH else CardMotion.HEIGHT
            val pixels = IntArray(cols * rows) { n ->
                val x = crop.left + ((n % cols) * 2 + 1) * w / (cols * 2)
                val y = crop.top + ((n / cols) * 2 + 1) * h / (rows * 2)
                val center = y * plane.rowStride + x * plane.pixelStride
                val dx = (w / (cols * 4)) * plane.pixelStride
                val dy = (h / (rows * 4)) * plane.rowStride
                fun luma(offset: Int) = data.get(center + offset).toInt() and 255
                (luma(0) + luma(dx) + luma(-dx) + luma(dy) + luma(-dy)) / 5
            }
            if (!motion.frame(pixels, SystemClock.elapsedRealtime())) return
            val raw = image.toBitmap()
            val result = try {
                Bitmap.createBitmap(raw, crop.left, crop.top, w, h,
                    Matrix().apply { postRotate(rotation.toFloat()) }, true)
            } finally {
                raw.recycle()
            }
            ready(result)
        } catch (_: RuntimeException) {
            failure()
        } finally {
            image.close()
        }
    }
}

@Composable
internal fun StackCamera(modifier: Modifier, model: StackViewModel, failed: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val description = stringResource(R.string.camera_preview)
    val error by rememberUpdatedState(failed)
    val view = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            contentDescription = description
        }
    }
    DisposableEffect(view, owner) {
        val ui = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val preview = Preview.Builder().build()
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(
                ResolutionStrategy(Size(1440, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
            ).build())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var info: CameraInfo? = null
        var disposed = false
        val watcher = Observer<CameraState> { if (!disposed && it.error != null) error() }
        val analyzer = StackAnalyzer(
            { bitmap -> ui.execute { if (!disposed) model.frame(bitmap) else bitmap.recycle() } },
            { ui.execute { if (!disposed) error() } },
        )
        future.addListener({
            if (!disposed) {
                try {
                    provider = future.get()
                    preview.surfaceProvider = view.surfaceProvider
                    analysis.setAnalyzer(worker, analyzer)
                    info = provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis).cameraInfo
                    info?.cameraState?.observe(owner, watcher)
                } catch (_: Exception) {
                    error()
                }
            }
        }, ui)
        onDispose {
            disposed = true
            info?.cameraState?.removeObserver(watcher)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            worker.shutdown()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.aspectRatio(CARD_RATIO), contentAlignment = Alignment.Center) {
            AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize(GUIDE).border(2.dp, Color.White, RoundedCornerShape(10.dp)))
        }
    }
}
