package com.opensab.app.ui.permissions

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opensab.app.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PermissionsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun showsTitleAndTappingMissingEssentialRowEmitsGrant() {
        val btEntry = PermissionCatalog.entriesFor(34).first { it.id == PermissionId.BLUETOOTH }
        val intents = mutableListOf<PermissionsUiIntent>()
        composeTestRule.setContent {
            PermissionsScreen(
                state = PermissionsUiState(
                    rows = listOf(PermissionRow(entry = btEntry, status = PermissionStatus.DENIED)),
                ),
                onIntent = { intents += it },
            )
        }

        composeTestRule
            .onNodeWithText(context.getString(R.string.permission_screen_title))
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText(context.getString(R.string.permission_bluetooth_title))
            .performClick()

        assertEquals(PermissionsUiIntent.Grant(PermissionId.BLUETOOTH), intents.last())
    }
}
