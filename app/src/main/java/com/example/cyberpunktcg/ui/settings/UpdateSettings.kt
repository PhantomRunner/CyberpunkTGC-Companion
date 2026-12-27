package com.example.cyberpunktcg.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.BuildConfig
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.update.UpdateState
import com.example.cyberpunktcg.update.UpdateStep

@Composable
internal fun UpdateSettings(
    state: UpdateState,
    automatic: Boolean,
    unsavedDeck: Boolean,
    onAutomaticChange: (Boolean) -> Unit,
    onCheckOrInstall: () -> Unit,
) {
    if (BuildConfig.DEBUG) {
        Text(stringResource(R.string.update_test_build))
        return
    }
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier
                .toggleable(value = automatic, role = Role.Switch, onValueChange = onAutomaticChange)
                .heightIn(min = 70.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.update_automatic), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.update_automatic_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = automatic, onCheckedChange = null)
        }
    }
    val version = state.version.orEmpty()
    Text(
        when (state.step) {
            UpdateStep.IDLE -> stringResource(R.string.update_installed, BuildConfig.VERSION_NAME)
            UpdateStep.CHECKING -> stringResource(R.string.update_checking)
            UpdateStep.CURRENT -> stringResource(R.string.update_current, BuildConfig.VERSION_NAME)
            UpdateStep.DOWNLOADING -> stringResource(R.string.update_downloading, version)
            UpdateStep.READY -> stringResource(R.string.update_ready, version)
            UpdateStep.INSTALLING -> stringResource(R.string.update_installing, version)
            UpdateStep.NO_CONNECTION -> stringResource(R.string.update_no_connection)
            UpdateStep.REJECTED -> stringResource(R.string.update_rejected, version)
            UpdateStep.FAILED -> stringResource(R.string.update_failed)
        },
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (state.step == UpdateStep.DOWNLOADING) {
        LinearProgressIndicator(progress = { state.percent / 100f }, modifier = Modifier.fillMaxWidth())
    }
    // Installing restarts the app, and deck edits live only in memory until they are saved.
    val saveFirst = state.step == UpdateStep.READY && unsavedDeck
    if (saveFirst) Text(stringResource(R.string.update_save_deck), color = MaterialTheme.colorScheme.error)
    Button(onClick = onCheckOrInstall, enabled = !state.busy && !saveFirst) {
        Text(stringResource(if (state.step == UpdateStep.READY) R.string.update_install else R.string.update_check))
    }
}
