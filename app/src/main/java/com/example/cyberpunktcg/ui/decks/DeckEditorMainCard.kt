package com.example.cyberpunktcg.ui.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.domain.DeckValidation
import com.example.cyberpunktcg.ui.components.CardArtworkFrame
import com.example.cyberpunktcg.ui.components.cardAnchor
import com.example.cyberpunktcg.ui.components.rememberCardOpener

// Put each colour or RAM warning on the card it applies to.
@Composable
internal fun DeckEditorMainCard(
    card: Card,
    quantity: Int,
    validation: DeckValidation?,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    canAdd: Boolean,
    onAdd: () -> Unit,
    owned: Int,
    total: Int,
    side: Boolean,
    onMove: () -> Unit,
) {
    val place = "${if (side) "side" else "main"}/${card.id}"
    val (focus, open) = rememberCardOpener(place, onClick)
    Surface(
        onClick = open,
        modifier = Modifier.fillMaxWidth().then(focus),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardArtworkFrame(card.imagePath, card.color, Modifier.cardAnchor(place).width(48.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(card.name, style = MaterialTheme.typography.titleSmall)
                if (card.subtitle.isNotBlank()) {
                    Text(
                        card.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedIconButton(onClick = onRemove) {
                        Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.remove_card_copy, card.name))
                    }
                    Text(
                        stringResource(R.string.deck_card_copies, quantity),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    FilledTonalIconButton(onClick = onAdd, enabled = canAdd) {
                        Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_card_copy, card.name))
                    }
                }
                if (total > owned) Text(stringResource(R.string.missing_both, total - owned))
                androidx.compose.material3.TextButton(onClick = onMove,
                    enabled = card.id !in validation?.incompatibleIds.orEmpty()) {
                    Text(stringResource(if (side) R.string.move_to_main else R.string.move_to_side))
                }
                if (validation != null && card.color !in validation.allowedColors) {
                    CardColorWarningText(card)
                }
                validation?.ramWarnings?.firstOrNull { it.cardId == card.id }?.let { CardRamWarningText(it) }
            }
        }
    }
}
