package com.example.cyberpunktcg.ui.collection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.local.collection.SetProgress
import com.example.cyberpunktcg.ui.browser.CardBrowserViewModel

// Pick one set and see its progress. Missing is offered only where unowned cards are listed.
@Composable
internal fun SetFilters(
    sets: List<SetProgress>,
    browser: CardBrowserViewModel,
    showMissing: Boolean,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val selected = sets.find { it.id == browser.uiState.setId }
    FilterChip(
        selected = selected != null,
        onClick = {
            keyboard?.hide()
            focusManager.clearFocus()
            open = true
        },
        label = {
            Text(
                selected?.name ?: stringResource(R.string.sets_filter),
                modifier = Modifier.widthIn(max = 200.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
    if (showMissing) {
        FilterChip(
            selected = browser.uiState.missingOnly,
            onClick = { browser.setMissingOnly(!browser.uiState.missingOnly) },
            label = { Text(stringResource(R.string.sets_missing)) },
        )
    }
    if (open) {
        SetProgressSheet(
            sets = sets,
            selectedId = selected?.id,
            onSelect = {
                browser.setSet(it)
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetProgressSheet(
    sets: List<SetProgress>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 20.dp)) {
            item {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.sets_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.sets_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                SetRow(selected = selectedId == null, onClick = { onSelect(null) }) {
                    Text(stringResource(R.string.sets_all), style = MaterialTheme.typography.titleSmall)
                }
            }
            items(sets, key = { it.id }) { set ->
                SetRow(selected = set.id == selectedId, onClick = { onSelect(set.id) }) {
                    Text(set.name, style = MaterialTheme.typography.titleSmall)
                    LinearProgressIndicator(
                        progress = { set.ownedCards.toFloat() / set.totalCards },
                        // The line below reads out the same numbers.
                        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                        drawStopIndicator = {},
                    )
                    Text(
                        stringResource(R.string.sets_progress, set.ownedCards, set.totalCards, set.ownedEditions, set.totalEditions),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SetRow(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}
