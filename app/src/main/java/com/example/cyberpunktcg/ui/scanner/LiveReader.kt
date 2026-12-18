package com.example.cyberpunktcg.ui.scanner

import android.os.SystemClock
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

// CameraX supplies just the latest frame. All callbacks run on the main executor.
// Keep the proxy open while ML Kit is using its underlying image.
internal class LiveReader(
    private val onText: (String) -> Unit,
    private val failed: () -> Unit,
) : ImageAnalysis.Analyzer, AutoCloseable {
    private val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var nextRead = 0L
    private var disposed = false
    private var reading = false

    @ExperimentalGetImage
    override fun analyze(frame: ImageProxy) {
        val image = frame.image
        val now = SystemClock.elapsedRealtime()
        if (image == null || disposed || reading || now < nextRead) {
            frame.close()
            return
        }
        nextRead = now + 650
        reading = true
        try {
            reader.process(InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees))
                .addOnCompleteListener { result ->
                    release(frame)
                    if (!disposed) {
                        if (result.isSuccessful) onText(result.result.text) else failed()
                    }
                }
        } catch (_: RuntimeException) {
            release(frame)
            if (!disposed) failed()
        }
    }

    private fun release(frame: ImageProxy) {
        frame.close()
        reading = false
        if (disposed) reader.close()
    }

    override fun close() {
        disposed = true
        if (!reading) reader.close()
    }
}
