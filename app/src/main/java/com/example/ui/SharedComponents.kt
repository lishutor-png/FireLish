package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusDangerContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer

@Composable
fun AppIconView(
  packageName: String,
  label: String,
  loadAppIcon: suspend (String) -> ImageBitmap?,
  size: Dp = 42.dp,
) {
  var iconBitmap by remember(packageName) { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(packageName) {
    iconBitmap = loadAppIcon(packageName)
  }

  val bmp = iconBitmap
  if (bmp != null) {
    Image(
      bitmap = bmp,
      contentDescription = stringResource(R.string.cd_app_icon, label),
      modifier = Modifier.size(size).clip(RoundedCornerShape(12.dp)),
    )
  } else {
    Box(
      modifier =
        Modifier.size(size)
          .clip(RoundedCornerShape(12.dp))
          .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label.take(1).uppercase(),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
fun PolicyStatusPill(isBlocked: Boolean) {
  val bg = if (isBlocked) StatusDangerContainer else StatusSuccessContainer
  val fg = if (isBlocked) StatusDanger else StatusSuccess
  val text = stringResource(if (isBlocked) R.string.label_blocked else R.string.label_allowed)

  Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = fg,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
    )
  }
}

@Composable
fun RecoveryBanner(
  title: String,
  body: String,
  actionLabel: String,
  onAction: () -> Unit,
  onDismiss: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth().testTag("recovery_banner"),
    shape = RoundedCornerShape(16.dp),
    color = StatusWarningContainer,
    border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.30f)),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Rounded.Warning,
        contentDescription = null,
        tint = StatusWarning,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = StatusWarning,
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
        Text(text = actionLabel, color = StatusWarning, fontWeight = FontWeight.Bold)
      }
      if (onDismiss != null) {
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("recovery_dismiss_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.action_dismiss),
            tint = StatusWarning,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}
