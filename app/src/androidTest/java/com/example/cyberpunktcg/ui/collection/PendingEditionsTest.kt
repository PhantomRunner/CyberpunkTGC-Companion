package com.example.cyberpunktcg.ui.collection

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.cyberpunktcg.MainActivity
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.local.collection.CardEntity
import com.example.cyberpunktcg.data.local.collection.CardPrintingEntity
import com.example.cyberpunktcg.data.local.collection.CardSetEntity
import com.example.cyberpunktcg.data.local.collection.CollectionPrinting
import com.example.cyberpunktcg.data.local.collection.UnassignedEntity
import com.example.cyberpunktcg.data.model.CardColor
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.ui.theme.CyberpunkTcgTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

// Remove every copy without an edition. Undo must still be there and return all of them.
class PendingEditionsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var copies by mutableIntStateOf(2)

    @Test fun repeatedRemovalIsUndoneAtOnce() {
        val card = CardEntity("a", "Relay", "", CardType.GEAR, CardColor.BLUE, 1, 0, 1, emptyList(), null, null)
        val printing = CardPrintingEntity("a1", "a", "s", "001", null, null, null)
        compose.activity.runOnUiThread {
            compose.activity.setContent {
                val row = CollectionPrinting(
                    printing, card, CardSetEntity("s", "Set", "en"), null,
                    if (copies > 0) UnassignedEntity("a", copies) else null,
                )
                CyberpunkTcgTheme {
                    PendingEditions(CollectionUiState(listOf(row)), { _, _, n -> copies -= n }, { _, n -> copies += n })
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(compose.activity.getString(R.string.pending_editions, 2)).performClick()
        val remove = compose.activity.getString(R.string.remove_card_copy, "Relay")
        repeat(2) { compose.onNodeWithContentDescription(remove).performClick() }
        compose.waitForIdle()
        assertEquals(0, copies)
        compose.onNodeWithText(compose.activity.getString(R.string.pending_done)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.removed_cards, 2, "Relay")).assertExists()
        compose.onNode(hasText(compose.activity.getString(R.string.undo_remove)) and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(2, copies)
        compose.onNodeWithText("2 × Relay").assertExists()
    }
}
