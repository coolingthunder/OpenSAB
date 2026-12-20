package com.opensab.app.ui.settings

import android.content.Context
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opensab.app.R
import com.opensab.domain.settings.AppSettings
import com.opensab.domain.settings.InboundCallMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies navigating from the Settings hub into Calls & messages and switching the inbound call
 * mode selector.
 */
@RunWith(AndroidJUnit4::class)
class SettingsCallSectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun selectingAlertCallsFromHubEmitsAnUpdate() {
        var emittedIntent: SettingsUiIntent? = null
        composeTestRule.setContent {
            SettingsScreen(
                state = SettingsUiState(settings = AppSettings(inboundCallMode = InboundCallMode.IGNORE)),
                onIntent = { emittedIntent = it }
            )
        }

        val callsMessagesHub = context.getString(R.string.settings_hub_calls_messages_title)
        composeTestRule
            .onNode(hasScrollAction())
            .performScrollToNode(hasText(callsMessagesHub))
        composeTestRule
            .onNodeWithText(callsMessagesHub)
            .performClick()

        val alertOption = context.getString(R.string.settings_inbound_calls_alert)
        composeTestRule
            .onNodeWithText(alertOption)
            .performClick()

        val update = emittedIntent as? SettingsUiIntent.UpdateSettings
        assertNotNull("Expected an UpdateSettings intent", update)
        val newSettings = update!!.transform(AppSettings(inboundCallMode = InboundCallMode.IGNORE))
        assertEquals(InboundCallMode.ALERT, newSettings.inboundCallMode)
    }
}
