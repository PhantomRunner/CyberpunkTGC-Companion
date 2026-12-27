package com.example.cyberpunktcg.ui.collection

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.local.collection.CardEntity
import com.example.cyberpunktcg.domain.numberRank
import com.example.cyberpunktcg.ui.components.CardResultRow
import com.example.cyberpunktcg.ui.components.LocalUndo
import com.example.cyberpunktcg.ui.components.SearchDialog

internal fun CardEntity.fullTitle() = listOf(name, subtitle).filter(String::isNotBlank).joinToString(": ")

@Composable
internal fun PendingEditions(
    state: CollectionUiState,
    assign: (String, String?, Int) -> Unit,
    restore: (String, Int) -> Unit,
) {
    val pending = remember(state.printings) {
        state.printings.orEmpty().filter { it.unassigned != null }.groupBy { it.card.id }
    }
    var open by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val count = pending.values.sumOf { it.first().unassigned!!.quantity.toLong() }
    if (pending.isNotEmpty()) {
        TextButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.pending_editions, count))
        }
    }
    if (!open) return
    val term = query.trim()
    val visible = pending.values.filter { rows ->
        rows.first().card.fullTitle().contains(term, true) ||
            rows.any { it.printing.collectorNumber.numberRank(term) < 2 }
    }
    // Stay open after the last copy goes, so the user can still put it back.
    SearchDialog(stringResource(R.string.pending_editions, count), query, { query = it }, { open = false }) {
        if (state.saveFailed) item { QuantitySaveError(Modifier.padding(horizontal = 20.dp)) }
        if (visible.isEmpty()) item {
            Text(
                stringResource(if (pending.isEmpty()) R.string.pending_done else R.string.no_cards_found),
                Modifier.padding(20.dp),
            )
        }
        items(visible, key = { it.first().card.id }) { rows ->
            val card = rows.first().card
            val undo = LocalUndo.current
            CardResultRow(
                imagePath = rows.first().printing.imagePath,
                color = card.color,
                title = "${rows.first().unassigned!!.quantity} × ${card.fullTitle()}",
                onClick = { selected = card.id },
            ) {
                OutlinedIconButton({
                    assign(card.id, null, 1)
                    undo?.removed(card.id, card.name) { restore(card.id, it) }
                }) {
                    Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.remove_card_copy, card.name))
                }
            }
        }
    }
    val editions = pending[selected] ?: return
    EditionPicker(editions, state.saveFailed, { selected = null }) { printing, _ ->
        val total = printing.unassigned!!.quantity
        fun transfer(n: Int) {
            assign(printing.card.id, printing.printing.id, n)
            selected = null
        }
        TextButton({ transfer(1) }) { Text(stringResource(R.string.assign_one)) }
        if (total > 1) TextButton({ transfer(total) }) { Text(stringResource(R.string.assign_all, total)) }
    }
}
