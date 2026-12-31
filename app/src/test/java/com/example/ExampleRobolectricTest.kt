package com.example

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.FirewallPreferencesRepository
import com.example.model.FirewallMode
import com.example.model.FirewallState
import com.example.model.InstalledAppInfo
import com.example.ui.FireLishScreen
import com.example.ui.MainUiState
import com.example.ui.theme.FireLishTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Pinned to 36 for Robolectric 4.16.1 compatibility
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `app name matches FireLish`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("FireLish", context.getString(R.string.app_name))
  }

  @Test
  fun `preferences persist blocked packages, mode, and recovery flags`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = FirewallPreferencesRepository(context)

    repo.setPackageBlocked("com.offline.game", true)
    repo.setPackageBlocked("com.puzzle.game", true)
    repo.setEngineMode(FirewallMode.FULL_TUN_FORWARDING)
    repo.setFirewallEnabled(true)
    repo.setBootRecoveryNeeded(true)

    val prefs = repo.preferencesFlow.first()
    assertTrue("com.offline.game" in prefs.blockedPackages)
    assertTrue("com.puzzle.game" in prefs.blockedPackages)
    assertEquals(FirewallMode.FULL_TUN_FORWARDING, prefs.engineMode)
    assertTrue(prefs.firewallEnabled)
    assertTrue(prefs.bootRecoveryNeeded)

    repo.setPackageBlocked("com.puzzle.game", false)
    repo.clearBootRecoveryAndRevoked()
    val updated = repo.preferencesFlow.first()
    assertFalse("com.puzzle.game" in updated.blockedPackages)
    assertFalse(updated.bootRecoveryNeeded)
  }

  @Test
  fun `FireLishScreen shows honest status and toggles blocked app`() {
    val gameApp = InstalledAppInfo("com.example.game", "Offline Racer", 10150, isGame = true)
    val browserApp = InstalledAppInfo("com.example.browser", "Fast Browser", 10151, isGame = false)
    var toggledPkg: String? = null
    var toggledState: Boolean? = null

    composeTestRule.setContent {
      FireLishTheme {
        FireLishScreen(
          uiState =
            MainUiState(
              isLoadingApps = false,
              allApps = listOf(gameApp, browserApp),
              visibleApps = listOf(gameApp, browserApp),
              blockedPackages = setOf("com.example.game"),
              gamesCount = 1,
              blockedCount = 1,
              allowedCount = 1,
              firewallState = FirewallState.Active(FirewallMode.ISOLATED_BLOCK, 1),
            ),
          snackbarHostState = remember { SnackbarHostState() },
          loadAppIcon = { null },
          onGlobalSwitchToggled = {},
          onToggleAppBlocked = { pkg, blocked ->
            toggledPkg = pkg
            toggledState = blocked
          },
          onSearchQueryChanged = {},
          onFilterSelected = {},
          onRefreshApps = {},
          onOpenSettings = {},
          onDismissSettings = {},
          onVpnExplanationAccepted = {},
          onVpnExplanationDismissed = {},
          onRestoreClicked = {},
          onDismissRecoveryBanner = {},
          onRequestNotificationPermission = {},
          onEngineModeChanged = {},
          onAutoStartChanged = {},
          onClearAllBlocked = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Active · Blocking 1 app").assertIsDisplayed()
    composeTestRule.onNodeWithText("Offline Racer").assertIsDisplayed()
    composeTestRule.onNodeWithText("Fast Browser").assertIsDisplayed()
    composeTestRule.onNodeWithTag("app_toggle_com.example.browser").performClick()
    composeTestRule.waitForIdle()

    assertEquals("com.example.browser", toggledPkg)
    assertEquals(true, toggledState)
  }
}
