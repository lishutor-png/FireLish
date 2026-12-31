package com.example

import com.example.firewall.FilterAction
import com.example.firewall.IpProtocols
import com.example.firewall.PacketFilterPolicy
import com.example.firewall.ParsedPacket
import com.example.firewall.TcpFlags
import com.example.model.FirewallMode
import org.junit.Assert.assertEquals
import org.junit.Test

class PacketFilterPolicyTest {

  private val clientIp = byteArrayOf(10, 215.toByte(), 173.toByte(), 1)
  private val remoteIp = byteArrayOf(8, 8, 8, 8)
  private val blockedUid = 10200
  private val allowedUid = 10300
  private val blockedSet = setOf(blockedUid)

  private val sampleTcp =
    ParsedPacket.Ipv4Tcp(
      srcIp = clientIp,
      dstIp = remoteIp,
      srcPort = 51000,
      dstPort = 443,
      seqNumber = 1L,
      ackNumber = 0L,
      flags = TcpFlags.SYN,
      windowSize = 65535,
      payloadOffset = 40,
      payloadLength = 0,
      mss = 1400,
      rawLength = 40,
    )

  private val sampleDns =
    ParsedPacket.Ipv4Udp(
      srcIp = clientIp,
      dstIp = remoteIp,
      srcPort = 52000,
      dstPort = 53,
      payloadOffset = 28,
      payloadLength = 32,
      rawLength = 60,
    )

  private val sampleIpv6 =
    ParsedPacket.Ipv6(
      protocol = IpProtocols.UDP,
      srcIp = ByteArray(16),
      dstIp = ByteArray(16),
      srcPort = 52000,
      dstPort = 53,
      rawLength = 80,
    )

  private val sampleIcmp =
    ParsedPacket.Ipv4Other(
      protocol = IpProtocols.ICMP,
      srcIp = clientIp,
      dstIp = remoteIp,
      rawLength = 64,
    )

  @Test
  fun `selected blocked app TCP and DNS packets are dropped in Full TUN Mode`() {
    assertEquals(
      FilterAction.DROP_BLOCKED_UID,
      PacketFilterPolicy.decide(sampleTcp, FirewallMode.FULL_TUN_FORWARDING, blockedSet, blockedUid),
    )
    assertEquals(
      FilterAction.DROP_BLOCKED_UID,
      PacketFilterPolicy.decide(sampleDns, FirewallMode.FULL_TUN_FORWARDING, blockedSet, blockedUid),
    )
  }

  @Test
  fun `other allowed app TCP and DNS packets are forwarded in Full TUN Mode`() {
    assertEquals(
      FilterAction.ALLOW_FORWARD,
      PacketFilterPolicy.decide(sampleTcp, FirewallMode.FULL_TUN_FORWARDING, blockedSet, allowedUid),
    )
    assertEquals(
      FilterAction.ALLOW_FORWARD,
      PacketFilterPolicy.decide(sampleDns, FirewallMode.FULL_TUN_FORWARDING, blockedSet, allowedUid),
    )
  }

  @Test
  fun `IPv6 packets are dropped in Full TUN Mode to prevent leaks`() {
    assertEquals(
      FilterAction.DROP_IPV6_GUARD,
      PacketFilterPolicy.decide(sampleIpv6, FirewallMode.FULL_TUN_FORWARDING, blockedSet, allowedUid),
    )
  }

  @Test
  fun `unsupported IPv4 protocols are dropped safely in Full TUN Mode`() {
    assertEquals(
      FilterAction.DROP_UNSUPPORTED_PROTOCOL,
      PacketFilterPolicy.decide(sampleIcmp, FirewallMode.FULL_TUN_FORWARDING, blockedSet, allowedUid),
    )
  }

  @Test
  fun `Isolated Block Mode drops all packets routed into TUN`() {
    assertEquals(
      FilterAction.DROP_ISOLATED_MODE,
      PacketFilterPolicy.decide(sampleTcp, FirewallMode.ISOLATED_BLOCK, blockedSet, null),
    )
    assertEquals(
      FilterAction.DROP_ISOLATED_MODE,
      PacketFilterPolicy.decide(sampleDns, FirewallMode.ISOLATED_BLOCK, blockedSet, null),
    )
    assertEquals(
      FilterAction.DROP_ISOLATED_MODE,
      PacketFilterPolicy.decide(sampleIpv6, FirewallMode.ISOLATED_BLOCK, blockedSet, null),
    )
  }
}
