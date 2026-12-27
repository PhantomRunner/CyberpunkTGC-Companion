package com.example.cyberpunktcg.ui.scanner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import androidx.compose.ui.platform.LocalContext
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.ui.collection.fullTitle
import com.example.cyberpunktcg.ui.components.CardResultRow
import com.example.cyberpunktcg.ui.components.LocalUndo
import com.example.cyberpunktcg.ui.components.SearchDialog
import com.example.cyberpunktcg.data.local.collection.CollectionPrinting
import com.example.cyberpunktcg.domain.*
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.ui.collection.EditionPicker
import com.example.cyberpunktcg.ui.decks.DecksViewModel

@Composable
internal fun StackReview(
    stack: ScanStack,
    model: StackViewModel,
    decks: DecksViewModel,
    plan: ScanPlan?,
    modifier: Modifier,
    manual: Boolean,
    showManual: (Boolean) -> Unit,
    recoverable: Deck?,
    useDraft: Boolean,
    toggleDraft: () -> Unit,
    discard: () -> Unit,
    resume: (String?) -> Unit,
    confirm: () -> Unit,
) {
    var editKey by rememberSaveable { mutableStateOf<String?>(null) }
    var chooseKey by rememberSaveable { mutableStateOf<String?>(null) }
    val stash = stack.target == ScanTarget.STASH
    val enabled = model.pending == 0 && !model.busy && !decks.isSaving
    val waiting = stack.lines.count { it.cardId == null }
    val count = stack.lines.filter { it.cardId != null }.sumOf { it.quantity }
    val undo = LocalUndo.current
    val unknown = stringResource(R.string.stack_check)
    fun delete(line: ScanLine) {
        val index = stack.lines.indexOfFirst { it.key == line.key }
        model.remove(line)
        undo?.removed(line.key, decks.findCard(line.cardId)?.scanTitle() ?: unknown) {
            model.restore(stack.token, line, index)
        }
    }
    val rows = remember(stack.lines) { stack.lines.sortedBy { it.cardId != null } }
    val accepted = plan?.added ?: 0
    val stock = plan?.stocked ?: 0
    Column(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                if (model.restored) Text(stringResource(R.string.session_resumed), color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.stack_status, count, waiting), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.resume_later), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ resume(null) }, enabled = enabled) { Text(stringResource(R.string.scan_more)) }
                    OutlinedButton({ editKey = null; showManual(true) }, enabled = enabled) { Text(stringResource(R.string.manual_plus)) }
                    TextButton(discard, enabled = enabled) { Text(stringResource(R.string.stack_discard)) }
                }
            }
            if (!stash) item {
                if (plan?.deck == null) {
                    Text(stringResource(R.string.target_missing), color = MaterialTheme.colorScheme.error)
                    TextButton({ model.edit { it.copy(target = ScanTarget.STASH, deckId = null, saved = null, draft = null) } }) {
                        Text(stringResource(R.string.scan_stash))
                    }
                } else {
                    if (recoverable != null) {
                        FilterChip(useDraft, toggleDraft, enabled = enabled, label = {
                            Text(stringResource(R.string.restore_scan_draft, recoverable.name,
                                recoverable.legendIds.size, recoverable.mainCardCount, recoverable.sideCount))
                        })
                    }
                    val deck = plan.deck
                    Text(deck.name, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.stack_deck_total, deck.legendIds.size, deck.mainCardCount, deck.sideCount))
                    if (stack.target == ScanTarget.SIDE) Text(stringResource(R.string.scan_side), color = MaterialTheme.colorScheme.primary)
                    if (stack.target != ScanTarget.NEW && ((recoverable != null && useDraft) || decks.hasUnsavedChanges(stack.deckId))) {
                        Text(stringResource(R.string.stack_saves_draft))
                    }
                    if (count > accepted) Text(stringResource(R.string.not_in_deck, count - accepted),
                        color = MaterialTheme.colorScheme.error)
                    Text(stringResource(R.string.scan_stash), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StockMode.entries.forEach { mode ->
                            FilterChip(stack.mode == mode, { model.edit { it.copy(mode = mode) } }, enabled = enabled, label = {
                                Text(stringResource(when (mode) {
                                    StockMode.UNCHANGED -> R.string.stock_none
                                    StockMode.MISSING -> R.string.stock_missing
                                    StockMode.ALL -> R.string.stock_all
                                }))
                            })
                        }
                    }
                }
            }
            if (waiting > 0) item {
                Text(stringResource(R.string.stack_fix), color = MaterialTheme.colorScheme.error)
            }
            items(rows, key = { it.key }) { row ->
                val card = decks.findCard(row.cardId)
                val edition = model.catalog.firstOrNull { it.printing.id == row.printingId }
                val extra = row.quantity - (plan?.accepted?.get(row.key) ?: 0)
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        if (row.photo != null) {
                            AsyncImage(model = ImageRequest.Builder(LocalContext.current).data(model.photo(row.photo))
                                .diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build(),
                                contentDescription = stringResource(R.string.camera_captured_photo),
                                modifier = Modifier.fillMaxWidth().height(170.dp))
                        }
                        if (card != null) {
                            Text("${row.quantity} × ${card.scanTitle()}", style = MaterialTheme.typography.titleMedium)
                            if (!stash && extra > 0) Text(stringResource(
                                if (row.key in plan?.incompatible.orEmpty()) R.string.scan_not_compatible else R.string.scan_extra, extra),
                                color = MaterialTheme.colorScheme.error)
                            if (stash || stack.mode != StockMode.UNCHANGED) {
                                TextButton({ chooseKey = row.key }, enabled = enabled) {
                                    Text(edition?.shortLabel() ?: stringResource(R.string.edition_later))
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton({ model.replace(row.key, row.copy(quantity = row.quantity - 1)) },
                                    enabled = enabled && row.quantity > 1) { Text("−") }
                                OutlinedButton({ model.replace(row.key, row.copy(quantity = row.quantity + 1)) },
                                    enabled = enabled && row.quantity < 999) { Text("+") }
                                TextButton({ editKey = row.key; showManual(true) }, enabled = enabled) {
                                    Text(stringResource(R.string.change_card))
                                }
                                TextButton({ delete(row) }, enabled = enabled) { Text(stringResource(R.string.delete_deck)) }
                            }
                        } else {
                            Text(stringResource(R.string.stack_check), style = MaterialTheme.typography.titleMedium)
                            row.suggestions.mapNotNull(decks::findCard).forEach { match ->
                                TextButton({ model.replace(row.key, ScanLine(match.id, key = row.key)) }, enabled = enabled) {
                                    Text(match.scanTitle())
                                }
                            }
                            FlowRow {
                                OutlinedButton({ resume(row.key) }, enabled = enabled) { Text(stringResource(R.string.camera_retake)) }
                                TextButton({ editKey = row.key; showManual(true) }, enabled = enabled) {
                                    Text(stringResource(R.string.scanner_find_manually))
                                }
                                TextButton({ delete(row) }, enabled = enabled) { Text(stringResource(R.string.delete_deck)) }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        Button(confirm, Modifier.fillMaxWidth().padding(vertical = 6.dp),
            enabled = enabled && waiting == 0 && plan != null && (stock > 0 || accepted > 0) &&
                (plan.deck == null || plan.deck.name.isNotBlank())) {
            Text(if (stash) stringResource(R.string.apply_stash, stock) else stringResource(R.string.apply_deck, accepted, stock))
        }
    }
    val editionLine = stack.lines.firstOrNull { it.key == chooseKey }
    if (editionLine != null) {
        val options = model.catalog.filter { it.card.id == editionLine.cardId }
        if (options.isNotEmpty()) EditionPicker(options, model.error, { chooseKey = null }) { printing, _ ->
            TextButton({
                model.replace(editionLine.key, editionLine.copy(printingId = printing.printing.id))
                chooseKey = null
            }) { Text(stringResource(R.string.scanner_select_printing)) }
            if (editionLine.printingId == printing.printing.id) {
                TextButton({
                    model.replace(editionLine.key, editionLine.copy(printingId = null))
                    chooseKey = null
                }) { Text(stringResource(R.string.defer_edition)) }
            }
        }
    }
    if (manual) {
        val editing = stack.lines.firstOrNull { it.key == editKey }
        ManualStackCard(model.catalog, !stash && stack.mode == StockMode.UNCHANGED,
            close = { showManual(false); editKey = null }) { id, edition ->
            if (editing == null) model.edit { it.copy(lines = it.lines + ScanLine(id, edition)) }
            else model.replace(editing.key, ScanLine(id, edition, editing.quantity, key = editing.key))
            showManual(false)
            editKey = null
        }
    }
}

private fun CollectionPrinting.shortLabel() = printing.collectorNumber.printedNumber() + " · " + cardSet.name +
    listOfNotNull(printing.variant, printing.finish).joinToString(" · ", prefix = if (printing.variant != null || printing.finish != null) " · " else "")

@Composable
private fun ManualStackCard(
    catalog: List<CollectionPrinting>,
    groupCards: Boolean,
    close: () -> Unit,
    select: (String, String?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(catalog, query, groupCards) {
        val q = query.trim()
        val matches = if (q.isCardNumber()) catalog.searchNumbers(q) else catalog.filter {
            (it.card.name + ": " + it.card.subtitle).contains(q, true)
        }.sortedBy { it.card.name }
        if (groupCards || !q.isCardNumber()) matches.distinctBy { it.card.id } else matches
    }
    SearchDialog(stringResource(R.string.scanner_find_manually), query, { query = it }, close, startTyping = true) {
        if (visible.isEmpty()) item {
            Text(stringResource(R.string.scanner_matches_empty), Modifier.padding(20.dp))
        }
        items(visible, key = { it.printing.id }) { row ->
            val exact = !groupCards && query.trim().isCardNumber()
            CardResultRow(
                imagePath = row.printing.imagePath,
                color = row.card.color,
                title = row.card.fullTitle(),
                supporting = if (exact) row.shortLabel() else null,
                onClick = { select(row.card.id, if (exact) row.printing.id else null) },
            )
        }
    }
}
