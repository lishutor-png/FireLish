package com.example.model

enum class FirewallMode(val key: String) {
  ISOLATED_BLOCK("isolated_block"),
  FULL_TUN_FORWARDING("full_tun_forwarding");

  companion object {
    fun fromKey(key: String?): FirewallMode =
      entries.firstOrNull { it.key == key } ?: ISOLATED_BLOCK
  }
}

enum class AppFilter {
  ALL,
  GAMES,
  BLOCKED,
  ALLOWED,
}

data class InstalledAppInfo(
  val packageName: String,
  val label: String,
  val uid: Int,
  val isGame: Boolean,
)

data class FirewallDiagnostics(
  val tunOpen: Boolean = false,
  val mode: FirewallMode = FirewallMode.ISOLATED_BLOCK,
  val blockedPackageCount: Int = 0,
  val blockedUidCount: Int = 0,
  val droppedPackets: Long = 0L,
  val droppedDnsPackets: Long = 0L,
  val droppedIpv6Packets: Long = 0L,
  val forwardedPackets: Long = 0L,
  val activeTcpSessions: Int = 0,
  val activeUdpSessions: Int = 0,
  val lastError: String? = null,
)

sealed interface FirewallState {
  data object Off : FirewallState

  data object Starting : FirewallState

  data class Idle(val mode: FirewallMode) : FirewallState

  data class Active(
    val mode: FirewallMode,
    val blockedCount: Int,
  ) : FirewallState

  data object PermissionRequired : FirewallState

  data object Revoked : FirewallState

  data class Error(val message: String) : FirewallState
}
