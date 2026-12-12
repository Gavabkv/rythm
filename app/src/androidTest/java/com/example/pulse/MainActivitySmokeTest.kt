package com.example.pulse

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun dismissOnboardingIfShown() {
        val later = composeRule.onAllNodesWithText("Позже").fetchSemanticsNodes()
        if (later.isNotEmpty()) {
            composeRule.onAllNodesWithText("Позже").onFirst().performClick()
        }
    }

    @Test
    fun mainTabsNavigateAndCompose() {
        dismissOnboardingIfShown()
        composeRule.onNodeWithText("Монитор").assertIsDisplayed()
        composeRule.onNodeWithText("Начать запись").assertExists()

        composeRule.onNodeWithText("Тренировки").performClick()
        composeRule.onNodeWithText("Создать план тренировки").assertExists()

        composeRule.onNodeWithText("История").performClick()
        composeRule.onNodeWithText("Монитор").assertIsDisplayed()

        composeRule.onNodeWithText("Настройки").performClick()
        composeRule.onNodeWithText("Датчики и GPS").assertExists()

        composeRule.onNodeWithText("Монитор").performClick()
        composeRule.onNodeWithText("Начать запись").assertExists()
    }

    @Test
    fun metricTileToggleDoesNotCrash() {
        dismissOnboardingIfShown()
        composeRule.onNodeWithText("уд/мин").assertExists()
        composeRule.onNodeWithText("уд/мин").performClick()
        composeRule.onNodeWithText("уд/мин").assertExists()
        composeRule.onNodeWithText("шаг/мин").performClick()
        composeRule.onNodeWithText("шаг/мин").assertExists()
    }
}
