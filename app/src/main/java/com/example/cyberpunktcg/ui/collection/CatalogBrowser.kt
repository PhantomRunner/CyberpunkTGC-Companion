package com.example.cyberpunktcg.ui.collection

import com.example.cyberpunktcg.domain.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import com.example.cyberpunktcg.ui.components.CardArtworkFrame
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.local.collection.CardEntity
import com.example.cyberpunktcg.data.local.collection.CollectionPrinting
import com.example.cyberpunktcg.data.local.collection.SetProgress
import com.example.cyberpunktcg.data.local.collection.missingFromSets
import com.example.cyberpunktcg.ui.browser.CardBrowser
import com.example.cyberpunktcg.ui.browser.CardBrowserViewModel

// Show one tile per edition. Collection opens its details. Scanner asks the user to select it.
@Composable
internal fun CatalogBrowser(
    state: CollectionUiState,
    browser: CardBrowserViewModel,
    onRetry: () -> Unit,
    onOpenPrinting: ((String) -> Unit)? = null,
    sets: List<SetProgress> = emptyList(),
    editionContent: @Composable (printing: CollectionPrinting, dismiss: () -> Unit) -> Unit = { _, _ -> },
) {
    if (state.readFailed) {
        CollectionReadError(onRetry)
        return
    }
    when (state.catalog) {
        CatalogStatus.Loading -> {
            CollectionLoading()
            return
        }
        CatalogStatus.Missing -> {
            CollectionMessage(stringResource(R.string.collection_catalog_missing))
            return
        }
        CatalogStatus.Failed -> {
            CollectionMessage(stringResource(R.string.collection_catalog_failed)) {
                Button(onClick = onRetry) { Text(stringResource(R.string.collection_retry)) }
            }
            return
        }
        is CatalogStatus.Ready -> Unit
    }
    val printings = remember(state.printings, state.catalog) { state.activeCatalogPrintings() }
    if (printings == null) {
        CollectionLoading()
        return
    }

    // Filter by game card, then retain only the individual editions matching the number.
    val browserState = browser.uiState
    val query = browserState.query.trim()
    // Scanner passes no sets, so it always searches the whole catalog.
    val setId = sets.find { it.id == browserState.setId }?.id
    val missingOnly = sets.isNotEmpty() && browserState.missingOnly
    val listed = remember(printings, setId, missingOnly) {
        printings.filter { setId == null || it.cardSet.id == setId }
            .let { if (missingOnly) it.missingFromSets() else it }
    }
    val byCard = remember(listed, query) { listed.searchNumbers(query).groupBy { it.card.id } }
    val visible = remember(byCard, browser, browserState) {
        browser.visibleCards(byCard.values.map { it.first().card }) { card, term ->
            term.isCardNumber() || byCard.getValue(card.id).any { it.printing.id.equals(term, true) }
        }.flatMap { byCard.getValue(it.id) }.searchNumbers(query)
    }
    var selectedPrintingId by rememberSaveable { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    CardBrowser(
        cards = visible,
        itemKey = { it.printing.id },
        state = browserState,
        onQueryChange = browser::setQuery,
        onTypesChange = browser::setSelectedTypes,
        onColorsChange = browser::setSelectedColors,
        onSortFieldChange = browser::setSortField,
        onSortDirectionChange = browser::setSortDirection,
        extraFilters = if (sets.isEmpty()) null else {
            { SetFilters(sets, browser, showMissing = true) }
        },
        extraFiltersActive = setId != null || missingOnly,
        onResetExtraFilters = {
            browser.setSet(null)
            browser.setMissingOnly(false)
        },
        emptyMessage = stringResource(if (listed.isEmpty()) R.string.sets_complete else R.string.no_cards_found),
    ) { edition ->
        CollectionCardPreview(
            printing = edition,
            footer = {
                PrintingLabel(edition)
                Text(stringResource(R.string.collection_owned_count, edition.quantity))
            },
            actionLabel = stringResource(
                if (onOpenPrinting != null) R.string.card_details else R.string.collection_choose_edition,
            ),
            place = if (onOpenPrinting != null) "all/${edition.printing.id}" else null,
            onClick = {
                keyboard?.hide()
                focusManager.clearFocus()
                if (onOpenPrinting != null) onOpenPrinting(edition.printing.id)
                else selectedPrintingId = edition.printing.id
            },
        )
    }

    visible.find { it.printing.id == selectedPrintingId }?.let { edition ->
        EditionPicker(
            editions = listOf(edition),
            saveFailed = state.saveFailed,
            onDismiss = { selectedPrintingId = null },
            editionContent = editionContent,
        )
    }
}

// Show each edition with either count buttons or a Select button.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditionPicker(
    editions: List<CollectionPrinting>,
    saveFailed: Boolean,
    onDismiss: () -> Unit,
    editionContent: @Composable (printing: CollectionPrinting, dismiss: () -> Unit) -> Unit,
) {
    val card = editions.first().card
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.collection_choose_edition),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(card.name, style = MaterialTheme.typography.bodyLarge)
                    if (card.subtitle.isNotBlank()) {
                        Text(
                            card.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (saveFailed) QuantitySaveError()
                }
            }
            items(editions, key = { it.printing.id }) { printing ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CardArtworkFrame(printing.printing.imagePath, card.color, Modifier.width(78.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                PrintingLabel(printing, includeVariantAndFinish = true)
                            }
                        }
                        editionContent(printing, onDismiss)
                    }
                }
            }
        }
    }
}
