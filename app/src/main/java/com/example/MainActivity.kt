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
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.FireLishScreen
import com.example.ui.MainViewModel
import com.example.ui.UiEvent
import com.example.ui.theme.FireLishTheme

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
            }
          }
        }

        FireLishScreen(
          uiState = uiState,
          snackbarHostState = snackbarHostState,
          loadAppIcon = viewModel::loadAppIcon,
          onGlobalSwitchToggled = viewModel::onGlobalSwitchToggled,
          onToggleAppBlocked = viewModel::onToggleAppBlocked,
          onSearchQueryChanged = viewModel::onSearchQueryChanged,
          onFilterSelected = viewModel::onFilterSelected,
          onRefreshApps = viewModel::refreshInstalledApps,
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
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.refreshNotificationStatus()
  }
}
