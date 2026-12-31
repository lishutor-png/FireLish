package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppFilter
import com.example.model.FirewallDiagnostics
import com.example.model.FirewallMode
import com.example.model.FirewallState
import com.example.model.InstalledAppInfo
import com.example.ui.theme.ActiveGreen
import com.example.ui.theme.BlockedInk
import com.example.ui.theme.SkyPrimary
import com.example.ui.theme.WarningContainer
import com.example.ui.theme.WarningInk

@Composable
fun FireLishScreen(
  uiState: MainUiState,
  snackbarHostState: SnackbarHostState,
  loadAppIcon: suspend (String) -> ImageBitmap?,
  onGlobalSwitchToggled: (Boolean) -> Unit,
  onToggleAppBlocked: (String, Boolean) -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onFilterSelected: (AppFilter) -> Unit,
  onRefreshApps: () -> Unit,
  onOpenSettings: () -> Unit,
  onDismissSettings: () -> Unit,
  onVpnExplanationAccepted: () -> Unit,
  onVpnExplanationDismissed: () -> Unit,
  onRestoreClicked: () -> Unit,
  onDismissRecoveryBanner: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onEngineModeChanged: (FirewallMode) -> Unit,
  onAutoStartChanged: (Boolean) -> Unit,
  onClearAllBlocked: () -> Unit,
) {
  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
      )
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .windowInsetsPadding(WindowInsets.statusBars),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      ) {
        FireLishTopBar(
          onRefresh = onRefreshApps,
          onOpenInfo = onOpenSettings,
        )

        CompactFirewallStatusCard(
          state = uiState.firewallState,
          engineMode = uiState.engineMode,
          diagnostics = uiState.diagnostics,
          onToggle = onGlobalSwitchToggled,
          modifier = Modifier.padding(horizontal = 16.dp),
        )

        if (uiState.showBootRecoveryBanner) {
          RecoveryBanner(
            title = stringResource(R.string.banner_boot_recovery_title),
            body = stringResource(R.string.banner_boot_recovery_body),
            actionLabel = stringResource(R.string.action_restore),
            onAction = onRestoreClicked,
            onDismiss = onDismissRecoveryBanner,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
          )
        } else if (uiState.showRevokedBanner) {
          RecoveryBanner(
            title = stringResource(R.string.banner_revoked_title),
            body = stringResource(R.string.banner_revoked_body),
            actionLabel = stringResource(R.string.action_restore),
            onAction = onRestoreClicked,
            onDismiss = onDismissRecoveryBanner,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
          )
        } else if (
          !uiState.notificationsAllowed &&
            (uiState.firewallState is FirewallState.Active ||
              uiState.firewallState is FirewallState.Idle)
        ) {
          RecoveryBanner(
            title = stringResource(R.string.banner_notification_title),
            body = stringResource(R.string.banner_notification_body),
            actionLabel = stringResource(R.string.action_allow),
            onAction = onRequestNotificationPermission,
            onDismiss = null,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
          )
        }

        Spacer(modifier = Modifier.height(12.dp))

        SearchAndFilterSection(
          query = uiState.searchQuery,
          selectedFilter = uiState.selectedFilter,
          totalCount = uiState.allApps.size,
          gamesCount = uiState.gamesCount,
          blockedCount = uiState.blockedCount,
          allowedCount = uiState.allowedCount,
          onQueryChange = onSearchQueryChanged,
          onFilterSelected = onFilterSelected,
        )

        HorizontalDivider(
          color = MaterialTheme.colorScheme.outlineVariant,
          thickness = 1.dp,
        )

        AppListContent(
          uiState = uiState,
          loadAppIcon = loadAppIcon,
          onToggleAppBlocked = onToggleAppBlocked,
        )
      }
    }
  }

  if (uiState.showVpnExplanationDialog) {
    VpnExplanationDialog(
      onConfirm = onVpnExplanationAccepted,
      onDismiss = onVpnExplanationDismissed,
    )
  }

  if (uiState.showSettingsSheet) {
    FirewallSettingsSheet(
      engineMode = uiState.engineMode,
      autoStartEnabled = uiState.autoStartEnabled,
      blockedCount = uiState.blockedCount,
      diagnostics = uiState.diagnostics,
      onEngineModeChanged = onEngineModeChanged,
      onAutoStartChanged = onAutoStartChanged,
      onClearAllBlocked = onClearAllBlocked,
      onDismiss = onDismissSettings,
    )
  }
}

@Composable
private fun FireLishTopBar(
  onRefresh: () -> Unit,
  onOpenInfo: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(36.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_shield_brand),
        contentDescription = stringResource(R.string.cd_brand_icon),
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp),
      )
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
      )
      Text(
        text = stringResource(R.string.app_tagline),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    IconButton(
      onClick = onRefresh,
      modifier = Modifier.testTag("refresh_apps_button"),
    ) {
      Icon(
        imageVector = Icons.Rounded.Refresh,
        contentDescription = stringResource(R.string.cd_refresh_apps),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
      )
    }

    IconButton(
      onClick = onOpenInfo,
      modifier = Modifier.testTag("firewall_info_button"),
    ) {
      Icon(
        imageVector = Icons.Rounded.Info,
        contentDescription = stringResource(R.string.cd_firewall_info),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun CompactFirewallStatusCard(
  state: FirewallState,
  engineMode: FirewallMode,
  diagnostics: FirewallDiagnostics,
  onToggle: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isChecked =
    state is FirewallState.Active ||
      state is FirewallState.Idle ||
      state is FirewallState.Starting

  val isActive = state is FirewallState.Active
  val isError = state is FirewallState.Error || state is FirewallState.Revoked

  val dotColor =
    when (state) {
      is FirewallState.Active -> ActiveGreen
      is FirewallState.Idle -> SkyPrimary
      is FirewallState.Starting -> SkyPrimary
      is FirewallState.Error -> BlockedInk
      is FirewallState.Revoked -> WarningInk
      is FirewallState.PermissionRequired -> WarningInk
      is FirewallState.Off -> MaterialTheme.colorScheme.outline
    }

  val containerColor =
    when (state) {
      is FirewallState.Active -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
      is FirewallState.Idle -> MaterialTheme.colorScheme.surfaceVariant
      is FirewallState.Error -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
      else -> MaterialTheme.colorScheme.surfaceVariant
    }

  val borderColor =
    when (state) {
      is FirewallState.Active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
      is FirewallState.Error -> MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
      else -> MaterialTheme.colorScheme.outlineVariant
    }

  val title =
    when (state) {
      is FirewallState.Off -> stringResource(R.string.status_off)
      is FirewallState.Starting -> stringResource(R.string.status_starting)
      is FirewallState.Idle -> stringResource(R.string.status_idle_no_apps)
      is FirewallState.Active ->
        when (state.blockedCount) {
          0 -> stringResource(R.string.status_active_no_apps)
          1 -> stringResource(R.string.status_active_blocking_one)
          else -> stringResource(R.string.status_active_blocking, state.blockedCount)
        }
      is FirewallState.PermissionRequired -> stringResource(R.string.status_permission_needed)
      is FirewallState.Revoked -> stringResource(R.string.status_revoked)
      is FirewallState.Error -> stringResource(R.string.status_error)
    }

  val modeLabel =
    if (engineMode == FirewallMode.ISOLATED_BLOCK) {
      stringResource(R.string.status_sub_isolated)
    } else {
      stringResource(R.string.status_sub_forwarding)
    }

  val subtitle =
    when (state) {
      is FirewallState.Off,
      is FirewallState.PermissionRequired,
      is FirewallState.Revoked -> stringResource(R.string.status_sub_off)
      is FirewallState.Error -> state.message
      is FirewallState.Starting,
      is FirewallState.Idle -> modeLabel
      is FirewallState.Active -> {
        val parts = mutableListOf(modeLabel)
        if (diagnostics.droppedPackets > 0L) {
          parts.add(stringResource(R.string.status_sub_blocked_count, diagnostics.droppedPackets))
        } else if (engineMode == FirewallMode.FULL_TUN_FORWARDING && diagnostics.forwardedPackets > 0L) {
          parts.add(
            stringResource(R.string.status_sub_forwarded_count, diagnostics.forwardedPackets)
          )
        }
        parts.joinToString(" · ")
      }
    }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("firewall_status_card"),
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor),
      )

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color =
            if (isError && state is FirewallState.Error) {
              MaterialTheme.colorScheme.error
            } else {
              MaterialTheme.colorScheme.onSurface
            },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color =
            if (isActive) {
              MaterialTheme.colorScheme.onPrimaryContainer
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      Switch(
        checked = isChecked,
        onCheckedChange = onToggle,
        enabled = state !is FirewallState.Starting,
        modifier = Modifier.testTag("global_firewall_switch"),
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surface,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
          ),
      )
    }
  }
}

@Composable
private fun RecoveryBanner(
  title: String,
  body: String,
  actionLabel: String,
  onAction: () -> Unit,
  onDismiss: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth().testTag("recovery_banner"),
    shape = RoundedCornerShape(12.dp),
    color = WarningContainer,
    border = BorderStroke(1.dp, WarningInk.copy(alpha = 0.25f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Rounded.Warning,
        contentDescription = null,
        tint = WarningInk,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = WarningInk,
        )
        Text(
          text = body,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      TextButton(
        onClick = onAction,
        modifier = Modifier.testTag("recovery_action_button"),
      ) {
        Text(text = actionLabel, color = WarningInk, fontWeight = FontWeight.SemiBold)
      }
      if (onDismiss != null) {
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("recovery_dismiss_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.action_dismiss),
            tint = WarningInk,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SearchAndFilterSection(
  query: String,
  selectedFilter: AppFilter,
  totalCount: Int,
  gamesCount: Int,
  blockedCount: Int,
  allowedCount: Int,
  onQueryChange: (String) -> Unit,
  onFilterSelected: (AppFilter) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      modifier =
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("search_apps_input"),
      singleLine = true,
      placeholder = {
        Text(
          text = stringResource(R.string.search_placeholder),
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      leadingIcon = {
        Icon(
          imageVector = Icons.Rounded.Search,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      },
      trailingIcon = {
        if (query.isNotEmpty()) {
          IconButton(
            onClick = { onQueryChange("") },
            modifier = Modifier.testTag("clear_search_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.cd_clear_search),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      },
      shape = RoundedCornerShape(12.dp),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = MaterialTheme.colorScheme.primary,
          unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        ),
      textStyle = MaterialTheme.typography.bodyMedium,
    )

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val chipItems =
        listOf(
          Triple(AppFilter.ALL, "${stringResource(R.string.filter_all)} ($totalCount)", "filter_all"),
          Triple(
            AppFilter.GAMES,
            "${stringResource(R.string.filter_games)} ($gamesCount)",
            "filter_games",
          ),
          Triple(
            AppFilter.BLOCKED,
            "${stringResource(R.string.filter_blocked)} ($blockedCount)",
            "filter_blocked",
          ),
          Triple(
            AppFilter.ALLOWED,
            "${stringResource(R.string.filter_allowed)} ($allowedCount)",
            "filter_allowed",
          ),
        )

      chipItems.forEach { (filter, label, tag) ->
        val selected = selectedFilter == filter
        FilterChip(
          selected = selected,
          onClick = { onFilterSelected(filter) },
          modifier = Modifier.heightIn(min = 48.dp).testTag(tag),
          label = { Text(text = label, style = MaterialTheme.typography.labelMedium) },
          leadingIcon =
            if (filter == AppFilter.GAMES) {
              {
                Icon(
                  painter = painterResource(R.drawable.ic_games),
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              }
            } else {
              null
            },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
              selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
            ),
          border =
            FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = selected,
              borderColor = MaterialTheme.colorScheme.outlineVariant,
              selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
            ),
          shape = RoundedCornerShape(10.dp),
        )
      }
    }
  }
}

@Composable
private fun AppListContent(
  uiState: MainUiState,
  loadAppIcon: suspend (String) -> ImageBitmap?,
  onToggleAppBlocked: (String, Boolean) -> Unit,
) {
  when {
    uiState.isLoadingApps -> {
      Box(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(32.dp),
          )
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = stringResource(R.string.loading_apps),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    uiState.visibleApps.isEmpty() -> {
      val (titleRes, bodyRes) =
        when {
          uiState.searchQuery.isNotBlank() ->
            R.string.empty_search_title to R.string.empty_search_body
          uiState.selectedFilter == AppFilter.BLOCKED ->
            R.string.empty_blocked_title to R.string.empty_blocked_body
          uiState.selectedFilter == AppFilter.GAMES ->
            R.string.empty_games_title to R.string.empty_games_body
          else -> R.string.empty_all_title to R.string.empty_all_body
        }
      Box(
        modifier =
          Modifier.fillMaxSize()
            .padding(32.dp)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Box(
            modifier =
              Modifier.size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_shield_outline),
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(24.dp),
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = stringResource(bodyRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    else -> {
      LazyColumn(
        modifier =
          Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("installed_apps_list"),
        contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        items(items = uiState.visibleApps, key = { it.packageName }) { app ->
          val isBlocked = app.packageName in uiState.blockedPackages
          AppRow(
            app = app,
            isBlocked = isBlocked,
            loadAppIcon = loadAppIcon,
            onToggle = { blocked -> onToggleAppBlocked(app.packageName, blocked) },
          )
          HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            thickness = 0.5.dp,
            modifier = Modifier.padding(start = 72.dp, end = 16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AppRow(
  app: InstalledAppInfo,
  isBlocked: Boolean,
  loadAppIcon: suspend (String) -> ImageBitmap?,
  onToggle: (Boolean) -> Unit,
) {
  var iconBitmap by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(app.packageName) {
    iconBitmap = loadAppIcon(app.packageName)
  }

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 72.dp)
        .clickable { onToggle(!isBlocked) }
        .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
        .testTag("app_row_${app.packageName}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val bmp = iconBitmap
    if (bmp != null) {
      Image(
        bitmap = bmp,
        contentDescription = stringResource(R.string.cd_app_icon, app.label),
        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)),
      )
    } else {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = app.label.take(1).uppercase(),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }

    Spacer(modifier = Modifier.width(14.dp))

    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = app.label,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (app.isGame) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(4.dp),
          ) {
            Text(
              text = stringResource(R.string.badge_game),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(2.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = app.packageName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        StatusPill(isBlocked = isBlocked)
      }
    }

    Spacer(modifier = Modifier.width(8.dp))

    Switch(
      checked = isBlocked,
      onCheckedChange = onToggle,
      modifier = Modifier.testTag("app_toggle_${app.packageName}"),
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = Color.White,
          checkedTrackColor = BlockedInk,
          uncheckedThumbColor = MaterialTheme.colorScheme.outline,
          uncheckedTrackColor = MaterialTheme.colorScheme.surface,
          uncheckedBorderColor = MaterialTheme.colorScheme.outline,
        ),
    )
  }
}

@Composable
private fun StatusPill(isBlocked: Boolean) {
  val bg =
    if (isBlocked) {
      MaterialTheme.colorScheme.errorContainer
    } else {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    }
  val fg =
    if (isBlocked) {
      MaterialTheme.colorScheme.onErrorContainer
    } else {
      MaterialTheme.colorScheme.onPrimaryContainer
    }
  val text =
    stringResource(if (isBlocked) R.string.label_blocked else R.string.label_allowed)

  Surface(color = bg, shape = RoundedCornerShape(4.dp)) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = fg,
      modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
    )
  }
}
