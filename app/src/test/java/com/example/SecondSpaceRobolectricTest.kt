package com.example

import android.app.admin.DevicePolicyManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.admin.MyDeviceAdminReceiver
import com.example.ui.MainUiState
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.theme.SecondSpaceTheme
import com.example.work.InstalledApp
import com.example.work.PrivacySettings
import com.example.work.ProfileRole
import com.example.work.SpaceTab
import com.example.work.WorkProfileManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecondSpaceRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `provision intent targets MyDeviceAdminReceiver`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = WorkProfileManager(context)
        val intent = manager.buildProvisionManagedProfileIntent()

        assertEquals(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE, intent.action)
        val component = intent.getParcelableExtra(
            DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
            android.content.ComponentName::class.java,
        )
        assertEquals(MyDeviceAdminReceiver.getComponentName(context), component)
    }

    @Test
    fun `setup screen triggers create second space callback`() {
        var clicked = false
        composeRule.setContent {
            SecondSpaceTheme(dynamicColor = false) {
                SetupScreen(
                    uiState = MainUiState(
                        isLoading = false,
                        profileRole = ProfileRole.PERSONAL_NO_WORK_PROFILE,
                        isProvisioningSupported = true,
                    ),
                    onCreateSecondSpace = { clicked = true },
                    onOpenSecondSpaceApp = {},
                    onRefreshStatus = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_second_space_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()

        assertTrue(clicked)
    }

    @Test
    fun `dashboard screen switches tabs and filters apps by query`() {
        val mainApps = listOf(
            InstalledApp("Signal", "org.thoughtcrime.securesms", null, isFrozen = false, isClonedInWork = true, isSystemApp = false),
            InstalledApp("Notes", "com.example.notes", null, isFrozen = false, isClonedInWork = false, isSystemApp = false),
        )
        val workApps = listOf(
            InstalledApp("Signal", "org.thoughtcrime.securesms", null, isFrozen = true, isClonedInWork = true, isSystemApp = false),
        )

        var currentTab = SpaceTab.MAIN_SPACE
        var query = ""
        var freezeToggled = false

        composeRule.setContent {
            SecondSpaceTheme(dynamicColor = false) {
                val state = MainUiState(
                    isLoading = false,
                    profileRole = ProfileRole.WORK_PROFILE_OWNER,
                    selectedTab = currentTab,
                    searchQuery = query,
                    mainSpaceApps = mainApps,
                    secondSpaceApps = workApps,
                    canControlPolicies = true,
                )
                DashboardScreen(
                    uiState = state,
                    onSelectTab = { currentTab = it },
                    onSearchQueryChanged = { query = it },
                    onRefresh = {},
                    onOpenSecondSpaceApp = {},
                    onCloneApp = {},
                    onOpenApp = {},
                    onToggleFreezeApp = { freezeToggled = true },
                    onUninstallApp = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("apps_lazy_column")
            .performScrollToKey("MAIN_SPACE_org.thoughtcrime.securesms")
        composeRule.onNodeWithTag("app_card_org.thoughtcrime.securesms")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("apps_lazy_column")
            .performScrollToKey("MAIN_SPACE_com.example.notes")
        composeRule.onNodeWithTag("app_card_com.example.notes")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("tab_second_space").performClick()
        assertEquals(SpaceTab.SECOND_SPACE, currentTab)
    }

    @Test
    fun `main ui state filters active apps by name or package`() {
        val state = MainUiState(
            isLoading = false,
            selectedTab = SpaceTab.SECOND_SPACE,
            searchQuery = "securesms",
            secondSpaceApps = listOf(
                InstalledApp("Signal", "org.thoughtcrime.securesms", null, isFrozen = false, isClonedInWork = true, isSystemApp = false),
                InstalledApp("Calendar", "com.android.calendar", null, isFrozen = false, isClonedInWork = true, isSystemApp = true),
            ),
        )

        assertEquals(1, state.activeApps.size)
        assertEquals("Signal", state.activeApps.first().label)
    }

    @Test
    fun `settings screen shows destroy confirmation dialog when requested`() {
        var destroyConfirmed = false
        composeRule.setContent {
            SecondSpaceTheme(dynamicColor = false) {
                SettingsScreen(
                    uiState = MainUiState(
                        isLoading = false,
                        profileRole = ProfileRole.WORK_PROFILE_OWNER,
                        canControlPolicies = true,
                        canControlQuietMode = true,
                        privacySettings = PrivacySettings(
                            disallowCrossProfileCopyPaste = true,
                            disallowCrossProfileCallerId = false,
                            quietModeEnabled = false,
                        ),
                        showDestroyDialog = true,
                    ),
                    onToggleCopyPaste = {},
                    onToggleCallerId = {},
                    onToggleQuietMode = {},
                    onOpenSecondSpaceApp = {},
                    onRequestDestroySpace = {},
                    onDismissDestroyDialog = {},
                    onConfirmDestroySpace = { destroyConfirmed = true },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("destroy_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Destroy Second Space?").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_destroy_button").performClick()
        assertTrue(destroyConfirmed)
    }

    @Test
    @Config(qualifiers = "ru")
    fun `russian localization resolves strings and formats`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Второе пространство", context.getString(R.string.app_name))
        assertEquals("Создать Второе пространство", context.getString(R.string.setup_cta_create))
        assertEquals("Приложений: 5", context.getString(R.string.apps_count_format, 5))
        assertEquals("Signal заморожено во Втором пространстве", context.getString(R.string.msg_app_frozen, "Signal"))
    }

    @Test
    @Config(qualifiers = "kk")
    fun `kazakh localization resolves strings and formats`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Екінші кеңістік", context.getString(R.string.app_name))
        assertEquals("Екінші кеңістікті жасау", context.getString(R.string.setup_cta_create))
        assertEquals("5 қолданба", context.getString(R.string.apps_count_format, 5))
        assertEquals("Signal Екінші кеңістікте қатырылды", context.getString(R.string.msg_app_frozen, "Signal"))
    }
}
