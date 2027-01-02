package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FirewallDiagnostics
import com.example.model.FirewallMode
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSoftBlue

@Composable
fun VpnExplanationDialog(
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        painter = painterResource(R.drawable.ic_lock),
        contentDescription = null,
        tint = BrandPrimary,
        modifier = Modifier.size(28.dp),
      )
    },
    title = {
      Text(
        text = stringResource(R.string.vpn_dialog_title),
        style = MaterialTheme.typography.titleMedium,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.vpn_dialog_body),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BulletLine(text = stringResource(R.string.vpn_dialog_point_local))
        BulletLine(text = stringResource(R.string.vpn_dialog_point_privacy))
        BulletLine(text = stringResource(R.string.vpn_dialog_point_limit))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("vpn_dialog_cancel_button"),
      ) {
        Text(text = stringResource(R.string.vpn_dialog_cancel))
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("vpn_dialog_continue_button"),
        colors = ButtonDefaults.buttonColors(containerColor = BrandPrimary),
      ) {
        Text(text = stringResource(R.string.vpn_dialog_continue))
      }
    },
    containerColor = MaterialTheme.colorScheme.surface,
  )
}

@Composable
private fun BulletLine(text: String) {
  Row(verticalAlignment = Alignment.Top) {
    Text(
      text = "•",
      style = MaterialTheme.typography.bodyMedium,
      color = BrandPrimary,
      modifier = Modifier.padding(end = 8.dp),
    )
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirewallSettingsSheet(
  engineMode: FirewallMode,
  autoStartEnabled: Boolean,
  blockedCount: Int,
  diagnostics: FirewallDiagnostics,
  onEngineModeChanged: (FirewallMode) -> Unit,
  onAutoStartChanged: (Boolean) -> Unit,
  onClearAllBlocked: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 20.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.sheet_title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      SectionHeading(stringResource(R.string.section_engine_mode))

      ModeOptionCard(
        title = stringResource(R.string.mode_isolated_title),
        description = stringResource(R.string.mode_isolated_desc),
        selected = engineMode == FirewallMode.ISOLATED_BLOCK,
        onClick = { onEngineModeChanged(FirewallMode.ISOLATED_BLOCK) },
        testTag = "mode_isolated_option",
      )

      ModeOptionCard(
        title = stringResource(R.string.mode_forwarding_title),
        description = stringResource(R.string.mode_forwarding_desc),
        selected = engineMode == FirewallMode.FULL_TUN_FORWARDING,
        onClick = { onEngineModeChanged(FirewallMode.FULL_TUN_FORWARDING) },
        testTag = "mode_forwarding_option",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      SectionHeading(stringResource(R.string.section_startup))

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable { onAutoStartChanged(!autoStartEnabled) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_restart),
          contentDescription = null,
          tint = BrandPrimary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.pref_autostart_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.pref_autostart_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
          checked = autoStartEnabled,
          onCheckedChange = onAutoStartChanged,
          modifier = Modifier.testTag("autostart_switch"),
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = BrandPrimary,
            ),
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      SectionHeading(stringResource(R.string.section_rules))

      OutlinedButton(
        onClick = {
          onClearAllBlocked()
          onDismiss()
        },
        enabled = blockedCount > 0,
        modifier = Modifier.fillMaxWidth().testTag("clear_all_blocked_button"),
        shape = RoundedCornerShape(12.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Delete,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = stringResource(R.string.action_clear_blocked))
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      SectionHeading(stringResource(R.string.section_diagnostics))

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          DiagRow(
            label = stringResource(R.string.diag_tun_state),
            value =
              stringResource(if (diagnostics.tunOpen) R.string.diag_open else R.string.diag_closed),
          )
          DiagRow(
            label = stringResource(R.string.diag_engine),
            value =
              stringResource(
                if (diagnostics.mode == FirewallMode.ISOLATED_BLOCK) {
                  R.string.status_sub_isolated
                } else {
                  R.string.status_sub_forwarding
                }
              ),
          )
          DiagRow(
            label = stringResource(R.string.diag_blocked_uids),
            value = diagnostics.blockedUidCount.toString(),
          )
          DiagRow(
            label = stringResource(R.string.diag_ipv6_dropped),
            value = diagnostics.droppedIpv6Packets.toString(),
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      SectionHeading(stringResource(R.string.section_privacy))

      BulletLine(text = stringResource(R.string.privacy_note_internet))
      BulletLine(text = stringResource(R.string.privacy_note_ipv6))
      BulletLine(text = stringResource(R.string.privacy_note_uid))

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun SectionHeading(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = BrandPrimary,
    fontWeight = FontWeight.Bold,
  )
}

@Composable
private fun ModeOptionCard(
  title: String,
  description: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(testTag),
    shape = RoundedCornerShape(14.dp),
    color = if (selected) BrandSoftBlue else MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        width = 1.dp,
        color = if (selected) BrandPrimary else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.Top,
    ) {
      RadioButton(
        selected = selected,
        onClick = onClick,
        colors = RadioButtonDefaults.colors(selectedColor = BrandPrimary),
      )
      Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun DiagRow(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
