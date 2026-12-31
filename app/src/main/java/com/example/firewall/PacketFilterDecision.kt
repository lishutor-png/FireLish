package com.example.firewall

import com.example.model.FirewallMode

enum class FilterAction {
  ALLOW_FORWARD,
  DROP_ISOLATED_MODE,
  DROP_BLOCKED_UID,
  DROP_IPV6_GUARD,
  DROP_UNSUPPORTED_PROTOCOL,
}

/**
 * Pure filtering decision engine decoupled from Android VpnService so all
 * policy rules (blocked UIDs, DNS blocking, IPv6 leak guard, mode handling)
 * are deterministically verifiable via unit tests.
 */
object PacketFilterPolicy {

  fun decide(
    packet: ParsedPacket,
    mode: FirewallMode,
    blockedUids: Set<Int>,
    ownerUid: Int?,
  ): FilterAction {
    if (mode == FirewallMode.ISOLATED_BLOCK) {
      // Only packets from Builder.addAllowedApplication(blockedPkg) enter the TUN in this mode.
      return FilterAction.DROP_ISOLATED_MODE
    }

    // Full TUN Forwarding Mode:
    // 1. Always drop IPv6 packets entering the TUN because the userspace forwarder is IPv4-only.
    //    Since route ::/0 is installed, dropping prevents any accidental IPv6 leak.
    if (packet is ParsedPacket.Ipv6) {
      return FilterAction.DROP_IPV6_GUARD
    }

    // 2. Enforce UID-based filtering for TCP, UDP, and DNS packets.
    if (ownerUid != null && ownerUid >= 0 && ownerUid in blockedUids) {
      return FilterAction.DROP_BLOCKED_UID
    }

    // 3. Only TCP and UDP (including DNS over UDP/TCP) are forwarded.
    return when (packet) {
      is ParsedPacket.Ipv4Tcp,
      is ParsedPacket.Ipv4Udp -> FilterAction.ALLOW_FORWARD
      is ParsedPacket.Ipv4Other -> FilterAction.DROP_UNSUPPORTED_PROTOCOL
    }
  }
}
