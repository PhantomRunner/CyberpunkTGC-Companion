package com.example.cyberpunktcg.ui.components

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import kotlinx.coroutines.flow.first

// Settle without overshoot. A spring keeps its speed when Back reverses it halfway.
internal const val CARD_STIFFNESS = 380f

// Remember which tile opened the details, so its art can fly there and back.
@Stable
@OptIn(ExperimentalSharedTransitionApi::class)
internal class CardTransition(
    val shared: SharedTransitionScope,
    val reducedMotion: Boolean,
    lastPlace: MutableState<String?>,
) {
    var place by lastPlace
    var returnFocus by mutableStateOf(false)
}

internal val LocalCardTransition = compositionLocalOf<CardTransition?> { null }
internal val LocalCardScreen = compositionLocalOf<AnimatedVisibilityScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun CardTransitionLayout(modifier: Modifier, content: @Composable () -> Unit) {
    val reducedMotion = rememberReducedMotion()
    val place = rememberSaveable { mutableStateOf<String?>(null) }
    SharedTransitionLayout(modifier) {
        val transition = remember(this, reducedMotion) { CardTransition(this, reducedMotion, place) }
        CompositionLocalProvider(LocalCardTransition provides transition, content = content)
    }
}

// Mark the art that stays in place between a tile and the details. A null place does nothing.
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.cardAnchor(place: String?): Modifier {
    val transition = LocalCardTransition.current
    val screen = LocalCardScreen.current
    if (place == null || transition == null || screen == null || transition.reducedMotion) return this
    return with(transition.shared) {
        sharedElement(
            rememberSharedContentState("card/$place"),
            screen,
            boundsTransform = { _, _ ->
                spring(Spring.DampingRatioNoBouncy, CARD_STIFFNESS, Rect.VisibilityThreshold)
            },
        )
    }
}

// Remember the tile on click. With a keyboard, put focus back on it after the details close.
@Composable
internal fun rememberCardOpener(place: String?, onOpen: () -> Unit): Pair<Modifier, () -> Unit> {
    val transition = LocalCardTransition.current
    val screen = LocalCardScreen.current
    if (place == null || transition == null || screen == null) return Modifier to onOpen
    val focus = remember { FocusRequester() }
    val input = LocalInputModeManager.current
    val showing = screen.transition.targetState == EnterExitState.Visible
    LaunchedEffect(showing) {
        if (!showing || !transition.returnFocus || transition.place != place) return@LaunchedEffect
        screen.awaitSettled()
        transition.returnFocus = false
        if (input.inputMode == InputMode.Keyboard) focus.requestFocus()
    }
    return Modifier.focusRequester(focus) to {
        transition.place = place
        onOpen()
    }
}

// Tell the tile that details were open. Move keyboard focus here once the art has landed.
@Composable
internal fun rememberDetailsFocus(): FocusRequester {
    val focus = remember { FocusRequester() }
    val transition = LocalCardTransition.current
    val screen = LocalCardScreen.current
    val input = LocalInputModeManager.current
    var arrived by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        transition?.returnFocus = true
        if (arrived) return@LaunchedEffect
        screen?.awaitSettled()
        arrived = true
        if (input.inputMode == InputMode.Keyboard) focus.requestFocus()
    }
    return focus
}

private suspend fun AnimatedVisibilityScope.awaitSettled() {
    snapshotFlow { transition.currentState == EnterExitState.Visible && !transition.isRunning }.first { it }
}

// Android's "Remove animations" switch sets this scale to zero. Follow it while the app is open.
@Composable
internal fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var reduced by remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced = read() }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}
