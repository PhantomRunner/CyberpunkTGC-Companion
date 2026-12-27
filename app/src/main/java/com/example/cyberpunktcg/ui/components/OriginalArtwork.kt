package com.example.cyberpunktcg.ui.components

import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.cyberpunktcg.R
import kotlinx.coroutines.launch

private const val MAX_ZOOM = 4f
private const val STEP_ZOOM = 2.5f

// Screen bounds of the art in the details. The dialog is another window, so window bounds differ.
internal fun LayoutCoordinates.screenBounds() = Rect(positionOnScreen(), size.toSize())

// Grow the art from the details to the full screen and back. The small copy stays visible until
// the original loads, and stays if it cannot. A downward drag follows the finger and closes only on release.
@Composable
internal fun OriginalArtwork(
    url: String,
    imagePath: String?,
    origin: () -> Rect?,
    onDrawn: () -> Unit,
    close: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // After rotation the art is already open, so do not play the opening again.
    var opened by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (opened) 1f else 0f) }
    val drag = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    val settle: AnimationSpec<Float> = if (rememberReducedMotion()) snap() else {
        spring(Spring.DampingRatioNoBouncy, CARD_STIFFNESS)
    }

    fun leave(velocity: Float = 0f) {
        if (closing) return
        closing = true
        scope.launch { drag.animateTo(0f, settle, velocity) }
        scope.launch {
            progress.animateTo(0f, settle)
            close()
        }
    }

    Dialog(
        onDismissRequest = { leave() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val surface = MaterialTheme.colorScheme.surface
        MatchDialogWindow { window ->
            // The art and the backdrop animate here. Turn off the system dialog animation and dim.
            window.setWindowAnimations(0)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        var scale by rememberSaveable { mutableFloatStateOf(1f) }
        var panX by rememberSaveable { mutableFloatStateOf(0f) }
        var panY by rememberSaveable { mutableFloatStateOf(0f) }
        var loading by remember { mutableStateOf(true) }
        var failed by remember { mutableStateOf(false) }
        var home by remember { mutableStateOf<Rect?>(null) }
        val root = remember { FocusRequester() }
        val back = remember { FocusRequester() }
        val input = LocalInputModeManager.current
        val settled by remember { derivedStateOf { progress.value == 1f } }
        val density = LocalDensity.current
        val dismissDistance = with(density) { 96.dp.toPx() }
        val dismissVelocity = with(density) { 800.dp.toPx() }
        val panStep = with(density) { 64.dp.toPx() }

        fun move(zoom: Float, by: Offset = Offset.Zero) {
            val area = home ?: return
            scale = zoom.coerceIn(1f, MAX_ZOOM)
            val maxX = area.width * (scale - 1) / 2
            val maxY = area.height * (scale - 1) / 2
            panX = (panX + by.x).coerceIn(-maxX, maxX)
            panY = (panY + by.y).coerceIn(-maxY, maxY)
        }
        fun toggleZoom() = move(if (scale > 1f) 1f else STEP_ZOOM)

        LaunchedEffect(home != null) {
            if (home == null) return@LaunchedEffect
            // Buttons take focus only in keyboard mode. The root still hears the first key press.
            if (input.inputMode == InputMode.Keyboard) back.requestFocus() else root.requestFocus()
            opened = true
            // Wait until this window has drawn the art. Only then may the small copy disappear.
            repeat(2) { withFrameNanos { } }
            onDrawn()
            if (!closing) progress.animateTo(1f, settle)
        }
        val title = stringResource(R.string.full_size)
        val transform = rememberTransformableState { zoom, shift, _ -> move(scale * zoom, shift) }
        Box(
            Modifier.fillMaxSize()
                .semantics { paneTitle = title }
                .focusRequester(root)
                .onPreviewKeyEvent { event ->
                    val action: (() -> Unit)? = when (event.key) {
                        Key.Plus, Key.Equals, Key.NumPadAdd -> ({ move(scale * 1.5f) })
                        Key.Minus, Key.NumPadSubtract -> ({ move(scale / 1.5f) })
                        Key.Escape -> ({ leave() })
                        else -> if (scale == 1f) null else when (event.key) {
                            Key.DirectionLeft -> ({ move(scale, Offset(panStep, 0f)) })
                            Key.DirectionRight -> ({ move(scale, Offset(-panStep, 0f)) })
                            Key.DirectionUp -> ({ move(scale, Offset(0f, panStep)) })
                            Key.DirectionDown -> ({ move(scale, Offset(0f, -panStep)) })
                            else -> null
                        }
                    }
                    if (action != null && event.type == KeyEventType.KeyDown) action()
                    action != null
                }
                .focusTarget(),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = progress.value * (1f - (drag.value / size.height).coerceIn(0f, 0.6f))
            }.background(surface))
            Box(
                Modifier.fillMaxSize()
                    .draggable(
                        rememberDraggableState { delta ->
                            scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
                        },
                        Orientation.Vertical,
                        enabled = scale == 1f && !closing,
                        onDragStopped = { velocity ->
                            if (drag.value > dismissDistance || (drag.value > 0f && velocity > dismissVelocity)) {
                                leave(velocity)
                            } else {
                                drag.animateTo(0f, settle, velocity)
                            }
                        },
                    )
                    .transformable(transform, canPan = { scale > 1f }, enabled = !closing)
                    .pointerInput(Unit) { detectTapGestures(onDoubleTap = { toggleZoom() }) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.aspectRatio(CARD_RATIO)
                        .onGloballyPositioned { home = it.screenBounds() }
                        .testTag("original_artwork")
                        .graphicsLayer {
                            val target = home
                            val start = origin() ?: target
                            val open = progress.value
                            val shrink = 1f - 0.3f * (drag.value / size.height).coerceIn(0f, 1f)
                            val fit = if (start == null || target == null) 1f else start.width / target.width
                            val away = if (start == null || target == null) Offset.Zero else start.center - target.center
                            scaleX = lerp(fit, scale * shrink, open)
                            scaleY = scaleX
                            translationX = lerp(away.x, panX, open)
                            translationY = lerp(away.y, panY, open) + drag.value
                            shape = RoundedCornerShape(12.dp)
                            clip = true
                        },
                ) {
                    if (loading || failed) CardArtwork(imagePath, Modifier.fillMaxSize())
                    AsyncImage(
                        model = url,
                        contentDescription = title,
                        onSuccess = { loading = false },
                        onError = { loading = false; failed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (loading && settled) CircularProgressIndicator()
            if (failed) {
                Text(
                    stringResource(R.string.art_failed),
                    Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp)
                        .graphicsLayer { alpha = progress.value },
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            FlowRow(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().safeDrawingPadding().padding(12.dp)
                    .graphicsLayer { alpha = progress.value },
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FilledTonalButton({ leave() }, Modifier.focusRequester(back)) { Text(stringResource(R.string.back)) }
                FilledTonalButton({ toggleZoom() }) {
                    Text(stringResource(if (scale > 1f) R.string.art_zoom_out else R.string.art_zoom_in))
                }
            }
        }
    }
}
