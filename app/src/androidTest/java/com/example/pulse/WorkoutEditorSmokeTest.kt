package com.example.pulse

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.pulse.ui.WorkoutEditor
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutEditorSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun res(id: Int, vararg args: Any?): String =
        ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

    @Test
    fun addBlockButtonIsShown() {
        composeRule.setContent { com.example.pulse.ui.theme.PulseTheme { WorkoutEditor(workout = null, onSave = {}, onCancel = {}) } }
        composeRule.onAllNodesWithText(res(R.string.ui_dobavit_blok_povtorov)).onFirst().assertIsDisplayed()
    }

    @Test
    fun addIntervalAddsNewCard() {
        composeRule.setContent { com.example.pulse.ui.theme.PulseTheme { WorkoutEditor(workout = null, onSave = {}, onCancel = {}) } }
        composeRule.onNodeWithText(res(R.string.ui_dobavit_interval_v_blok)).performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithText(res(R.string.editor_interval_name, 2)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(res(R.string.editor_interval_name, 2)).assertIsDisplayed()
    }
}
