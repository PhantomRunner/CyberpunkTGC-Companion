package com.example.cyberpunktcg.ui.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.domain.fullTitle
import com.example.cyberpunktcg.domain.shoppingText
import com.example.cyberpunktcg.ui.components.CardResultRow
import com.example.cyberpunktcg.ui.components.LocalUndo
import com.example.cyberpunktcg.ui.components.SearchDialog

// Show what is left to buy. Copies added to the collection leave this list on their own.
@Composable
internal fun ShoppingList(model: DecksViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val rows = model.shoppingRows
    var query by rememberSaveable { mutableStateOf("") }
    var clearing by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.shopping_title)
    val visible = rows.filter { it.card.fullTitle.contains(query.trim(), ignoreCase = true) }
    SearchDialog(title, query, { query = it }, close) {
        if (model.writeFailed) item {
            Text(
                stringResource(R.string.decks_write_failed),
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (rows.isEmpty()) item {
            Text(stringResource(R.string.shopping_empty), Modifier.padding(20.dp))
        } else item {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.shopping_total, rows.sumOf { it.toBuy }), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ shareText(context, shoppingText(title, rows)) }) {
                        Text(stringResource(R.string.share_deck))
                    }
                    TextButton({ clearing = true }) { Text(stringResource(R.string.shopping_clear)) }
                }
            }
        }
        if (rows.isNotEmpty() && visible.isEmpty()) item {
            Text(stringResource(R.string.no_cards_found), Modifier.padding(20.dp))
        }
        items(visible, key = { it.card.id }) { row ->
            val undo = LocalUndo.current
            CardResultRow(
                imagePath = row.card.imagePath,
                color = row.card.color,
                title = "${row.toBuy} × ${row.card.fullTitle}",
                supporting = stringResource(R.string.shopping_row, row.wanted, row.owned),
                onClick = null,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedIconButton({
                        if (row.toBuy > 1) model.changeWanted(row.card.id, -1)
                        else {
                            model.removeWanted(row.card.id)
                            undo?.removed(row.card.id, row.card.name) { model.changeWanted(row.card.id, row.wanted) }
                        }
                    }) {
                        Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.remove_card_copy, row.card.name))
                    }
                    FilledTonalIconButton({ model.changeWanted(row.card.id, 1) }, enabled = row.toBuy < 99) {
                        Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_card_copy, row.card.name))
                    }
                }
            }
        }
    }
    if (clearing) {
        AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text(stringResource(R.string.shopping_clear_title)) },
            text = { Text(stringResource(R.string.shopping_clear_note)) },
            confirmButton = {
                Button({
                    model.clearWanted()
                    clearing = false
                }) { Text(stringResource(R.string.shopping_clear)) }
            },
            dismissButton = { TextButton({ clearing = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// The label itself confirms the tap, and stays put while the list still covers the shortage.
@Composable
internal fun AddToShopping(listed: Boolean, onAdd: () -> Unit) {
    TextButton(onAdd, enabled = !listed) {
        Text(stringResource(if (listed) R.string.shopping_added else R.string.shopping_add))
    }
}
