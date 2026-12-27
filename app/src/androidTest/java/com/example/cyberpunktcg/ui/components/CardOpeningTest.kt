package com.example.cyberpunktcg.ui.components

import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cyberpunktcg.MainActivity
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.CardColor
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.ui.theme.CyberpunkTcgTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

// Open a card by touch, keyboard and without motion. The art must start and end on its tile.
@OptIn(ExperimentalTestApi::class)
class CardOpeningTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val device = InstrumentationRegistry.getInstrumentation()

    private fun text(id: Int) = compose.activity.getString(id)
    private fun back() = compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    private fun animations(scale: Int) {
        device.uiAutomation.executeShellCommand("settings put global animator_duration_scale $scale").close()
        val resolver = device.targetContext.contentResolver
        compose.waitUntil(5_000) {
            android.provider.Settings.Global.getFloat(resolver, "animator_duration_scale", 1f) == scale.toFloat()
        }
        compose.waitForIdle()
    }
    private fun shown(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun artWidth() = compose.onNodeWithTag("details_artwork").fetchSemanticsNode().size.width
    private fun artTop() = compose.onNodeWithTag("details_artwork").fetchSemanticsNode().positionInRoot.y

    @Before fun startWithMotion() = animations(1)
    @After fun restoreMotion() = animations(1)

    private val tile by lazy {
        hasText(text(R.string.card_details)) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)
    }

    private fun openCollection() {
        compose.onNodeWithContentDescription(text(R.string.collection)).performClick()
        compose.waitUntil(30_000) { compose.onAllNodes(tile).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    @Test fun touchMovesTheArtAndBackReturnsIt() {
        openCollection()
        compose.mainClock.autoAdvance = false
        compose.onAllNodes(tile).onFirst().performTouchInput { click() }
        val widths = mutableListOf<Int>()
        val tops = mutableListOf<Float>()
        repeat(60) {
            compose.mainClock.advanceTimeByFrame()
            if (shown("details_artwork")) { widths += artWidth(); tops += artTop() }
        }
        assertTrue("The art grows: $widths", widths.first() < widths.last())
        assertTrue("There are steps between: $widths", widths.distinct().size > 5)
        assertEquals("No overshoot: $widths", widths.max(), widths.last())
        assertEquals("The art is at rest: $tops", tops[tops.size - 5], tops.last(), 0.5f)

        // After Back the tile must open the card again.
        back()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { !shown("details_artwork") }
        compose.onAllNodes(tile).onFirst().performClick()
        compose.waitUntil(5_000) { shown("details_artwork") }
    }

    @Test fun backDuringTheOpeningReturnsToTheList() {
        openCollection()
        compose.mainClock.autoAdvance = false
        compose.onAllNodes(tile).onFirst().performTouchInput { click() }
        compose.mainClock.advanceTimeBy(100)
        assertTrue(shown("details_artwork"))
        back()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { !shown("details_artwork") }
        compose.onAllNodes(tile).onFirst().assertExists()
    }

    @Test fun keyboardOpensTheCardAndFocusReturnsToItsTile() {
        openCollection()
        device.setInTouchMode(false)
        compose.waitForIdle()
        compose.onAllNodes(tile)[1].requestFocus()
        compose.onAllNodes(tile)[1].performKeyInput { pressKey(Key.Enter) }
        compose.waitUntil(5_000) { shown("details_artwork") }
        compose.waitForIdle()
        back()
        compose.waitUntil(5_000) { !shown("details_artwork") }
        compose.waitForIdle()
        compose.onAllNodes(tile)[1].assertIsFocused()
        device.setInTouchMode(true)
    }

    @Test fun removedAnimationsOpenTheCardAtOnce() {
        openCollection()
        animations(0)
        compose.mainClock.autoAdvance = false
        compose.onAllNodes(tile).onFirst().performTouchInput { click() }
        val widths = mutableSetOf<Int>()
        repeat(20) {
            compose.mainClock.advanceTimeByFrame()
            if (shown("details_artwork")) widths += artWidth()
        }
        assertEquals("The art never changes size: $widths", 1, widths.size)
        assertTrue(compose.onAllNodes(tile).fetchSemanticsNodes().isEmpty())
        compose.mainClock.autoAdvance = true
    }

    private fun showDetails() {
        val card = Card(
            "test", "Test card", CardType.UNIT, CardColor.BLUE, 1, 1, 1, "", emptyList(), "",
            imagePath = "collection/card-images/test-card.webp",
        )
        compose.activity.runOnUiThread {
            compose.activity.setContent {
                CyberpunkTcgTheme { CardDetailsContent(card, "", card.imagePath, null, emptyList(), false) }
            }
        }
        compose.waitUntil(5_000) { shown("details_artwork") }
    }
    private fun zoomLabel(id: Int) = compose.onNodeWithText(text(id)).assertExists()
    private fun viewer() = compose.onNodeWithTag("original_artwork")

    @Test fun aShortDragCancelsAndALongDragCloses() {
        showDetails()
        compose.onNodeWithTag("details_artwork").performClick()
        compose.waitForIdle()
        viewer().performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(0f, 12f)) }
            advanceEventTime(300)
            up()
        }
        compose.waitForIdle()
        viewer().assertExists()
        viewer().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 60f)) }
            advanceEventTime(300)
            up()
        }
        compose.waitUntil(5_000) { !shown("original_artwork") }
    }

    @Test fun doubleTapPinchAndButtonsZoom() {
        showDetails()
        compose.onNodeWithTag("details_artwork").performClick()
        zoomLabel(R.string.art_zoom_in)
        viewer().performTouchInput { doubleClick() }
        zoomLabel(R.string.art_zoom_out)
        compose.onNodeWithText(text(R.string.art_zoom_out)).performClick()
        zoomLabel(R.string.art_zoom_in)
        viewer().performTouchInput {
            pinch(center - Offset(50f, 0f), center - Offset(250f, 0f), center + Offset(50f, 0f), center + Offset(250f, 0f))
        }
        zoomLabel(R.string.art_zoom_out)
    }

    @Test fun keysZoomMoveAndCloseTheOriginal() {
        showDetails()
        device.setInTouchMode(false)
        compose.waitForIdle()
        compose.onNodeWithTag("details_artwork").requestFocus()
        compose.onNodeWithTag("details_artwork").performKeyInput { pressKey(Key.Enter) }
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.back)).assertIsFocused()
        compose.onNodeWithText(text(R.string.back)).performKeyInput { pressKey(Key.Equals); pressKey(Key.DirectionDown) }
        zoomLabel(R.string.art_zoom_out)
        compose.onNodeWithText(text(R.string.back)).assertIsFocused()
        compose.onNodeWithText(text(R.string.back)).performKeyInput { pressKey(Key.Minus) }
        zoomLabel(R.string.art_zoom_in)
        compose.onNodeWithText(text(R.string.back)).performKeyInput { pressKey(Key.Escape) }
        compose.waitUntil(5_000) { !shown("original_artwork") }
        compose.onNodeWithTag("details_artwork").assertIsFocused()
        device.setInTouchMode(true)
    }
}
