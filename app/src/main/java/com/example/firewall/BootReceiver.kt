package com.example.firewall

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.example.data.FirewallPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restores FireLish after device restart or app update when user enabled both
 * the firewall and auto-start, and Android permits background VPN start.
 * Never retries in a loop; falls back to a one-tap manual recovery notification.
 */
class BootReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
      return
    }

    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val repo = FirewallPreferencesRepository(context.applicationContext)
        val prefs = repo.preferencesFlow.first()
        if (!prefs.firewallEnabled || !prefs.autoStartEnabled) {
          return@launch
        }

        // Only attempt silent restart if VPN consent was already granted
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
          repo.setBootRecoveryNeeded(true)
          NotificationHelper.showBootRecoveryNotification(context)
          return@launch
        }

        val startIntent =
          Intent(context, FireLishVpnService::class.java).apply {
            this.action = FireLishVpnService.ACTION_START
          }
        val started =
          runCatching {
              ContextCompat.startForegroundService(context, startIntent)
              true
            }
            .getOrDefault(false)

        if (!started) {
          repo.setBootRecoveryNeeded(true)
          NotificationHelper.showBootRecoveryNotification(context)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
