package com.example.pulse

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.pulse.ui.WorkoutEditor
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Instrumented: пункт TODO#2 — после добавления прокрутка к карточке + фокус в «Название интервала». */
@RunWith(AndroidJUnit4::class)
class WorkoutEditorFocusTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun res(id: Int, vararg args: Any?): String =
        ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

    @Test
    fun addIntervalScrollsFocusesAndSelectsName() {
        composeRule.setContent { com.example.pulse.ui.theme.PulseTheme { WorkoutEditor(workout = null, onSave = {}, onCancel = {}) } }
        composeRule.onNodeWithText(res(R.string.ui_dobavit_interval_v_blok)).performScrollTo().performClick()

        val interval2 = res(R.string.editor_interval_name, 2)
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithText(interval2).fetchSemanticsNodes().isNotEmpty()
        }
        val nameField = composeRule.onNodeWithText(interval2)
        nameField.performScrollTo().assertIsDisplayed()
        nameField.assertIsFocused()

        // стандартное имя интервала выделено: ввод сразу заменяет
        nameField.performTextInput("TempoX")
        composeRule.onNodeWithText("TempoX").assertIsDisplayed()
    }

    @Test
    fun addBlockFocusesNewIntervalName() {
        composeRule.setContent { com.example.pulse.ui.theme.PulseTheme { WorkoutEditor(workout = null, onSave = {}, onCancel = {}) } }
        composeRule.onAllNodesWithText(res(R.string.ui_dobavit_blok_povtorov)).onFirst().performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithText(res(R.string.editor_block_title, 2)).fetchSemanticsNodes().isNotEmpty()
        }
        // в новом блоке — поле первого интервала, в фокусе
        composeRule.onAllNodesWithText(res(R.string.editor_interval_name, 1)).onFirst().assertIsFocused()
    }
}
