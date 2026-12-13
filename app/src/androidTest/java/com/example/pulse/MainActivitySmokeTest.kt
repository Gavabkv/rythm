package com.example.pulse

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun res(id: Int, vararg args: Any?): String =
        ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

    private fun dismissOnboardingIfShown() {
        val later = res(R.string.ui_pozzhe)
        if (composeRule.onAllNodesWithText(later).fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onAllNodesWithText(later).onFirst().performClick()
        }
    }

    @Test
    fun mainTabsNavigateAndCompose() {
        dismissOnboardingIfShown()
        composeRule.onNodeWithText(res(R.string.ui_monitor)).assertIsDisplayed()
        composeRule.onNodeWithText(res(R.string.record_start_new)).assertExists()

        composeRule.onNodeWithText(res(R.string.ui_trenirovki)).performClick()
        composeRule.onNodeWithText(res(R.string.ui_sozdat_plan_trenirovki)).assertExists()

        composeRule.onNodeWithText(res(R.string.ui_istoriya)).performClick()
        composeRule.onNodeWithText(res(R.string.ui_monitor)).assertIsDisplayed()

        composeRule.onNodeWithText(res(R.string.ui_nastroyki)).performClick()
        composeRule.onNodeWithText(res(R.string.settings_page_sensors_title)).assertExists()

        composeRule.onNodeWithText(res(R.string.ui_monitor)).performClick()
        composeRule.onNodeWithText(res(R.string.record_start_new)).assertExists()
    }

    @Test
    fun metricTileToggleDoesNotCrash() {
        dismissOnboardingIfShown()
        val bpmUnit = res(R.string.unit_bpm)
        val spmUnit = res(R.string.unit_spm)
        composeRule.onNodeWithText(bpmUnit).assertExists()
        composeRule.onNodeWithText(bpmUnit).performClick()
        composeRule.onNodeWithText(bpmUnit).assertExists()
        composeRule.onNodeWithText(spmUnit).performClick()
        composeRule.onNodeWithText(spmUnit).assertExists()
    }
}
