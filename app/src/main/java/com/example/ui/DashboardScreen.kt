package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppFilter
import com.example.model.FirewallMode
import com.example.model.FirewallState
import com.example.model.InstalledAppInfo
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryDark
import com.example.ui.theme.BrandSoftBlue
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusDangerContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer

private const val MAX_PREVIEW_ITEMS = 5

@Composable
fun DashboardScreen(
  uiState: MainUiState,
  snackbarHostState: SnackbarHostState,
  loadAppIcon: suspend (String) -> ImageBitmap?,
  onGlobalSwitchToggled: (Boolean) -> Unit,
  onOpenAppManagement: (AppFilter) -> Unit,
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
      LazyColumn(
        modifier =
          Modifier.fillMaxSize()
            .widthIn(max = 680.dp)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        item {
          DashboardHeader(onOpenSettings = onOpenSettings)
        }

        item {
          FirewallStatusHeroCard(
            state = uiState.firewallState,
            engineMode = uiState.engineMode,
            onToggle = onGlobalSwitchToggled,
          )
        }

        if (uiState.showBootRecoveryBanner) {
          item {
            RecoveryBanner(
              title = stringResource(R.string.banner_boot_recovery_title),
              body = stringResource(R.string.banner_boot_recovery_body),
              actionLabel = stringResource(R.string.action_restore),
              onAction = onRestoreClicked,
              onDismiss = onDismissRecoveryBanner,
            )
          }
        } else if (uiState.showRevokedBanner) {
          item {
            RecoveryBanner(
              title = stringResource(R.string.banner_revoked_title),
              body = stringResource(R.string.banner_revoked_body),
              actionLabel = stringResource(R.string.action_restore),
              onAction = onRestoreClicked,
              onDismiss = onDismissRecoveryBanner,
            )
          }
        } else if (
          !uiState.notificationsAllowed &&
            (uiState.firewallState is FirewallState.Active ||
              uiState.firewallState is FirewallState.Idle)
        ) {
          item {
            RecoveryBanner(
              title = stringResource(R.string.banner_notification_title),
              body = stringResource(R.string.banner_notification_body),
              actionLabel = stringResource(R.string.action_allow),
              onAction = onRequestNotificationPermission,
              onDismiss = null,
            )
          }
        }

        item {
          StatsRow(
            blockedCount = uiState.blockedCount,
            allowedCount = uiState.allowedCount,
            onBlockedClick = { onOpenAppManagement(AppFilter.BLOCKED) },
            onAllowedClick = { onOpenAppManagement(AppFilter.ALLOWED) },
          )
        }

        item {
          ManageAppsEntryCard(
            totalApps = uiState.allApps.size,
            onClick = { onOpenAppManagement(AppFilter.ALL) },
          )
        }

        item {
          BlockedAppsPreviewCard(
            blockedApps = uiState.blockedAppsPreview,
            loadAppIcon = loadAppIcon,
            onManageClick = { onOpenAppManagement(AppFilter.ALL) },
            onViewAllBlocked = { onOpenAppManagement(AppFilter.BLOCKED) },
          )
        }

        item {
          Spacer(modifier = Modifier.height(12.dp))
        }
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
private fun DashboardHeader(onOpenSettings: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = BrandSoftBlue,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.size(46.dp),
    ) {
      Image(
        painter = painterResource(R.drawable.firelish_mascot),
        contentDescription = stringResource(R.string.cd_brand_icon),
        contentScale = ContentScale.Fit,
        modifier = Modifier.padding(4.dp),
      )
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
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

    Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      IconButton(
        onClick = onOpenSettings,
        modifier = Modifier.testTag("firewall_info_button"),
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_sliders),
          contentDescription = stringResource(R.string.cd_firewall_info),
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun FirewallStatusHeroCard(
  state: FirewallState,
  engineMode: FirewallMode,
  onToggle: (Boolean) -> Unit,
) {
  val isChecked =
    state is FirewallState.Active ||
      state is FirewallState.Idle ||
      state is FirewallState.Starting

  val accentColor =
    when (state) {
      is FirewallState.Active -> StatusSuccess
      is FirewallState.Idle,
      is FirewallState.Starting -> BrandPrimary
      is FirewallState.Error -> StatusDanger
      is FirewallState.Revoked,
      is FirewallState.PermissionRequired -> StatusWarning
      is FirewallState.Off -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  val iconBg =
    when (state) {
      is FirewallState.Active -> StatusSuccessContainer
      is FirewallState.Idle,
      is FirewallState.Starting -> BrandSoftBlue
      is FirewallState.Error -> StatusDangerContainer
      is FirewallState.Revoked,
      is FirewallState.PermissionRequired -> StatusWarningContainer
      is FirewallState.Off -> MaterialTheme.colorScheme.surfaceVariant
    }

  val borderColor =
    when (state) {
      is FirewallState.Active -> StatusSuccess.copy(alpha = 0.40f)
      is FirewallState.Error -> StatusDanger.copy(alpha = 0.35f)
      is FirewallState.Revoked,
      is FirewallState.PermissionRequired -> StatusWarning.copy(alpha = 0.35f)
      else -> MaterialTheme.colorScheme.outlineVariant
    }

  val badgeText =
    when (state) {
      is FirewallState.Active -> stringResource(R.string.status_badge_active)
      is FirewallState.Starting -> stringResource(R.string.status_badge_starting)
      is FirewallState.Idle -> stringResource(R.string.status_badge_idle)
      is FirewallState.Revoked -> stringResource(R.string.status_badge_revoked)
      is FirewallState.Error -> stringResource(R.string.status_badge_error)
      is FirewallState.Off,
      is FirewallState.PermissionRequired -> stringResource(R.string.status_badge_inactive)
    }

  val headline =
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

  val description =
    when (state) {
      is FirewallState.Off -> stringResource(R.string.status_desc_off)
      is FirewallState.Starting -> stringResource(R.string.status_desc_starting)
      is FirewallState.Idle -> stringResource(R.string.status_desc_idle)
      is FirewallState.Active ->
        if (state.mode == FirewallMode.ISOLATED_BLOCK) {
          stringResource(R.string.status_desc_active_isolated)
        } else {
          stringResource(R.string.status_desc_active_forwarding)
        }
      is FirewallState.PermissionRequired -> stringResource(R.string.status_desc_permission)
      is FirewallState.Revoked -> stringResource(R.string.status_desc_revoked)
      is FirewallState.Error -> state.message
    }

  val iconRes =
    when (state) {
      is FirewallState.Active -> R.drawable.ic_shield_check
      is FirewallState.Error,
      is FirewallState.Revoked,
      is FirewallState.PermissionRequired -> R.drawable.ic_shield_alert
      else -> R.drawable.ic_shield_outline
    }

  val modeName =
    if (engineMode == FirewallMode.ISOLATED_BLOCK) {
      stringResource(R.string.status_sub_isolated)
    } else {
      stringResource(R.string.status_sub_forwarding)
    }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("firewall_status_card"),
    shape = RoundedCornerShape(22.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.2.dp, borderColor),
    shadowElevation = 1.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier.size(52.dp).clip(CircleShape).background(iconBg),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(26.dp),
          )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
          Surface(
            color = iconBg,
            shape = RoundedCornerShape(999.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Box(
                modifier = Modifier.size(6.dp).clip(CircleShape).background(accentColor),
              )
              Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
              )
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = headline,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
          )
        }

        Switch(
          checked = isChecked,
          onCheckedChange = onToggle,
          enabled = state !is FirewallState.Starting,
          modifier = Modifier.testTag("global_firewall_switch"),
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = BrandPrimary,
              uncheckedThumbColor = MaterialTheme.colorScheme.outline,
              uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
              uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            ),
        )
      }

      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = modeName,
          style = MaterialTheme.typography.labelMedium,
          color = BrandPrimaryDark,
        )
        Text(
          text =
            if (state is FirewallState.Active) {
              stringResource(R.string.diag_open)
            } else {
              stringResource(R.string.status_sub_off)
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun StatsRow(
  blockedCount: Int,
  allowedCount: Int,
  onBlockedClick: () -> Unit,
  onAllowedClick: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    StatTile(
      label = stringResource(R.string.stat_blocked_title),
      value = blockedCount.toString(),
      subtitle = stringResource(R.string.stat_blocked_sub),
      accentColor = StatusDanger,
      pillBg = StatusDangerContainer,
      onClick = onBlockedClick,
      testTag = "stat_blocked_card",
      modifier = Modifier.weight(1f),
    )
    StatTile(
      label = stringResource(R.string.stat_allowed_title),
      value = allowedCount.toString(),
      subtitle = stringResource(R.string.stat_allowed_sub),
      accentColor = StatusSuccess,
      pillBg = StatusSuccessContainer,
      onClick = onAllowedClick,
      testTag = "stat_allowed_card",
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun StatTile(
  label: String,
  value: String,
  subtitle: String,
  accentColor: Color,
  pillBg: Color,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.clickable(onClick = onClick).testTag(testTag),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
        Box(
          modifier = Modifier.size(8.dp).clip(CircleShape).background(accentColor),
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
        color = accentColor,
      )
      Surface(color = pillBg, shape = RoundedCornerShape(6.dp)) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = accentColor,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
      }
    }
  }
}

@Composable
private fun ManageAppsEntryCard(
  totalApps: Int,
  onClick: () -> Unit,
) {
  Surface(
    modifier =
      Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("open_app_management_button"),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(BrandSoftBlue),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_apps_grid),
          contentDescription = null,
          tint = BrandPrimary,
          modifier = Modifier.size(22.dp),
        )
      }
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.manage_card_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.manage_card_sub, totalApps),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
private fun BlockedAppsPreviewCard(
  blockedApps: List<InstalledAppInfo>,
  loadAppIcon: suspend (String) -> ImageBitmap?,
  onManageClick: () -> Unit,
  onViewAllBlocked: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("blocked_preview_card"),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = stringResource(R.string.section_blocked_preview),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        TextButton(
          onClick = if (blockedApps.isNotEmpty()) onViewAllBlocked else onManageClick,
          modifier = Modifier.testTag("preview_manage_button"),
        ) {
          Text(
            text =
              stringResource(
                if (blockedApps.isNotEmpty()) R.string.action_view_all else R.string.action_manage_apps
              ),
            color = BrandPrimary,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      if (blockedApps.isEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier =
              Modifier.size(46.dp)
                .clip(CircleShape)
                .background(BrandSoftBlue),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_shield_outline),
              contentDescription = null,
              tint = BrandPrimary,
              modifier = Modifier.size(22.dp),
            )
          }
          Text(
            text = stringResource(R.string.preview_empty_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.preview_empty_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Button(
            onClick = onManageClick,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandPrimary),
            modifier = Modifier.testTag("empty_manage_apps_button"),
          ) {
            Text(text = stringResource(R.string.action_manage_apps))
          }
        }
      } else {
        val shown = blockedApps.take(MAX_PREVIEW_ITEMS)
        shown.forEachIndexed { idx, app ->
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable(onClick = onViewAllBlocked)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("preview_app_${app.packageName}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            AppIconView(
              packageName = app.packageName,
              label = app.label,
              loadAppIcon = loadAppIcon,
              size = 38.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = app.label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (app.isGame) {
                Text(
                  text = stringResource(R.string.badge_game),
                  style = MaterialTheme.typography.labelSmall,
                  color = BrandPrimaryDark,
                )
              }
            }
            Spacer(modifier = Modifier.width(8.dp))
            PolicyStatusPill(isBlocked = true)
          }
          if (idx < shown.lastIndex || blockedApps.size > MAX_PREVIEW_ITEMS) {
            HorizontalDivider(
              color = MaterialTheme.colorScheme.outlineVariant,
              modifier = Modifier.padding(start = 66.dp, end = 16.dp),
            )
          }
        }

        if (blockedApps.size > MAX_PREVIEW_ITEMS) {
          val remaining = blockedApps.size - MAX_PREVIEW_ITEMS
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable(onClick = onViewAllBlocked)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.preview_more_count, remaining),
              style = MaterialTheme.typography.labelMedium,
              color = BrandPrimary,
            )
          }
        }
      }
    }
  }
}
