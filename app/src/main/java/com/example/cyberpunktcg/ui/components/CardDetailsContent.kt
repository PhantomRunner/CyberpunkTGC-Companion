package com.example.cyberpunktcg.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import android.net.Uri
import android.content.Intent
import android.content.ActivityNotFoundException
import com.example.cyberpunktcg.data.local.collection.originalUrl
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.model.BrowsableCard

// Share the card details between Collection and decks. Collection can add the edition details.
@Composable
internal fun CardDetailsContent(
    card: BrowsableCard,
    subtitle: String,
    imagePath: String?,
    powerLabel: String?,
    unitTypes: List<String>,
    showsSell: Boolean,
    description: String? = null,
    editionContent: @Composable (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val url = originalUrl(imagePath)
    val title = stringResource(R.string.full_size)
    // Keep the place of the tile that opened this screen, even if another tab opens a card later.
    val transition = LocalCardTransition.current
    val place = rememberSaveable { transition?.place.orEmpty() }
    val focus = rememberDetailsFocus()
    var open by rememberSaveable(url) { mutableStateOf(false) }
    var artLeft by remember(url) { mutableStateOf(false) }
    var failed by remember(url) { mutableStateOf(false) }
    var artwork by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // The frame stays on the page while its art is open on the full screen.
    val art: @Composable (Modifier) -> Unit = { modifier ->
        CardArtworkFrame(
            imagePath,
            card.color,
            Modifier.cardAnchor(place.ifEmpty { null }).then(modifier).testTag("details_artwork").then(
                if (url == null) Modifier else Modifier.clip(CardDefaults.outlinedShape)
                    .focusRequester(focus)
                    .clickable(role = Role.Button, onClickLabel = title) { failed = false; open = true }
                    .semantics { contentDescription = title },
            ),
            Modifier.onGloballyPositioned { artwork = it }.graphicsLayer { alpha = if (artLeft) 0f else 1f },
        )
    }
    // Show the same details below the art on narrow screens and beside it on wide screens.
    val details: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            DetailPanel {
                CardBrowserStats(card, powerLabel, MaterialTheme.typography.titleSmall)
                if (unitTypes.isNotEmpty()) {
                    Text(
                        text = unitTypes.joinToString(" • "),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (showsSell) Text(stringResource(R.string.card_sell_indicator), style = MaterialTheme.typography.bodyMedium)
            }
            if (url != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { failed = false; open = true }) {
                        Text(stringResource(R.string.full_size))
                    }
                    TextButton(onClick = {
                        val page = Uri.parse("https://deckodex.com/cyberpunk/card/").buildUpon()
                            .appendPath(card.id).build()
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, page))
                        } catch (_: ActivityNotFoundException) {
                            failed = true
                        }
                    }) { Text("Deckodex ↗") }
                }
                if (failed) Text(stringResource(R.string.art_failed), color = colors.error)
            }
            if (!description.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DetailHeading(R.string.card_rules)
                    Text(description, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (editionContent != null) {
                DetailPanel {
                    DetailHeading(R.string.card_edition)
                    editionContent()
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
            // Put the details beside the artwork only when the screen has room for both.
            val wide = maxWidth >= 560.dp
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(
                            R.string.card_type_and_color,
                            stringResource(card.type.labelResId),
                            stringResource(card.color.labelResId),
                        ),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = card.name,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                    }
                }
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        art(Modifier.widthIn(max = 208.dp).fillMaxWidth())
                        details(Modifier.weight(1f))
                    }
                } else {
                    art(
                        Modifier.align(Alignment.CenterHorizontally).widthIn(max = 184.dp).fillMaxWidth(),
                    )
                    details(Modifier.fillMaxWidth())
                }
            }
        }
    }
    if (open && url != null) {
        OriginalArtwork(
            url = url,
            imagePath = imagePath,
            origin = { artwork?.takeIf { it.isAttached }?.screenBounds() },
            onDrawn = { artLeft = true },
            close = { artLeft = false; open = false },
        )
    }
}

@Composable
private fun DetailPanel(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}

@Composable
private fun DetailHeading(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
}
