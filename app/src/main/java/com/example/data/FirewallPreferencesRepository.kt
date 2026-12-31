package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FirewallMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.fireLishDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "firelish_preferences")

data class FirewallPreferences(
  val blockedPackages: Set<String> = emptySet(),
  val firewallEnabled: Boolean = false,
  val autoStartEnabled: Boolean = true,
  val engineMode: FirewallMode = FirewallMode.ISOLATED_BLOCK,
  val vpnExplanationAccepted: Boolean = false,
  val bootRecoveryNeeded: Boolean = false,
  val lastRevoked: Boolean = false,
)

/**
 * Lightweight DataStore Preferences repository.
 * No database, no cloud, no personal data, no traffic logs.
 */
class FirewallPreferencesRepository(
  private val dataStore: DataStore<Preferences>,
) {
  constructor(context: Context) : this(context.applicationContext.fireLishDataStore)

  val preferencesFlow: Flow<FirewallPreferences> =
    dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs ->
        FirewallPreferences(
          blockedPackages = prefs[KEY_BLOCKED_PACKAGES] ?: emptySet(),
          firewallEnabled = prefs[KEY_FIREWALL_ENABLED] ?: false,
          autoStartEnabled = prefs[KEY_AUTO_START_ENABLED] ?: true,
          engineMode = FirewallMode.fromKey(prefs[KEY_ENGINE_MODE]),
          vpnExplanationAccepted = prefs[KEY_VPN_EXPLANATION_ACCEPTED] ?: false,
          bootRecoveryNeeded = prefs[KEY_BOOT_RECOVERY_NEEDED] ?: false,
          lastRevoked = prefs[KEY_LAST_REVOKED] ?: false,
        )
      }

  suspend fun setPackageBlocked(packageName: String, blocked: Boolean) {
    dataStore.edit { prefs ->
      val current = (prefs[KEY_BLOCKED_PACKAGES] ?: emptySet()).toMutableSet()
      if (blocked) current.add(packageName) else current.remove(packageName)
      prefs[KEY_BLOCKED_PACKAGES] = current
    }
  }

  suspend fun replaceBlockedPackages(packages: Set<String>) {
    dataStore.edit { prefs -> prefs[KEY_BLOCKED_PACKAGES] = packages }
  }

  suspend fun setFirewallEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_FIREWALL_ENABLED] = enabled }
  }

  suspend fun setAutoStartEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_AUTO_START_ENABLED] = enabled }
  }

  suspend fun setEngineMode(mode: FirewallMode) {
    dataStore.edit { prefs -> prefs[KEY_ENGINE_MODE] = mode.key }
  }

  suspend fun setVpnExplanationAccepted(accepted: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_VPN_EXPLANATION_ACCEPTED] = accepted }
  }

  suspend fun setBootRecoveryNeeded(needed: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_BOOT_RECOVERY_NEEDED] = needed }
  }

  suspend fun setLastRevoked(revoked: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_LAST_REVOKED] = revoked }
  }

  suspend fun clearBootRecoveryAndRevoked() {
    dataStore.edit { prefs ->
      prefs[KEY_BOOT_RECOVERY_NEEDED] = false
      prefs[KEY_LAST_REVOKED] = false
    }
  }

  companion object {
    private val KEY_BLOCKED_PACKAGES = stringSetPreferencesKey("blocked_packages")
    private val KEY_FIREWALL_ENABLED = booleanPreferencesKey("firewall_enabled")
    private val KEY_AUTO_START_ENABLED = booleanPreferencesKey("auto_start_enabled")
    private val KEY_ENGINE_MODE = stringPreferencesKey("engine_mode")
    private val KEY_VPN_EXPLANATION_ACCEPTED = booleanPreferencesKey("vpn_explanation_accepted")
    private val KEY_BOOT_RECOVERY_NEEDED = booleanPreferencesKey("boot_recovery_needed")
    private val KEY_LAST_REVOKED = booleanPreferencesKey("last_revoked")
  }
}
