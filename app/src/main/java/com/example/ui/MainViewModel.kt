package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.VpnService
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirewallPreferences
import com.example.data.FirewallPreferencesRepository
import com.example.data.InstalledAppsRepository
import com.example.firewall.FireLishVpnService
import com.example.firewall.FirewallRuntimeState
import com.example.firewall.NotificationHelper
import com.example.model.AppFilter
import com.example.model.FirewallDiagnostics
import com.example.model.FirewallMode
import com.example.model.FirewallState
import com.example.model.InstalledAppInfo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
  val isLoadingApps: Boolean = true,
  val allApps: List<InstalledAppInfo> = emptyList(),
  val visibleApps: List<InstalledAppInfo> = emptyList(),
  val blockedAppsPreview: List<InstalledAppInfo> = emptyList(),
  val blockedPackages: Set<String> = emptySet(),
  val searchQuery: String = "",
  val selectedFilter: AppFilter = AppFilter.ALL,
  val isSelectionMode: Boolean = false,
  val selectedPackages: Set<String> = emptySet(),
  val blockedCount: Int = 0,
  val allowedCount: Int = 0,
  val engineMode: FirewallMode = FirewallMode.ISOLATED_BLOCK,
  val autoStartEnabled: Boolean = true,
  val vpnExplanationAccepted: Boolean = false,
  val showBootRecoveryBanner: Boolean = false,
  val showRevokedBanner: Boolean = false,
  val notificationsAllowed: Boolean = true,
  val firewallState: FirewallState = FirewallState.Off,
  val diagnostics: FirewallDiagnostics = FirewallDiagnostics(),
  val showVpnExplanationDialog: Boolean = false,
  val showSettingsSheet: Boolean = false,
)

sealed interface UiEvent {
  data class LaunchVpnPermission(val intent: Intent) : UiEvent

  data class ClearedBlockedApps(val count: Int, val previous: Set<String>) : UiEvent

  data class BatchUpdated(val count: Int) : UiEvent
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val prefsRepository = FirewallPreferencesRepository(appContext)
  private val appsRepository = InstalledAppsRepository(appContext)

  private val allAppsFlow = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
  private val isLoadingAppsFlow = MutableStateFlow(true)
  private val searchQueryFlow = MutableStateFlow("")
  private val selectedFilterFlow = MutableStateFlow(AppFilter.ALL)
  private val selectionStateFlow = MutableStateFlow(SelectionState())
  private val showVpnDialogFlow = MutableStateFlow(false)
  private val showSettingsSheetFlow = MutableStateFlow(false)
  private val notificationsAllowedFlow =
    MutableStateFlow(NotificationHelper.canPostNotifications(appContext))

  private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 4)
  val events: SharedFlow<UiEvent> = _events.asSharedFlow()

  private val localControlsFlow =
    combine(
      allAppsFlow,
      isLoadingAppsFlow,
      searchQueryFlow,
      selectedFilterFlow,
      selectionStateFlow,
    ) { apps, loading, query, filter, selection ->
      LocalControls(apps, loading, query, filter, selection)
    }

  private val overlayStateFlow =
    combine(showVpnDialogFlow, showSettingsSheetFlow, notificationsAllowedFlow) {
      vpnDialog,
      sheet,
      notifAllowed ->
      OverlayState(vpnDialog, sheet, notifAllowed)
    }

  val uiState: StateFlow<MainUiState> =
    combine(
        localControlsFlow,
        prefsRepository.preferencesFlow,
        FirewallRuntimeState.state,
        FirewallRuntimeState.diagnostics,
        overlayStateFlow,
      ) { controls, prefs, fwState, diag, overlay ->
        buildUiState(controls, prefs, fwState, diag, overlay)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(),
      )

  init {
    refreshInstalledApps()
  }

  fun refreshInstalledApps() {
    viewModelScope.launch {
      isLoadingAppsFlow.value = true
      allAppsFlow.value = appsRepository.loadInstalledApps()
      isLoadingAppsFlow.value = false
    }
  }

  fun refreshNotificationStatus() {
    notificationsAllowedFlow.value = NotificationHelper.canPostNotifications(appContext)
  }

  suspend fun loadAppIcon(packageName: String): ImageBitmap? =
    appsRepository.loadAppIcon(packageName)

  fun onSearchQueryChanged(query: String) {
    searchQueryFlow.value = query
  }

  fun onFilterSelected(filter: AppFilter) {
    selectedFilterFlow.value = filter
  }

  fun toggleSelectionMode() {
    val current = selectionStateFlow.value
    selectionStateFlow.value =
      if (current.active) {
        SelectionState(active = false, selectedPackages = emptySet())
      } else {
        SelectionState(active = true, selectedPackages = emptySet())
      }
  }

  fun exitSelectionMode() {
    selectionStateFlow.value = SelectionState()
  }

  fun togglePackageSelected(packageName: String) {
    val current = selectionStateFlow.value
    val next = current.selectedPackages.toMutableSet()
    if (!next.add(packageName)) {
      next.remove(packageName)
    }
    selectionStateFlow.value = SelectionState(active = true, selectedPackages = next)
  }

  fun selectAllVisible() {
    val visible = uiState.value.visibleApps.map { it.packageName }.toSet()
    selectionStateFlow.value = SelectionState(active = true, selectedPackages = visible)
  }

  fun clearSelection() {
    selectionStateFlow.value = selectionStateFlow.value.copy(selectedPackages = emptySet())
  }

  fun applyBatchBlocked(blocked: Boolean) {
    val targets = selectionStateFlow.value.selectedPackages
    if (targets.isEmpty()) return
    val currentBlocked = uiState.value.blockedPackages.toMutableSet()
    if (blocked) {
      currentBlocked.addAll(targets)
    } else {
      currentBlocked.removeAll(targets)
    }
    selectionStateFlow.value = SelectionState()
    viewModelScope.launch {
      // Single atomic DataStore edit so active VPN receives at most one rule update
      prefsRepository.replaceBlockedPackages(currentBlocked)
      notifyServiceRulesChanged()
      _events.tryEmit(UiEvent.BatchUpdated(targets.size))
    }
  }

  fun setSettingsSheetVisible(visible: Boolean) {
    showSettingsSheetFlow.value = visible
  }

  fun onGlobalSwitchToggled(turnOn: Boolean) {
    if (turnOn) {
      val prepareIntent = VpnService.prepare(appContext)
      if (prepareIntent != null) {
        val current = uiState.value
        if (!current.vpnExplanationAccepted) {
          showVpnDialogFlow.value = true
        } else {
          _events.tryEmit(UiEvent.LaunchVpnPermission(prepareIntent))
        }
        return
      }
      startFirewallService()
    } else {
      stopFirewallService()
    }
  }

  fun onVpnExplanationDismissed() {
    showVpnDialogFlow.value = false
  }

  fun onVpnExplanationAccepted() {
    showVpnDialogFlow.value = false
    viewModelScope.launch {
      prefsRepository.setVpnExplanationAccepted(true)
      val prepareIntent = VpnService.prepare(appContext)
      if (prepareIntent != null) {
        _events.tryEmit(UiEvent.LaunchVpnPermission(prepareIntent))
      } else {
        startFirewallService()
      }
    }
  }

  fun onVpnPermissionResult(granted: Boolean) {
    if (granted) {
      startFirewallService()
    } else {
      viewModelScope.launch { prefsRepository.setFirewallEnabled(false) }
      FirewallRuntimeState.updateState(FirewallState.PermissionRequired)
    }
  }

  fun onRestoreClicked() {
    onGlobalSwitchToggled(turnOn = true)
  }

  fun onDismissRecoveryBanner() {
    viewModelScope.launch {
      prefsRepository.clearBootRecoveryAndRevoked()
      NotificationHelper.cancelRecoveryNotifications(appContext)
    }
  }

  fun onToggleAppBlocked(packageName: String, blocked: Boolean) {
    viewModelScope.launch {
      prefsRepository.setPackageBlocked(packageName, blocked)
      notifyServiceRulesChanged()
    }
  }

  fun onClearAllBlocked() {
    val previous = uiState.value.blockedPackages
    if (previous.isEmpty()) return
    viewModelScope.launch {
      prefsRepository.replaceBlockedPackages(emptySet())
      notifyServiceRulesChanged()
      _events.tryEmit(UiEvent.ClearedBlockedApps(previous.size, previous))
    }
  }

  fun onRestoreClearedBlocked(packages: Set<String>) {
    viewModelScope.launch {
      prefsRepository.replaceBlockedPackages(packages)
      notifyServiceRulesChanged()
    }
  }

  fun onEngineModeChanged(mode: FirewallMode) {
    viewModelScope.launch {
      prefsRepository.setEngineMode(mode)
      notifyServiceRulesChanged()
    }
  }

  fun onAutoStartChanged(enabled: Boolean) {
    viewModelScope.launch { prefsRepository.setAutoStartEnabled(enabled) }
  }

  private fun startFirewallService() {
    viewModelScope.launch {
      prefsRepository.setFirewallEnabled(true)
      prefsRepository.clearBootRecoveryAndRevoked()
      NotificationHelper.cancelRecoveryNotifications(appContext)
      val intent =
        Intent(appContext, FireLishVpnService::class.java).apply {
          action = FireLishVpnService.ACTION_START
        }
      runCatching { ContextCompat.startForegroundService(appContext, intent) }
        .onFailure { err ->
          prefsRepository.setFirewallEnabled(false)
          FirewallRuntimeState.updateState(
            FirewallState.Error(err.message ?: "Unable to start VPN service.")
          )
        }
    }
  }

  private fun stopFirewallService() {
    viewModelScope.launch {
      prefsRepository.setFirewallEnabled(false)
      prefsRepository.clearBootRecoveryAndRevoked()
      NotificationHelper.cancelRecoveryNotifications(appContext)
      val intent =
        Intent(appContext, FireLishVpnService::class.java).apply {
          action = FireLishVpnService.ACTION_STOP
        }
      val stopped = runCatching { appContext.startService(intent) }.isSuccess
      if (!stopped) {
        appContext.stopService(Intent(appContext, FireLishVpnService::class.java))
        FirewallRuntimeState.resetToOff()
      }
    }
  }

  private fun notifyServiceRulesChanged() {
    val state = FirewallRuntimeState.state.value
    if (
      state is FirewallState.Active ||
        state is FirewallState.Idle ||
        state is FirewallState.Starting
    ) {
      val intent =
        Intent(appContext, FireLishVpnService::class.java).apply {
          action = FireLishVpnService.ACTION_UPDATE_RULES
        }
      runCatching { appContext.startService(intent) }
    }
  }

  private fun buildUiState(
    controls: LocalControls,
    prefs: FirewallPreferences,
    fwState: FirewallState,
    diag: FirewallDiagnostics,
    overlay: OverlayState,
  ): MainUiState {
    val apps = controls.apps
    val blockedSet = prefs.blockedPackages
    val query = controls.query.trim().lowercase()

    val blockedApps =
      apps
        .filter { it.packageName in blockedSet }
        .sortedBy { it.label.lowercase() }

    val blockedCount = blockedApps.size
    val allowedCount = apps.size - blockedCount

    val filtered =
      apps
        .asSequence()
        .filter { app ->
          when (controls.filter) {
            AppFilter.ALL -> true
            AppFilter.BLOCKED -> app.packageName in blockedSet
            AppFilter.ALLOWED -> app.packageName !in blockedSet
          }
        }
        .filter { app ->
          query.isEmpty() ||
            app.label.lowercase().contains(query) ||
            app.packageName.lowercase().contains(query)
        }
        .sortedWith(
          compareByDescending<InstalledAppInfo> { it.packageName in blockedSet }
            .thenBy { it.label.lowercase() }
        )
        .toList()

    val isServiceStopped =
      fwState is FirewallState.Off ||
        fwState is FirewallState.Revoked ||
        fwState is FirewallState.PermissionRequired

    val showBootBanner = isServiceStopped && prefs.bootRecoveryNeeded
    val showRevokedBanner =
      (fwState is FirewallState.Revoked) ||
        (isServiceStopped && prefs.lastRevoked && !showBootBanner)

    return MainUiState(
      isLoadingApps = controls.isLoading,
      allApps = apps,
      visibleApps = filtered,
      blockedAppsPreview = blockedApps,
      blockedPackages = blockedSet,
      searchQuery = controls.query,
      selectedFilter = controls.filter,
      isSelectionMode = controls.selection.active,
      selectedPackages = controls.selection.selectedPackages,
      blockedCount = blockedCount,
      allowedCount = allowedCount,
      engineMode = prefs.engineMode,
      autoStartEnabled = prefs.autoStartEnabled,
      vpnExplanationAccepted = prefs.vpnExplanationAccepted,
      showBootRecoveryBanner = showBootBanner,
      showRevokedBanner = showRevokedBanner,
      notificationsAllowed = overlay.notificationsAllowed,
      firewallState = fwState,
      diagnostics = diag,
      showVpnExplanationDialog = overlay.showVpnDialog,
      showSettingsSheet = overlay.showSettingsSheet,
    )
  }

  private data class SelectionState(
    val active: Boolean = false,
    val selectedPackages: Set<String> = emptySet(),
  )

  private data class LocalControls(
    val apps: List<InstalledAppInfo>,
    val isLoading: Boolean,
    val query: String,
    val filter: AppFilter,
    val selection: SelectionState,
  )

  private data class OverlayState(
    val showVpnDialog: Boolean,
    val showSettingsSheet: Boolean,
    val notificationsAllowed: Boolean,
  )
}
