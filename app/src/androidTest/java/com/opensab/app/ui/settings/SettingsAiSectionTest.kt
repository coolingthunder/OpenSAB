package com.opensab.app.ui.settings

import android.content.Context
import android.text.format.Formatter
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opensab.app.R
import com.opensab.domain.ai.AiModelCatalog
import com.opensab.domain.ai.AiModelState
import com.opensab.domain.ai.AiSettings
import com.opensab.domain.settings.AppSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsAiSectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun navigatingToLocalAiWithoutModelShowsEnableAndDownloadAction() {
        val intents = mutableListOf<SettingsUiIntent>()
        composeTestRule.setContent {
            SettingsScreen(
                state = SettingsUiState(aiModelState = AiModelState.NotInstalled),
                onIntent = { intents += it },
            )
        }

        val hubTitle = context.getString(R.string.settings_hub_ai_title)
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText(hubTitle))
        composeTestRule.onNodeWithText(hubTitle).performClick()

        val expectedSize = Formatter.formatShortFileSize(context, AiModelCatalog.ASSIST_MODEL.sizeBytes)
        val downloadLabel = context.getString(R.string.settings_ai_enable_and_download, expectedSize)
        composeTestRule.onNodeWithText(downloadLabel).assertIsDisplayed().performClick()

        assertTrue(intents.any { it is SettingsUiIntent.DownloadAiModel })
    }

    @Test
    fun deletingInstalledModelRequiresConfirmationDialogBeforeEmittingDeleteIntent() {
        val intents = mutableListOf<SettingsUiIntent>()
        composeTestRule.setContent {
            SettingsScreen(
                state = SettingsUiState(
                    settings = AppSettings(ai = AiSettings(enabled = true)),
                    aiModelState = AiModelState.Installed("OpenSAB Assist 0.5B", 310L * 1024L * 1024L),
                ),
                onIntent = { intents += it },
            )
        }

        val hubTitle = context.getString(R.string.settings_hub_ai_title)
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText(hubTitle))
        composeTestRule.onNodeWithText(hubTitle).performClick()

        val deleteLabel = context.getString(R.string.settings_ai_delete_button)
        composeTestRule.onNodeWithContentDescription(deleteLabel).performClick()

        composeTestRule
            .onNodeWithText(context.getString(R.string.settings_ai_delete_confirm_title))
            .assertIsDisplayed()
        assertFalse(intents.any { it is SettingsUiIntent.DeleteAiModel })

        composeTestRule.onNodeWithText(deleteLabel).performClick()
        assertTrue(intents.any { it is SettingsUiIntent.DeleteAiModel })
    }
}
