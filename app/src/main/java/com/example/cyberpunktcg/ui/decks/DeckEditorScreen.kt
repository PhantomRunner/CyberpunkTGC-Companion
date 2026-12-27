package com.example.cyberpunktcg.ui.decks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.ui.components.LocalUndo
import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.domain.DeckValidation
import com.example.cyberpunktcg.domain.calculateDeckStatistics

// Show the current draft. Send name and card changes to the ViewModel.
@Composable
internal fun DeckEditorScreen(
    deck: Deck?,
    validation: DeckValidation?,
    onBack: () -> Unit,
    legends: List<Card>,
    onlyOwned: Boolean,
    onToggleOwned: () -> Unit,
    onRemoveCard: (String, Boolean) -> Unit,
    onRestoreCard: (id: String, side: Boolean, count: Int, index: Int) -> Unit,
    canAddCard: (String, Boolean) -> Boolean,
    onAddCard: (String, Boolean) -> Unit,
    onTransfer: (String, Boolean, String?) -> Unit,
    onRemoveIncompatible: (Boolean?) -> Unit,
    ownedQuantity: (String) -> Int,
    mainCards: List<Card>,
    isSaving: Boolean,
    onAddCards: (Boolean) -> Unit,
    onPreview: () -> Unit,
    onOpenCard: (String) -> Unit,
    hasUnsavedChanges: Boolean,
    onNameChange: (String) -> Unit,
    canAddLegend: (String) -> Boolean,
    onAddLegend: (String) -> Unit,
    onRemoveLegend: (String) -> Unit,
    onRestoreLegend: (id: String, index: Int) -> Unit,
    onSaveDraft: () -> Unit,
    onBackToDecks: () -> Unit,
    missingListed: Boolean,
    onAddMissing: () -> Unit,
) {
    // Check for unsaved edits from both the Android Back button and the top bar.
    BackHandler(onBack = onBack)
    if (deck == null) {
        DeckNotFoundScreen(onBackToDecks)
        return
    }
    val focusManager = LocalFocusManager.current
    val undo = LocalUndo.current
    // Keep these choices after rotation. Start again for a different deck.
    var showLegendPicker by rememberSaveable(deck.id) { mutableStateOf(false) }
    var showChecks by rememberSaveable(deck.id) { mutableStateOf(false) }
    var showStatistics by rememberSaveable(deck.id) { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    // Use the stored IDs to find the card details for each tile.
    var side by rememberSaveable(deck.id) { mutableStateOf(false) }
    var swap by rememberSaveable(deck.id) { mutableStateOf<String?>(null) }
    var clear by rememberSaveable(deck.id) { mutableStateOf<String?>(null) }
    val blocked = validation?.incompatibleIds.orEmpty()
    val mainBad = deck.items.filter { it.cardId in blocked }.sumOf { it.quantity }
    val sideBad = deck.sideboard.filter { it.cardId in blocked }.sumOf { it.quantity }
    val selectedMain = (if (side) deck.sideboard else deck.items).mapNotNull { item ->
        mainCards.firstOrNull { it.id == item.cardId }?.let { card -> card to item.quantity }
    }
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    // Use the same Save and Preview buttons at the bottom or inside the grid.
    val draftActions: @Composable () -> Unit = {
        DeckDraftActions(
            hasUnsavedChanges = hasUnsavedChanges,
            canSave = deck.name.isNotBlank() && hasUnsavedChanges && !isSaving,
            onPreview = {
                focusManager.clearFocus()
                onPreview()
            },
            onSave = {
                focusManager.clearFocus()
                onSaveDraft()
            },
        )
    }
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val contentWidth = maxWidth.coerceAtMost(820.dp)
        // Put the buttons in the grid if the keyboard or large text leaves too little room
        // below.
        val pinActions = maxHeight >= 360.dp * fontScale
        val spacing = 12.dp
        Column(modifier = Modifier.widthIn(max = contentWidth).fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(236.dp * fontScale),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = gridState,
                contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                item(key = "editor_header", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = deck.name,
                            onValueChange = onNameChange,
                            label = { Text(stringResource(R.string.deck_name)) },
                            singleLine = true,
                            isError = deck.name.isBlank(),
                            supportingText = if (deck.name.isBlank()) {
                                { Text(stringResource(R.string.deck_name_required)) }
                            } else null,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        )
                        // When the buttons are in the grid, they scroll with the name field.
                        if (!pinActions) draftActions()
                    }
                }
                if (validation != null) {
                    if (validation.missingCount > 0 || validation.incompatibleIds.isNotEmpty()) {
                        item(key = "draft_status", span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                if (validation.missingCount > 0) {
                                    Text(stringResource(R.string.missing_total, validation.missingCount),
                                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                    AddToShopping(missingListed, onAddMissing)
                                }
                                if (validation.incompatibleIds.isNotEmpty()) {
                                    Text(stringResource(R.string.section_conflicts, mainBad, sideBad),
                                        color = MaterialTheme.colorScheme.error)
                                    TextButton(onClick = { clear = "all" }) { Text(stringResource(R.string.remove_incompatible)) }
                                }
                            }
                        }
                    }
                    item(key = "checks_toggle", span = { GridItemSpan(maxLineSpan) }) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
                        ) {
                            Text(
                                stringResource(if (validation.hasWarnings) R.string.deck_checks_attention else R.string.deck_no_basic_warnings),
                                modifier = Modifier.align(Alignment.CenterVertically),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (validation.hasWarnings) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { showChecks = !showChecks }) {
                                Text(stringResource(if (showChecks) R.string.hide_deck_checks else R.string.show_deck_checks))
                            }
                        }
                    }
                    // Keep the warning label visible. Show the full list of checks when asked.
                    if (showChecks) {
                        item(key = "checks_details", span = { GridItemSpan(maxLineSpan) }) {
                            DeckValidationSummary(validation)
                        }
                    }
                }
                item(key = "statistics_toggle", span = { GridItemSpan(maxLineSpan) }) {
                    // Keep the button as wide as its label.
                    Box {
                        TextButton(onClick = { showStatistics = !showStatistics }) {
                            Text(stringResource(if (showStatistics) R.string.statistics_hide else R.string.statistics_show))
                        }
                    }
                }
                if (showStatistics) {
                    item(key = "statistics", span = { GridItemSpan(maxLineSpan) }) {
                        DeckStatisticsPanel(remember(deck.items, mainCards) { calculateDeckStatistics(deck.items, mainCards) })
                    }
                }
                item(key = "legends_heading", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            stringResource(R.string.deck_legend_count, deck.legendIds.size),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                item(key = "legend_slots", span = { GridItemSpan(maxLineSpan) }) {
                    DeckEditorLegends(
                        legendIds = deck.legendIds,
                        legends = legends,
                        onChooseLegend = {
                            focusManager.clearFocus()
                            showLegendPicker = true
                        },
                        onRemoveLegend = { id ->
                            val index = deck.legendIds.indexOf(id)
                            onRemoveLegend(id)
                            undo?.removed("legend/$id", legends.firstOrNull { it.id == id }?.name.orEmpty()) {
                                onRestoreLegend(id, index)
                            }
                        },
                        onOpenCard = onOpenCard,
                    )
                }
                item(key = "main_heading", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(!side, { side = false }, label = {
                                Text(stringResource(R.string.deck_main_count, deck.mainCardCount))
                            })
                            FilterChip(side, { side = true }, label = {
                                Text(stringResource(R.string.side_count, deck.sideCount))
                            })
                        }
                        if (deck.sideCount in 1..6) {
                            Text(stringResource(R.string.side_need, 7 - deck.sideCount), color = MaterialTheme.colorScheme.error)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = {
                                focusManager.clearFocus()
                                onAddCards(side)
                            }) { Text(stringResource(if (side) R.string.add_side else R.string.add_cards)) }
                            val count = if (side) sideBad else mainBad
                            if (count > 0) TextButton({ clear = if (side) "side" else "main" }) {
                                Text(stringResource(R.string.clear_here, count))
                            }
                        }
                    }
                }
                if (selectedMain.isEmpty()) {
                    item(key = "no_main", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            stringResource(if (side) R.string.no_side else R.string.no_main_cards),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(selectedMain, key = { (card, _) -> "main_${card.id}" }) { (card, quantity) ->
                    DeckEditorMainCard(
                        card = card,
                        quantity = quantity,
                        validation = validation,
                        onClick = { onOpenCard(card.id) },
                        onRemove = {
                            val index = (if (side) deck.sideboard else deck.items).indexOfFirst { it.cardId == card.id }
                            onRemoveCard(card.id, side)
                            // The plus button undoes the rest. It cannot bring back a row or a blocked card.
                            if (quantity == 1 || !canAddCard(card.id, side)) {
                                undo?.removed("$side/${card.id}", card.name) { onRestoreCard(card.id, side, it, index) }
                            }
                        },
                        canAdd = canAddCard(card.id, side),
                        onAdd = { onAddCard(card.id, side) },
                        total = deck.allItems.filter { it.cardId == card.id }.sumOf { it.quantity },
                        side = side,
                        onMove = {
                            if (!side && deck.sideCount == 7) swap = card.id
                            else onTransfer(card.id, side, null)
                        },
                        owned = ownedQuantity(card.id),
                    )
                }
            }
            if (pinActions) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Box(Modifier.padding(start = 20.dp, top = 8.dp, end = 20.dp)) { draftActions() }
                }
            }
        }
    }
    // The ownership switch is shared with the Main picker.
    clear?.let { mode ->
        val count = when (mode) {
            "side" -> sideBad
            "main" -> mainBad
            else -> mainBad + sideBad
        }
        AlertDialog(
            onDismissRequest = { clear = null },
            title = { Text(stringResource(R.string.confirm_clear, count)) },
            text = { Text(stringResource(R.string.stash_unchanged)) },
            confirmButton = {
                Button({
                    onRemoveIncompatible(if (mode == "all") null else mode == "side")
                    clear = null
                }) { Text(stringResource(R.string.delete_deck)) }
            },
            dismissButton = { TextButton({ clear = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    swap?.let { moving ->
        AlertDialog(
            onDismissRequest = { swap = null },
            title = { Text(stringResource(R.string.swap_side)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val options = deck.sideboard.filter { it.cardId != moving && it.cardId !in blocked }
                    if (options.isEmpty()) Text(stringResource(R.string.no_swap))
                    options.forEach { row ->
                        val card = mainCards.firstOrNull { it.id == row.cardId } ?: return@forEach
                        TextButton({ onTransfer(moving, false, card.id); swap = null }) {
                            Text(listOf(card.name, card.subtitle).filter(String::isNotBlank).joinToString(": "))
                        }
                    }
                }
            },
            confirmButton = { TextButton({ swap = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (showLegendPicker) {
        DeckEditorLegendPicker(
            choices = legends.filter { !onlyOwned || ownedQuantity(it.id) > 0 },
            onlyOwned = onlyOwned,
            onToggleOwned = onToggleOwned,
            ownedQuantity = ownedQuantity,
            canAddLegend = canAddLegend,
            onSelectLegend = { id ->
                onAddLegend(id)
                showLegendPicker = false
            },
            onDismiss = { showLegendPicker = false },
        )
    }
}

// Preview stays available. Save needs a name, unsaved edits and no write in progress.
@Composable
private fun DeckDraftActions(
    hasUnsavedChanges: Boolean,
    canSave: Boolean,
    onPreview: () -> Unit,
    onSave: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(if (hasUnsavedChanges) R.string.unsaved_changes else R.string.draft_saved),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            TextButton(onClick = onPreview) { Text(stringResource(R.string.preview_deck_action)) }
            Button(onClick = onSave, enabled = canSave) { Text(stringResource(R.string.save_draft)) }
        }
    }
}
