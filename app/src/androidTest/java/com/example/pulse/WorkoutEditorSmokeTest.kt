package com.example.pulse

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.pulse.ui.WorkoutEditor
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutEditorSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun addBlockButtonIsShown() {
        composeRule.setContent { com.example.pulse.ui.theme.PulseTheme { WorkoutEditor(workout = null, onSave = {}, onCancel = {}) } }
        composeRule.onAllNodesWithText("Добавить блок повторов").onFirst().assertIsDisplayed()
    }

    @Test
    fun addIntervalAddsNewCard() {
        composeRule.setContent { com.example.pulse.ui.theme.PulseTheme { WorkoutEditor(workout = null, onSave = {}, onCancel = {}) } }
        composeRule.onNodeWithText("Добавить интервал в блок").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithText("Интервал 2").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Интервал 2").assertIsDisplayed()
    }
}
