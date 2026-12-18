package com.example.cyberpunktcg.ui.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.domain.DeckValidation
import com.example.cyberpunktcg.ui.components.CardArtworkFrame

// Put each colour or RAM warning on the card it applies to.
@Composable
internal fun DeckEditorMainCard(
    card: Card,
    quantity: Int,
    validation: DeckValidation?,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    owned: Int,
    total: Int,
    side: Boolean,
    onMove: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardArtworkFrame(card.imagePath, card.color, Modifier.width(48.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(card.name, style = MaterialTheme.typography.titleSmall)
                if (card.subtitle.isNotBlank()) {
                    Text(
                        card.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    stringResource(R.string.deck_card_copies, quantity),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                )
                if (total > owned) Text(stringResource(R.string.missing_both, total - owned))
                androidx.compose.material3.TextButton(onClick = onMove,
                    enabled = card.id !in validation?.incompatibleIds.orEmpty()) {
                    Text(stringResource(if (side) R.string.move_to_main else R.string.move_to_side))
                }
                androidx.compose.material3.TextButton(onClick = onRemove) {
                    Text(stringResource(R.string.remove_one))
                }
                if (validation != null && card.color !in validation.allowedColors) {
                    CardColorWarningText(card)
                }
                validation?.ramWarnings?.firstOrNull { it.cardId == card.id }?.let { CardRamWarningText(it) }
            }
        }
    }
}
