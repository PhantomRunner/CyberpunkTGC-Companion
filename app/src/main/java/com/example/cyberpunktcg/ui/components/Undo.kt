package com.example.cyberpunktcg.ui.components

import android.content.res.Resources
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalResources
import com.example.cyberpunktcg.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// Offer to put back what the last tap removed. Repeated taps on one card count as one removal.
@Stable
internal class Undo(private val scope: CoroutineScope, private val resources: Resources) {
    val host = SnackbarHostState()
    private var job: Job? = null
    private var key: String? = null
    private var count = 0

    fun removed(key: String, name: String, restore: (count: Int) -> Unit) {
        count = if (job?.isActive == true && this.key == key) count + 1 else 1
        this.key = key
        val total = count
        job?.cancel()
        job = scope.launch {
            val result = host.showSnackbar(
                message = if (total == 1) resources.getString(R.string.removed_card, name)
                else resources.getString(R.string.removed_cards, total, name),
                actionLabel = resources.getString(R.string.undo_remove),
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) restore(total)
        }
    }

    fun dismiss() {
        job?.cancel()
    }
}

internal val LocalUndo = compositionLocalOf<Undo?> { null }

@Composable
internal fun rememberUndo(): Undo {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    return remember(scope, resources) { Undo(scope, resources) }
}
