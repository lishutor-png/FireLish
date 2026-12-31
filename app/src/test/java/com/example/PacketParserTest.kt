package com.example

import com.example.firewall.IpProtocols
import com.example.firewall.PacketParser
import com.example.firewall.ParsedPacket
import com.example.firewall.ProcNetUidParser
import com.example.firewall.TcpFlags
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketParserTest {

  private val clientIp = byteArrayOf(10, 215.toByte(), 173.toByte(), 1)
  private val dnsIp = byteArrayOf(8, 8, 8, 8)
  private val serverIp = byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34)

  @Test
  fun `build and parse IPv4 UDP DNS packet with valid checksums`() {
    val dnsPayload = byteArrayOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
    val raw =
      PacketParser.buildIpv4UdpPacket(
        srcIp = clientIp,
        srcPort = 54321,
        dstIp = dnsIp,
        dstPort = 53,
        payload = dnsPayload,
      )

    // RFC 1071 verification: checksum over header including checksum field must equal 0
    assertEquals(0, PacketParser.computeChecksum(raw, 0, PacketParser.IPV4_HEADER_SIZE))

    val parsed = PacketParser.parse(raw, raw.size)
    assertTrue(parsed is ParsedPacket.Ipv4Udp)
    val udp = parsed as ParsedPacket.Ipv4Udp
    assertArrayEquals(clientIp, udp.srcIp)
    assertArrayEquals(dnsIp, udp.dstIp)
    assertEquals(54321, udp.srcPort)
    assertEquals(53, udp.dstPort)
    assertTrue(udp.isDns)
    assertEquals(dnsPayload.size, udp.payloadLength)
    assertArrayEquals(
      dnsPayload,
      raw.copyOfRange(udp.payloadOffset, udp.payloadOffset + udp.payloadLength),
    )
  }

  @Test
  fun `build and parse IPv4 TCP SYN-ACK packet with MSS option and valid checksums`() {
    val raw =
      PacketParser.buildIpv4TcpPacket(
        srcIp = serverIp,
        srcPort = 443,
        dstIp = clientIp,
        dstPort = 50123,
        seqNumber = 1000L,
        ackNumber = 2001L,
        flags = TcpFlags.SYN or TcpFlags.ACK,
        windowSize = 32768,
        mssOption = 1360,
      )

    assertEquals(0, PacketParser.computeChecksum(raw, 0, PacketParser.IPV4_HEADER_SIZE))
    val tcpChecksumVerify =
      PacketParser.computeTransportChecksum(
        srcIp = serverIp,
        dstIp = clientIp,
        protocol = IpProtocols.TCP,
        segment = raw,
        segmentOffset = PacketParser.IPV4_HEADER_SIZE,
        segmentLength = raw.size - PacketParser.IPV4_HEADER_SIZE,
      )
    assertEquals(0, tcpChecksumVerify)

    val parsed = PacketParser.parse(raw, raw.size) as? ParsedPacket.Ipv4Tcp
    assertNotNull(parsed)
    parsed!!
    assertEquals(443, parsed.srcPort)
    assertEquals(50123, parsed.dstPort)
    assertEquals(1000L, parsed.seqNumber)
    assertEquals(2001L, parsed.ackNumber)
    assertTrue(parsed.isSyn)
    assertTrue(parsed.isAck)
    assertEquals(1360, parsed.mss)
    assertEquals(0, parsed.payloadLength)
  }

  @Test
  fun `parse IPv6 UDP DNS packet detects version and DNS ports`() {
    val raw = ByteArray(48)
    raw[0] = 0x60.toByte() // Version 6
    PacketParser.writeUInt16(raw, 4, 8) // Payload length
    raw[6] = IpProtocols.UDP.toByte() // Next header = UDP
    raw[7] = 64.toByte() // Hop limit
    raw[23] = 1.toByte() // ::1
    raw[39] = 2.toByte() // ::2
    PacketParser.writeUInt16(raw, 40, 49152) // src port
    PacketParser.writeUInt16(raw, 42, 53) // dst port DNS

    val parsed = PacketParser.parse(raw, raw.size) as? ParsedPacket.Ipv6
    assertNotNull(parsed)
    parsed!!
    assertEquals(6, parsed.ipVersion)
    assertEquals(IpProtocols.UDP, parsed.protocol)
    assertEquals(49152, parsed.srcPort)
    assertEquals(53, parsed.dstPort)
    assertTrue(parsed.isDns)
  }

  @Test
  fun `truncated or malformed buffers return null safely`() {
    assertNull(PacketParser.parse(ByteArray(0), 0))
    assertNull(PacketParser.parse(byteArrayOf(0x45, 0x00, 0x00), 3))
    assertNull(PacketParser.parse(ByteArray(20).apply { this[0] = 0x60.toByte() }, 20))
    assertNull(PacketParser.parse(byteArrayOf(0x30, 0x00), 2))
  }

  @Test
  fun `ProcNetUidParser resolves exact TCP match and unconnected UDP fallback`() {
    val lines =
      sequenceOf(
        "  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode",
        "   0: 01ADD70A:D431 22D8B85D:01BB 01 00000000:00000000 00:00000000 00000000 10142        0 12345",
        "   1: 01ADD70A:C350 00000000:0000 07 00000000:00000000 00:00000000 00000000 10199        0 54321",
      )

    // 10.215.173.1 -> 01ADD70A (little-endian), 93.184.216.34 -> 22D8B85D, port 54321 -> D431, 443 -> 01BB
    val tcpUid = ProcNetUidParser.findUidInLines(lines, clientIp, 54321, serverIp, 443)
    assertEquals(10142, tcpUid)

    // Unconnected UDP socket on port 50000 -> C350
    val udpUid = ProcNetUidParser.findUidInLines(lines, clientIp, 50000, dnsIp, 53)
    assertEquals(10199, udpUid)
  }
}
