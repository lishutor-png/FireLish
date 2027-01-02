package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppFilter
import com.example.model.InstalledAppInfo
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryDark
import com.example.ui.theme.BrandSoftBlue
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess

@Composable
fun AppManagementScreen(
  uiState: MainUiState,
  snackbarHostState: SnackbarHostState,
  loadAppIcon: suspend (String) -> ImageBitmap?,
  onBack: () -> Unit,
  onRefreshApps: () -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onFilterSelected: (AppFilter) -> Unit,
  onToggleAppBlocked: (String, Boolean) -> Unit,
  onToggleSelectionMode: () -> Unit,
  onExitSelectionMode: () -> Unit,
  onTogglePackageSelected: (String) -> Unit,
  onSelectAllVisible: () -> Unit,
  onClearSelection: () -> Unit,
  onBatchBlock: () -> Unit,
  onBatchAllow: () -> Unit,
) {
  BackHandler {
    if (uiState.isSelectionMode) {
      onExitSelectionMode()
    } else {
      onBack()
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier =
          if (!uiState.isSelectionMode) {
            Modifier.windowInsetsPadding(WindowInsets.navigationBars)
          } else {
            Modifier
          },
      )
    },
    bottomBar = {
      if (uiState.isSelectionMode) {
        BatchActionBottomBar(
          selectedCount = uiState.selectedPackages.size,
          onBlockSelected = onBatchBlock,
          onAllowSelected = onBatchAllow,
        )
      }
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
        modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("app_management_screen"),
      ) {
        AppManagementTopBar(
          blockedCount = uiState.blockedCount,
          allowedCount = uiState.allowedCount,
          isSelectionMode = uiState.isSelectionMode,
          selectedCount = uiState.selectedPackages.size,
          onBack = {
            if (uiState.isSelectionMode) onExitSelectionMode() else onBack()
          },
          onRefresh = onRefreshApps,
          onToggleSelectionMode = onToggleSelectionMode,
        )

        Column(
          modifier =
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChanged,
            modifier = Modifier.fillMaxWidth().testTag("search_apps_input"),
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
              if (uiState.searchQuery.isNotEmpty()) {
                IconButton(
                  onClick = { onSearchQueryChanged("") },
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
            shape = RoundedCornerShape(14.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BrandPrimary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              ),
            textStyle = MaterialTheme.typography.bodyMedium,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterTabChip(
              label = "${stringResource(R.string.filter_all)} (${uiState.allApps.size})",
              selected = uiState.selectedFilter == AppFilter.ALL,
              onClick = { onFilterSelected(AppFilter.ALL) },
              testTag = "filter_all",
              modifier = Modifier.weight(1f),
            )
            FilterTabChip(
              label = "${stringResource(R.string.filter_blocked)} (${uiState.blockedCount})",
              selected = uiState.selectedFilter == AppFilter.BLOCKED,
              onClick = { onFilterSelected(AppFilter.BLOCKED) },
              testTag = "filter_blocked",
              modifier = Modifier.weight(1f),
            )
            FilterTabChip(
              label = "${stringResource(R.string.filter_allowed)} (${uiState.allowedCount})",
              selected = uiState.selectedFilter == AppFilter.ALLOWED,
              onClick = { onFilterSelected(AppFilter.ALLOWED) },
              testTag = "filter_allowed",
              modifier = Modifier.weight(1f),
            )
          }

          if (uiState.isSelectionMode) {
            Surface(
              color = BrandSoftBlue,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.25f)),
              modifier = Modifier.fillMaxWidth().testTag("multiselect_toolbar"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = stringResource(R.string.apps_selected_count, uiState.selectedPackages.size),
                  style = MaterialTheme.typography.labelLarge,
                  color = BrandPrimaryDark,
                )
                Row {
                  TextButton(
                    onClick = onSelectAllVisible,
                    enabled = uiState.visibleApps.isNotEmpty(),
                    modifier = Modifier.testTag("select_all_visible_button"),
                  ) {
                    Text(
                      text = stringResource(R.string.action_select_visible),
                      color = BrandPrimaryDark,
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                  TextButton(
                    onClick = onClearSelection,
                    enabled = uiState.selectedPackages.isNotEmpty(),
                    modifier = Modifier.testTag("clear_selection_button"),
                  ) {
                    Text(
                      text = stringResource(R.string.action_clear_selection),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        AppManagementList(
          uiState = uiState,
          loadAppIcon = loadAppIcon,
          onToggleAppBlocked = onToggleAppBlocked,
          onTogglePackageSelected = onTogglePackageSelected,
        )
      }
    }
  }
}

@Composable
private fun AppManagementTopBar(
  blockedCount: Int,
  allowedCount: Int,
  isSelectionMode: Boolean,
  selectedCount: Int,
  onBack: () -> Unit,
  onRefresh: () -> Unit,
  onToggleSelectionMode: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(
      onClick = onBack,
      modifier = Modifier.testTag("back_to_dashboard_button"),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = stringResource(R.string.cd_back),
        tint = MaterialTheme.colorScheme.onSurface,
      )
    }

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text =
          if (isSelectionMode) {
            stringResource(R.string.apps_selected_count, selectedCount)
          } else {
            stringResource(R.string.apps_screen_title)
          },
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
      Text(
        text = stringResource(R.string.apps_screen_subtitle, blockedCount, allowedCount),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }

    if (!isSelectionMode) {
      IconButton(
        onClick = onRefresh,
        modifier = Modifier.testTag("refresh_apps_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = stringResource(R.string.cd_refresh_apps),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    TextButton(
      onClick = onToggleSelectionMode,
      modifier = Modifier.testTag("toggle_multiselect_button"),
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_select_all),
        contentDescription = stringResource(R.string.cd_toggle_multiselect),
        tint = BrandPrimary,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text =
          stringResource(
            if (isSelectionMode) R.string.action_done else R.string.action_select_mode
          ),
        color = BrandPrimary,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
private fun FilterTabChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    modifier = modifier.heightIn(min = 48.dp).testTag(testTag),
    label = {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    colors =
      FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surface,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = BrandPrimary,
        selectedLabelColor = Color.White,
      ),
    border =
      FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = selected,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        selectedBorderColor = BrandPrimary,
      ),
    shape = RoundedCornerShape(12.dp),
  )
}

@Composable
private fun AppManagementList(
  uiState: MainUiState,
  loadAppIcon: suspend (String) -> ImageBitmap?,
  onToggleAppBlocked: (String, Boolean) -> Unit,
  onTogglePackageSelected: (String) -> Unit,
) {
  when {
    uiState.isLoadingApps -> {
      Box(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          CircularProgressIndicator(
            color = BrandPrimary,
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
          uiState.selectedFilter == AppFilter.ALLOWED ->
            R.string.empty_allowed_title to R.string.empty_allowed_body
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
                .background(BrandSoftBlue),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_shield_outline),
              contentDescription = null,
              tint = BrandPrimary,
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
            textAlign = TextAlign.Center,
          )
        }
      }
    }
    else -> {
      Surface(
        modifier =
          Modifier.fillMaxSize()
            .padding(horizontal = 16.dp)
            .windowInsetsPadding(
              if (!uiState.isSelectionMode) WindowInsets.navigationBars else WindowInsets(0, 0, 0, 0)
            ),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("installed_apps_list"),
          contentPadding = PaddingValues(bottom = 24.dp),
        ) {
          items(items = uiState.visibleApps, key = { it.packageName }) { app ->
            val isBlocked = app.packageName in uiState.blockedPackages
            val isSelected = app.packageName in uiState.selectedPackages
            ManagedAppRow(
              app = app,
              isBlocked = isBlocked,
              isSelectionMode = uiState.isSelectionMode,
              isSelected = isSelected,
              loadAppIcon = loadAppIcon,
              onRowClick = {
                if (uiState.isSelectionMode) {
                  onTogglePackageSelected(app.packageName)
                } else {
                  onToggleAppBlocked(app.packageName, !isBlocked)
                }
              },
              onToggleBlocked = { blocked -> onToggleAppBlocked(app.packageName, blocked) },
              onToggleSelected = { onTogglePackageSelected(app.packageName) },
            )
            HorizontalDivider(
              color = MaterialTheme.colorScheme.outlineVariant,
              thickness = 0.6.dp,
              modifier = Modifier.padding(start = 72.dp, end = 16.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ManagedAppRow(
  app: InstalledAppInfo,
  isBlocked: Boolean,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  loadAppIcon: suspend (String) -> ImageBitmap?,
  onRowClick: () -> Unit,
  onToggleBlocked: (Boolean) -> Unit,
  onToggleSelected: () -> Unit,
) {
  val rowBg =
    if (isSelectionMode && isSelected) {
      BrandSoftBlue.copy(alpha = 0.65f)
    } else {
      Color.Transparent
    }

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(rowBg)
        .heightIn(min = 74.dp)
        .clickable(onClick = onRowClick)
        .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
        .testTag("app_row_${app.packageName}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    AppIconView(
      packageName = app.packageName,
      label = app.label,
      loadAppIcon = loadAppIcon,
      size = 44.dp,
    )

    Spacer(modifier = Modifier.width(12.dp))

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
            color = BrandSoftBlue,
            shape = RoundedCornerShape(5.dp),
          ) {
            Text(
              text = stringResource(R.string.badge_game),
              style = MaterialTheme.typography.labelSmall,
              color = BrandPrimaryDark,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(3.dp))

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
        PolicyStatusPill(isBlocked = isBlocked)
      }
    }

    Spacer(modifier = Modifier.width(8.dp))

    if (isSelectionMode) {
      Checkbox(
        checked = isSelected,
        onCheckedChange = { onToggleSelected() },
        modifier = Modifier.testTag("app_checkbox_${app.packageName}"),
        colors =
          CheckboxDefaults.colors(
            checkedColor = BrandPrimary,
            checkmarkColor = Color.White,
          ),
      )
    } else {
      Switch(
        checked = isBlocked,
        onCheckedChange = onToggleBlocked,
        modifier = Modifier.testTag("app_toggle_${app.packageName}"),
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = StatusDanger,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
          ),
      )
    }
  }
}

@Composable
private fun BatchActionBottomBar(
  selectedCount: Int,
  onBlockSelected: () -> Unit,
  onAllowSelected: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    shadowElevation = 8.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("batch_action_bar"),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedButton(
        onClick = onAllowSelected,
        enabled = selectedCount > 0,
        shape = RoundedCornerShape(12.dp),
        border =
          BorderStroke(
            1.dp,
            if (selectedCount > 0) StatusSuccess else MaterialTheme.colorScheme.outlineVariant,
          ),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusSuccess),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("batch_allow_button"),
      ) {
        Text(
          text = stringResource(R.string.action_allow_selected),
          maxLines = 1,
        )
      }
      Button(
        onClick = onBlockSelected,
        enabled = selectedCount > 0,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("batch_block_button"),
      ) {
        Text(
          text = stringResource(R.string.action_block_selected),
          maxLines = 1,
        )
      }
    }
  }
}
