package com.example.cyberpunktcg.ui.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.cyberpunktcg.MainActivity
import com.example.cyberpunktcg.R
import org.junit.Rule
import org.junit.Test

// Each settings page shows its name once and has one Back button.
class SettingsPagesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun everyPageShowsItsNameOnceAndGoesBack() {
        val settings = compose.activity.getString(R.string.settings)
        compose.onNodeWithContentDescription(settings).performClick()
        SettingsPage.entries.forEach { page ->
            val title = compose.activity.getString(page.titleResId)
            compose.onNode(hasText(title) and hasClickAction()).performScrollTo().performClick()
            compose.waitForIdle()
            compose.onAllNodesWithText(title).assertCountEquals(1)
            compose.onAllNodesWithText(settings).assertCountEquals(0)
            compose.onNodeWithContentDescription(compose.activity.getString(R.string.back)).performClick()
            compose.onNodeWithText(settings).assertExists()
        }
    }
}
