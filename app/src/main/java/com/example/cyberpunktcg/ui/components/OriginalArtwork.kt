package com.example.cyberpunktcg.ui.components

import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.cyberpunktcg.R

@Composable
internal fun OriginalArtwork(url: String, close: () -> Unit, failure: () -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Box(contentAlignment = Alignment.Center) {
                var scale by remember { mutableFloatStateOf(1f) }
                var pan by remember { mutableStateOf(Offset.Zero) }
                var loading by remember { mutableStateOf(true) }
                val state = rememberTransformableState { zoom, move, _ ->
                    scale = (scale * zoom).coerceIn(1f, 4f)
                    pan = if (scale == 1f) Offset.Zero else pan + move
                }
                AsyncImage(
                    model = url,
                    contentDescription = stringResource(R.string.full_size),
                    onSuccess = { loading = false },
                    onError = { failure() },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        val maxX = size.width * (scale - 1) / 2
                        val maxY = size.height * (scale - 1) / 2
                        translationX = pan.x.coerceIn(-maxX, maxX)
                        translationY = pan.y.coerceIn(-maxY, maxY)
                    }.transformable(state),
                )
                if (loading) CircularProgressIndicator()
                FilledTonalButton(close, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)) {
                    Text(stringResource(R.string.back))
                }
            }
        }
    }
}
