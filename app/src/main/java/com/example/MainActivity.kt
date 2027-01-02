package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AppManagementScreen
import com.example.ui.DashboardScreen
import com.example.ui.MainViewModel
import com.example.ui.SplashScreen
import com.example.ui.UiEvent
import com.example.ui.theme.FireLishTheme

private enum class FireLishDestination {
  SPLASH,
  DASHBOARD,
  APP_MANAGEMENT,
}

class MainActivity : ComponentActivity() {
  private val viewModel: MainViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      FireLishTheme {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val snackbarHostState = remember { SnackbarHostState() }
        val context = LocalContext.current
        var destination by rememberSaveable { mutableStateOf(FireLishDestination.SPLASH) }

        val vpnPermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
          ) { result ->
            viewModel.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
          }

        val notificationPermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
          ) { _ ->
            viewModel.refreshNotificationStatus()
          }

        LaunchedEffect(Unit) {
          viewModel.events.collect { event ->
            when (event) {
              is UiEvent.LaunchVpnPermission -> vpnPermissionLauncher.launch(event.intent)
              is UiEvent.ClearedBlockedApps -> {
                val res =
                  snackbarHostState.showSnackbar(
                    message = context.getString(R.string.snackbar_cleared, event.count),
                    actionLabel = context.getString(R.string.snackbar_undo),
                    duration = SnackbarDuration.Short,
                  )
                if (res == SnackbarResult.ActionPerformed) {
                  viewModel.onRestoreClearedBlocked(event.previous)
                }
              }
              is UiEvent.BatchUpdated -> {
                snackbarHostState.showSnackbar(
                  message = context.getString(R.string.snackbar_updated_batch, event.count),
                  duration = SnackbarDuration.Short,
                )
              }
            }
          }
        }

        when (destination) {
          FireLishDestination.SPLASH -> {
            SplashScreen(
              onFinished = {
                destination = FireLishDestination.DASHBOARD
              }
            )
          }
          FireLishDestination.DASHBOARD -> {
            DashboardScreen(
              uiState = uiState,
              snackbarHostState = snackbarHostState,
              loadAppIcon = viewModel::loadAppIcon,
              onGlobalSwitchToggled = viewModel::onGlobalSwitchToggled,
              onOpenAppManagement = { initialFilter ->
                viewModel.onFilterSelected(initialFilter)
                viewModel.exitSelectionMode()
                destination = FireLishDestination.APP_MANAGEMENT
              },
              onOpenSettings = { viewModel.setSettingsSheetVisible(true) },
              onDismissSettings = { viewModel.setSettingsSheetVisible(false) },
              onVpnExplanationAccepted = viewModel::onVpnExplanationAccepted,
              onVpnExplanationDismissed = viewModel::onVpnExplanationDismissed,
              onRestoreClicked = viewModel::onRestoreClicked,
              onDismissRecoveryBanner = viewModel::onDismissRecoveryBanner,
              onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                  runCatching {
                    startActivity(
                      Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                      }
                    )
                  }
                }
              },
              onEngineModeChanged = viewModel::onEngineModeChanged,
              onAutoStartChanged = viewModel::onAutoStartChanged,
              onClearAllBlocked = viewModel::onClearAllBlocked,
            )
          }
          FireLishDestination.APP_MANAGEMENT -> {
            AppManagementScreen(
              uiState = uiState,
              snackbarHostState = snackbarHostState,
              loadAppIcon = viewModel::loadAppIcon,
              onBack = {
                viewModel.exitSelectionMode()
                destination = FireLishDestination.DASHBOARD
              },
              onRefreshApps = viewModel::refreshInstalledApps,
              onSearchQueryChanged = viewModel::onSearchQueryChanged,
              onFilterSelected = viewModel::onFilterSelected,
              onToggleAppBlocked = viewModel::onToggleAppBlocked,
              onToggleSelectionMode = viewModel::toggleSelectionMode,
              onExitSelectionMode = viewModel::exitSelectionMode,
              onTogglePackageSelected = viewModel::togglePackageSelected,
              onSelectAllVisible = viewModel::selectAllVisible,
              onClearSelection = viewModel::clearSelection,
              onBatchBlock = { viewModel.applyBatchBlocked(blocked = true) },
              onBatchAllow = { viewModel.applyBatchBlocked(blocked = false) },
            )
          }
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.refreshNotificationStatus()
  }
}
