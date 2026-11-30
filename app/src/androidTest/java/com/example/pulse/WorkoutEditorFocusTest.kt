package com.example.pulse

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.pulse.ui.WorkoutEditor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Instrumented: пункт TODO#2 — после добавления прокрутка к карточке + фокус в «Название интервала». */
@RunWith(AndroidJUnit4::class)
class WorkoutEditorFocusTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun addIntervalScrollsFocusesAndSelectsName() {
        composeRule.setContent { com.example.pulse.ui.theme.PulseTheme { WorkoutEditor(workout = null, onSave = {}, onCancel = {}) } }
        composeRule.onNodeWithText("Добавить интервал в блок").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithText("Интервал 2").fetchSemanticsNodes().isNotEmpty()
        }
        val nameField = composeRule.onNodeWithText("Интервал 2")
        nameField.performScrollTo().assertIsDisplayed()
        nameField.assertIsFocused()

        // стандартное «Интервал 2» выделено: ввод сразу заменяет
        nameField.performTextInput("Темповый")
        composeRule.onNodeWithText("Темповый").assertIsDisplayed()
    }

    @Test
    fun addBlockFocusesNewIntervalName() {
        composeRule.setContent { com.example.pulse.ui.theme.PulseTheme { WorkoutEditor(workout = null, onSave = {}, onCancel = {}) } }
        composeRule.onAllNodesWithText("Добавить блок повторов").onFirst().performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithText("Блок 2").fetchSemanticsNodes().isNotEmpty()
        }
        // в новом блоке — поле «Интервал 1», в фокусе
        composeRule.onAllNodesWithText("Интервал 1").onFirst().assertIsFocused()
    }
}
