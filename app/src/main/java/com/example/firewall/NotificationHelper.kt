package com.example.firewall

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
  const val CHANNEL_STATUS_ID = "firelish_status"
  const val CHANNEL_RECOVERY_ID = "firelish_recovery"
  const val NOTIFICATION_ACTIVE_ID = 1001
  const val NOTIFICATION_RECOVERY_ID = 1002
  const val NOTIFICATION_REVOKED_ID = 1003

  fun ensureChannels(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val statusChannel =
      NotificationChannel(
          CHANNEL_STATUS_ID,
          context.getString(R.string.notif_channel_status),
          NotificationManager.IMPORTANCE_LOW,
        )
        .apply {
          description = context.getString(R.string.notif_channel_status_desc)
          setShowBadge(false)
          enableVibration(false)
          setSound(null, null)
        }
    val recoveryChannel =
      NotificationChannel(
          CHANNEL_RECOVERY_ID,
          context.getString(R.string.notif_channel_recovery),
          NotificationManager.IMPORTANCE_DEFAULT,
        )
        .apply {
          description = context.getString(R.string.notif_channel_recovery_desc)
        }
    manager.createNotificationChannel(statusChannel)
    manager.createNotificationChannel(recoveryChannel)
  }

  fun buildActiveNotification(context: Context, blockedCount: Int): Notification {
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopIntent =
      PendingIntent.getService(
        context,
        1,
        Intent(context, FireLishVpnService::class.java).apply {
          action = FireLishVpnService.ACTION_STOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val text =
      when (blockedCount) {
        0 -> context.getString(R.string.notif_active_text_none)
        1 -> context.getString(R.string.notif_active_text_one)
        else -> context.getString(R.string.notif_active_text_count, blockedCount)
      }

    return NotificationCompat.Builder(context, CHANNEL_STATUS_ID)
      .setSmallIcon(R.drawable.ic_shield_brand)
      .setContentTitle(context.getString(R.string.notif_active_title))
      .setContentText(text)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setContentIntent(openIntent)
      .addAction(0, context.getString(R.string.notif_action_stop), stopIntent)
      .build()
  }

  fun showBootRecoveryNotification(context: Context) {
    if (!canPostNotifications(context)) return
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        2,
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_RECOVERY_ID)
        .setSmallIcon(R.drawable.ic_shield_brand)
        .setContentTitle(context.getString(R.string.notif_recovery_title))
        .setContentText(context.getString(R.string.notif_recovery_text))
        .setAutoCancel(true)
        .setContentIntent(openIntent)
        .build()
    runCatching {
      NotificationManagerCompat.from(context).notify(NOTIFICATION_RECOVERY_ID, notification)
    }
  }

  fun showRevokedNotification(context: Context) {
    if (!canPostNotifications(context)) return
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        3,
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_RECOVERY_ID)
        .setSmallIcon(R.drawable.ic_shield_brand)
        .setContentTitle(context.getString(R.string.notif_revoked_title))
        .setContentText(context.getString(R.string.notif_revoked_text))
        .setAutoCancel(true)
        .setContentIntent(openIntent)
        .build()
    runCatching {
      NotificationManagerCompat.from(context).notify(NOTIFICATION_REVOKED_ID, notification)
    }
  }

  fun cancelRecoveryNotifications(context: Context) {
    val nm = NotificationManagerCompat.from(context)
    nm.cancel(NOTIFICATION_RECOVERY_ID)
    nm.cancel(NOTIFICATION_REVOKED_ID)
  }

  fun canPostNotifications(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}
