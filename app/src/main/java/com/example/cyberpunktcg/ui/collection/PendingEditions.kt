package com.example.cyberpunktcg.ui.collection

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.domain.numberRank

@Composable
internal fun PendingEditions(state: CollectionUiState, assign: (String, String?, Int) -> Unit) {
    val pending = remember(state.printings) {
        state.printings.orEmpty().filter { it.unassigned != null }.groupBy { it.card.id }
    }
    if (pending.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val count = pending.values.sumOf { it.first().unassigned!!.quantity.toLong() }
    TextButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.pending_editions, count))
    }
    if (!open) return
    val editions = pending[selected]
    if (editions != null) {
        EditionPicker(editions, state.saveFailed, { selected = null }) { printing, _ ->
            val total = printing.unassigned!!.quantity
            fun transfer(n: Int) {
                assign(printing.card.id, printing.printing.id, n)
                selected = null
            }
            TextButton({ transfer(1) }) { Text(stringResource(R.string.assign_one)) }
            if (total > 1) TextButton({ transfer(total) }) { Text(stringResource(R.string.assign_all, total)) }
        }
        return
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.pending_editions, count)) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true,
                    label = { Text(stringResource(R.string.search_by_name)) })
                if (state.saveFailed) QuantitySaveError()
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(pending.values.toList(), key = { it.first().card.id }) { rows ->
                        val card = rows.first().card
                        val label = listOf(card.name, card.subtitle).filter { it.isNotBlank() }.joinToString(": ")
                        if (label.contains(query.trim(), true) || rows.any { it.printing.collectorNumber.numberRank(query.trim()) < 2 }) {
                            TextButton({ selected = card.id }) { Text("${rows.first().unassigned!!.quantity} × $label") }
                            TextButton({ assign(card.id, null, 1) }) { Text(stringResource(R.string.remove_one)) }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ open = false }) { Text(stringResource(R.string.back)) } },
    )
}
