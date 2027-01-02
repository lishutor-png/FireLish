package com.example

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.FirewallPreferencesRepository
import com.example.model.AppFilter
import com.example.model.FirewallMode
import com.example.model.FirewallState
import com.example.model.InstalledAppInfo
import com.example.ui.AppManagementScreen
import com.example.ui.DashboardScreen
import com.example.ui.MainUiState
import com.example.ui.SplashScreen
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
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi") // Pinned to 36 for Robolectric 4.16.1
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val gameApp = InstalledAppInfo("com.example.game", "Offline Racer", 10150, isGame = true)
  private val browserApp =
    InstalledAppInfo("com.example.browser", "Fast Browser", 10151, isGame = false)

  @Test
  fun `app name and foreground notification wording match Stage 6`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("FireLish", context.getString(R.string.app_name))
    assertEquals(
      "FireLish — Local Firewall Active",
      context.getString(R.string.notif_active_title),
    )
    assertEquals(
      "Selected applications are blocked locally.",
      context.getString(R.string.notif_active_text_count),
    )
  }

  @Test
  fun `preferences preserve default mode, blocked packages, and recovery flags`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = FirewallPreferencesRepository(context)

    // Default engine remains Isolated Block Mode
    assertEquals(FirewallMode.ISOLATED_BLOCK, repo.preferencesFlow.first().engineMode)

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
  fun `SplashScreen renders logo, wordmark, and tagline and skips on tap`() {
    var finished = false
    composeTestRule.setContent {
      FireLishTheme {
        SplashScreen(onFinished = { finished = true }, displayDurationMs = 60_000L)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("FireLish").assertIsDisplayed()
    composeTestRule.onNodeWithText("Cut the Signal, Silence the Ads.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Block the Ads, Keep the Fun!").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_screen").performClick()
    composeTestRule.waitForIdle()
    assertTrue(finished)
  }

  @Test
  fun `DashboardScreen displays active status, real counters, and blocked preview`() {
    var requestedFilter: AppFilter? = null
    composeTestRule.setContent {
      FireLishTheme {
        DashboardScreen(
          uiState =
            MainUiState(
              isLoadingApps = false,
              allApps = listOf(gameApp, browserApp),
              visibleApps = listOf(gameApp, browserApp),
              blockedAppsPreview = listOf(gameApp),
              blockedPackages = setOf(gameApp.packageName),
              blockedCount = 1,
              allowedCount = 1,
              firewallState = FirewallState.Active(FirewallMode.ISOLATED_BLOCK, 1),
            ),
          snackbarHostState = remember { SnackbarHostState() },
          loadAppIcon = { null },
          onGlobalSwitchToggled = {},
          onOpenAppManagement = { requestedFilter = it },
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
    composeTestRule.onNodeWithText("ACTIVE").assertIsDisplayed()
    composeTestRule.onNodeWithText("Active · Blocking 1 app").assertIsDisplayed()
    composeTestRule.onNodeWithText("Blocked Apps").assertIsDisplayed()
    composeTestRule.onNodeWithText("Allowed Apps").assertIsDisplayed()
    composeTestRule.onNodeWithText("Offline Racer").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("BLOCKED").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("stat_blocked_card").performScrollTo().performClick()
    assertEquals(AppFilter.BLOCKED, requestedFilter)
  }

  @Test
  fun `DashboardScreen shows honest permission denied state`() {
    composeTestRule.setContent {
      FireLishTheme {
        DashboardScreen(
          uiState =
            MainUiState(
              isLoadingApps = false,
              allApps = listOf(gameApp),
              allowedCount = 1,
              firewallState = FirewallState.PermissionRequired,
            ),
          snackbarHostState = remember { SnackbarHostState() },
          loadAppIcon = { null },
          onGlobalSwitchToggled = {},
          onOpenAppManagement = {},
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
    composeTestRule.onNodeWithText("INACTIVE").assertIsDisplayed()
    composeTestRule.onNodeWithText("VPN Permission Required").assertIsDisplayed()
  }

  @Test
  fun `DashboardScreen shows honest error when VPN service is unavailable`() {
    composeTestRule.setContent {
      FireLishTheme {
        DashboardScreen(
          uiState =
            MainUiState(
              isLoadingApps = false,
              allApps = listOf(gameApp),
              allowedCount = 1,
              firewallState = FirewallState.Error("TUN interface unavailable"),
            ),
          snackbarHostState = remember { SnackbarHostState() },
          loadAppIcon = { null },
          onGlobalSwitchToggled = {},
          onOpenAppManagement = {},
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
    composeTestRule.onNodeWithText("ERROR").assertIsDisplayed()
    composeTestRule.onNodeWithText("Service Unavailable").assertIsDisplayed()
    composeTestRule.onNodeWithText("TUN interface unavailable").assertIsDisplayed()
  }

  @Test
  fun `AppManagementScreen supports search, ALL-BLOCKED-ALLOWED filters, and individual toggle`() {
    var lastQuery = ""
    var lastFilter: AppFilter? = null
    var toggledPkg: String? = null
    var toggledBlocked: Boolean? = null

    composeTestRule.setContent {
      FireLishTheme {
        AppManagementScreen(
          uiState =
            MainUiState(
              isLoadingApps = false,
              allApps = listOf(gameApp, browserApp),
              visibleApps = listOf(gameApp, browserApp),
              blockedPackages = setOf(gameApp.packageName),
              blockedCount = 1,
              allowedCount = 1,
            ),
          snackbarHostState = remember { SnackbarHostState() },
          loadAppIcon = { null },
          onBack = {},
          onRefreshApps = {},
          onSearchQueryChanged = { lastQuery = it },
          onFilterSelected = { lastFilter = it },
          onToggleAppBlocked = { pkg, blocked ->
            toggledPkg = pkg
            toggledBlocked = blocked
          },
          onToggleSelectionMode = {},
          onExitSelectionMode = {},
          onTogglePackageSelected = {},
          onSelectAllVisible = {},
          onClearSelection = {},
          onBatchBlock = {},
          onBatchAllow = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("search_apps_input").performTextInput("Racer")
    assertEquals("Racer", lastQuery)

    composeTestRule.onNodeWithTag("filter_blocked").performClick()
    assertEquals(AppFilter.BLOCKED, lastFilter)

    composeTestRule.onNodeWithTag("filter_allowed").performClick()
    assertEquals(AppFilter.ALLOWED, lastFilter)

    composeTestRule.onNodeWithTag("filter_all").performClick()
    assertEquals(AppFilter.ALL, lastFilter)

    composeTestRule.onNodeWithTag("app_toggle_com.example.browser").performClick()
    assertEquals("com.example.browser", toggledPkg)
    assertEquals(true, toggledBlocked)
  }

  @Test
  fun `AppManagementScreen supports multi-select Select All and batch block`() {
    var selectAllClicked = false
    var batchBlockClicked = false
    var toggledSelectPkg: String? = null

    composeTestRule.setContent {
      FireLishTheme {
        AppManagementScreen(
          uiState =
            MainUiState(
              isLoadingApps = false,
              allApps = listOf(gameApp, browserApp),
              visibleApps = listOf(gameApp, browserApp),
              blockedPackages = emptySet(),
              blockedCount = 0,
              allowedCount = 2,
              isSelectionMode = true,
              selectedPackages = setOf(gameApp.packageName),
            ),
          snackbarHostState = remember { SnackbarHostState() },
          loadAppIcon = { null },
          onBack = {},
          onRefreshApps = {},
          onSearchQueryChanged = {},
          onFilterSelected = {},
          onToggleAppBlocked = { _, _ -> },
          onToggleSelectionMode = {},
          onExitSelectionMode = {},
          onTogglePackageSelected = { toggledSelectPkg = it },
          onSelectAllVisible = { selectAllClicked = true },
          onClearSelection = {},
          onBatchBlock = { batchBlockClicked = true },
          onBatchAllow = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("multiselect_toolbar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("select_all_visible_button").performClick()
    assertTrue(selectAllClicked)

    composeTestRule.onNodeWithTag("app_checkbox_com.example.browser").performScrollTo().performClick()
    assertEquals("com.example.browser", toggledSelectPkg)

    composeTestRule.onNodeWithTag("batch_block_button").performClick()
    assertTrue(batchBlockClicked)
  }
}
