package com.example.firewall

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

object IpProtocols {
  const val ICMP = 1
  const val TCP = 6
  const val UDP = 17
  const val ICMPV6 = 58
}

object TcpFlags {
  const val FIN = 0x01
  const val SYN = 0x02
  const val RST = 0x04
  const val PSH = 0x08
  const val ACK = 0x10
  const val URG = 0x20
}

sealed interface ParsedPacket {
  val ipVersion: Int
  val protocol: Int
  val srcIp: ByteArray
  val dstIp: ByteArray
  val rawLength: Int

  data class Ipv4Tcp(
    override val srcIp: ByteArray,
    override val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val seqNumber: Long,
    val ackNumber: Long,
    val flags: Int,
    val windowSize: Int,
    val payloadOffset: Int,
    val payloadLength: Int,
    val mss: Int?,
    override val rawLength: Int,
  ) : ParsedPacket {
    override val ipVersion: Int = 4
    override val protocol: Int = IpProtocols.TCP

    val isSyn: Boolean get() = (flags and TcpFlags.SYN) != 0
    val isAck: Boolean get() = (flags and TcpFlags.ACK) != 0
    val isFin: Boolean get() = (flags and TcpFlags.FIN) != 0
    val isRst: Boolean get() = (flags and TcpFlags.RST) != 0
  }

  data class Ipv4Udp(
    override val srcIp: ByteArray,
    override val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val payloadOffset: Int,
    val payloadLength: Int,
    override val rawLength: Int,
  ) : ParsedPacket {
    override val ipVersion: Int = 4
    override val protocol: Int = IpProtocols.UDP

    val isDns: Boolean get() = dstPort == 53 || srcPort == 53
  }

  data class Ipv4Other(
    override val protocol: Int,
    override val srcIp: ByteArray,
    override val dstIp: ByteArray,
    override val rawLength: Int,
  ) : ParsedPacket {
    override val ipVersion: Int = 4
  }

  data class Ipv6(
    override val protocol: Int,
    override val srcIp: ByteArray,
    override val dstIp: ByteArray,
    val srcPort: Int?,
    val dstPort: Int?,
    override val rawLength: Int,
  ) : ParsedPacket {
    override val ipVersion: Int = 6

    val isDns: Boolean get() = protocol == IpProtocols.UDP && (dstPort == 53 || srcPort == 53)
  }
}

/**
 * Pure Kotlin IPv4/IPv6/TCP/UDP parser and packet builder with RFC 1071 checksum support.
 * Zero Android dependencies so it can be thoroughly tested on the JVM.
 */
object PacketParser {

  const val IPV4_HEADER_SIZE = 20
  const val IPV6_HEADER_SIZE = 40
  const val TCP_HEADER_SIZE = 20
  const val UDP_HEADER_SIZE = 8
  const val DEFAULT_MSS = 1360

  fun parse(buffer: ByteArray, length: Int): ParsedPacket? {
    if (length < 1 || length > buffer.size) return null
    val version = (buffer[0].toInt() ushr 4) and 0x0F
    return when (version) {
      4 -> parseIpv4(buffer, length)
      6 -> parseIpv6(buffer, length)
      else -> null
    }
  }

  private fun parseIpv4(buffer: ByteArray, length: Int): ParsedPacket? {
    if (length < IPV4_HEADER_SIZE) return null
    val ihlBytes = (buffer[0].toInt() and 0x0F) * 4
    if (ihlBytes < IPV4_HEADER_SIZE || length < ihlBytes) return null

    val totalLength = readUInt16(buffer, 2)
    val effectiveLength = if (totalLength in ihlBytes..length) totalLength else length
    val protocol = buffer[9].toInt() and 0xFF
    val srcIp = buffer.copyOfRange(12, 16)
    val dstIp = buffer.copyOfRange(16, 20)

    // Drop fragmented IPv4 packets safely (fragment offset > 0 or MF bit handled as Other)
    val flagsFrag = readUInt16(buffer, 6)
    val fragOffset = flagsFrag and 0x1FFF
    if (fragOffset != 0) {
      return ParsedPacket.Ipv4Other(protocol, srcIp, dstIp, effectiveLength)
    }

    return when (protocol) {
      IpProtocols.TCP -> parseIpv4Tcp(buffer, ihlBytes, effectiveLength, srcIp, dstIp)
      IpProtocols.UDP -> parseIpv4Udp(buffer, ihlBytes, effectiveLength, srcIp, dstIp)
      else -> ParsedPacket.Ipv4Other(protocol, srcIp, dstIp, effectiveLength)
    }
  }

  private fun parseIpv4Tcp(
    buffer: ByteArray,
    ipHeaderLen: Int,
    totalLen: Int,
    srcIp: ByteArray,
    dstIp: ByteArray,
  ): ParsedPacket.Ipv4Tcp? {
    if (totalLen < ipHeaderLen + TCP_HEADER_SIZE) return null
    val srcPort = readUInt16(buffer, ipHeaderLen)
    val dstPort = readUInt16(buffer, ipHeaderLen + 2)
    val seq = readUInt32(buffer, ipHeaderLen + 4)
    val ack = readUInt32(buffer, ipHeaderLen + 8)
    val dataOffsetBytes = ((buffer[ipHeaderLen + 12].toInt() ushr 4) and 0x0F) * 4
    if (dataOffsetBytes < TCP_HEADER_SIZE || ipHeaderLen + dataOffsetBytes > totalLen) return null

    val flags = buffer[ipHeaderLen + 13].toInt() and 0xFF
    val window = readUInt16(buffer, ipHeaderLen + 14)
    val payloadOffset = ipHeaderLen + dataOffsetBytes
    val payloadLength = totalLen - payloadOffset

    val mss =
      if (dataOffsetBytes > TCP_HEADER_SIZE) {
        parseTcpMssOption(buffer, ipHeaderLen + TCP_HEADER_SIZE, dataOffsetBytes - TCP_HEADER_SIZE)
      } else {
        null
      }

    return ParsedPacket.Ipv4Tcp(
      srcIp = srcIp,
      dstIp = dstIp,
      srcPort = srcPort,
      dstPort = dstPort,
      seqNumber = seq,
      ackNumber = ack,
      flags = flags,
      windowSize = window,
      payloadOffset = payloadOffset,
      payloadLength = payloadLength,
      mss = mss,
      rawLength = totalLen,
    )
  }

  private fun parseTcpMssOption(buffer: ByteArray, start: Int, optionsLen: Int): Int? {
    var i = start
    val end = start + optionsLen
    while (i < end) {
      val kind = buffer[i].toInt() and 0xFF
      if (kind == 0) break // EOL
      if (kind == 1) {
        i++
        continue // NOP
      }
      if (i + 1 >= end) break
      val len = buffer[i + 1].toInt() and 0xFF
      if (len < 2 || i + len > end) break
      if (kind == 2 && len == 4) {
        return readUInt16(buffer, i + 2)
      }
      i += len
    }
    return null
  }

  private fun parseIpv4Udp(
    buffer: ByteArray,
    ipHeaderLen: Int,
    totalLen: Int,
    srcIp: ByteArray,
    dstIp: ByteArray,
  ): ParsedPacket.Ipv4Udp? {
    if (totalLen < ipHeaderLen + UDP_HEADER_SIZE) return null
    val srcPort = readUInt16(buffer, ipHeaderLen)
    val dstPort = readUInt16(buffer, ipHeaderLen + 2)
    val udpLength = readUInt16(buffer, ipHeaderLen + 4)
    val payloadOffset = ipHeaderLen + UDP_HEADER_SIZE
    val maxPayload = totalLen - payloadOffset
    val payloadLength =
      if (udpLength >= UDP_HEADER_SIZE) {
        (udpLength - UDP_HEADER_SIZE).coerceAtMost(maxPayload)
      } else {
        maxPayload
      }
    return ParsedPacket.Ipv4Udp(
      srcIp = srcIp,
      dstIp = dstIp,
      srcPort = srcPort,
      dstPort = dstPort,
      payloadOffset = payloadOffset,
      payloadLength = payloadLength.coerceAtLeast(0),
      rawLength = totalLen,
    )
  }

  private fun parseIpv6(buffer: ByteArray, length: Int): ParsedPacket.Ipv6? {
    if (length < IPV6_HEADER_SIZE) return null
    val nextHeader = buffer[6].toInt() and 0xFF
    val srcIp = buffer.copyOfRange(8, 24)
    val dstIp = buffer.copyOfRange(24, 40)
    var srcPort: Int? = null
    var dstPort: Int? = null
    if (
      (nextHeader == IpProtocols.TCP || nextHeader == IpProtocols.UDP) &&
        length >= IPV6_HEADER_SIZE + 4
    ) {
      srcPort = readUInt16(buffer, IPV6_HEADER_SIZE)
      dstPort = readUInt16(buffer, IPV6_HEADER_SIZE + 2)
    }
    return ParsedPacket.Ipv6(
      protocol = nextHeader,
      srcIp = srcIp,
      dstIp = dstIp,
      srcPort = srcPort,
      dstPort = dstPort,
      rawLength = length,
    )
  }

  fun buildIpv4UdpPacket(
    srcIp: ByteArray,
    srcPort: Int,
    dstIp: ByteArray,
    dstPort: Int,
    payload: ByteArray,
    payloadLength: Int = payload.size,
  ): ByteArray {
    val udpLen = UDP_HEADER_SIZE + payloadLength
    val totalLen = IPV4_HEADER_SIZE + udpLen
    val packet = ByteArray(totalLen)

    // IPv4 header
    packet[0] = 0x45.toByte() // Version 4, IHL 5 (20 bytes)
    packet[1] = 0x00
    writeUInt16(packet, 2, totalLen)
    writeUInt16(packet, 4, 0) // Identification
    writeUInt16(packet, 6, 0x4000) // Don't fragment
    packet[8] = 64.toByte() // TTL
    packet[9] = IpProtocols.UDP.toByte()
    writeUInt16(packet, 10, 0) // Checksum placeholder
    System.arraycopy(srcIp, 0, packet, 12, 4)
    System.arraycopy(dstIp, 0, packet, 16, 4)
    writeUInt16(packet, 10, computeChecksum(packet, 0, IPV4_HEADER_SIZE))

    // UDP header
    writeUInt16(packet, IPV4_HEADER_SIZE, srcPort)
    writeUInt16(packet, IPV4_HEADER_SIZE + 2, dstPort)
    writeUInt16(packet, IPV4_HEADER_SIZE + 4, udpLen)
    writeUInt16(packet, IPV4_HEADER_SIZE + 6, 0) // Checksum placeholder

    if (payloadLength > 0) {
      System.arraycopy(payload, 0, packet, IPV4_HEADER_SIZE + UDP_HEADER_SIZE, payloadLength)
    }

    val udpChecksum =
      computeTransportChecksum(
        srcIp = srcIp,
        dstIp = dstIp,
        protocol = IpProtocols.UDP,
        segment = packet,
        segmentOffset = IPV4_HEADER_SIZE,
        segmentLength = udpLen,
      )
    // RFC 768: 0x0000 checksum in UDP means "no checksum"; use 0xFFFF instead
    writeUInt16(packet, IPV4_HEADER_SIZE + 6, if (udpChecksum == 0) 0xFFFF else udpChecksum)
    return packet
  }

  fun buildIpv4TcpPacket(
    srcIp: ByteArray,
    srcPort: Int,
    dstIp: ByteArray,
    dstPort: Int,
    seqNumber: Long,
    ackNumber: Long,
    flags: Int,
    windowSize: Int = 65535,
    payload: ByteArray = EMPTY_BYTES,
    payloadOffset: Int = 0,
    payloadLength: Int = payload.size,
    mssOption: Int? = null,
  ): ByteArray {
    val tcpHeaderLen = if (mssOption != null) TCP_HEADER_SIZE + 4 else TCP_HEADER_SIZE
    val tcpLen = tcpHeaderLen + payloadLength
    val totalLen = IPV4_HEADER_SIZE + tcpLen
    val packet = ByteArray(totalLen)

    // IPv4 header
    packet[0] = 0x45.toByte()
    packet[1] = 0x00
    writeUInt16(packet, 2, totalLen)
    writeUInt16(packet, 4, 0)
    writeUInt16(packet, 6, 0x4000) // DF
    packet[8] = 64.toByte() // TTL
    packet[9] = IpProtocols.TCP.toByte()
    writeUInt16(packet, 10, 0)
    System.arraycopy(srcIp, 0, packet, 12, 4)
    System.arraycopy(dstIp, 0, packet, 16, 4)
    writeUInt16(packet, 10, computeChecksum(packet, 0, IPV4_HEADER_SIZE))

    // TCP header
    val t = IPV4_HEADER_SIZE
    writeUInt16(packet, t, srcPort)
    writeUInt16(packet, t + 2, dstPort)
    writeUInt32(packet, t + 4, seqNumber)
    writeUInt32(packet, t + 8, ackNumber)
    packet[t + 12] = ((tcpHeaderLen / 4) shl 4).toByte()
    packet[t + 13] = (flags and 0xFF).toByte()
    writeUInt16(packet, t + 14, windowSize.coerceIn(0, 65535))
    writeUInt16(packet, t + 16, 0) // Checksum placeholder
    writeUInt16(packet, t + 18, 0) // Urgent pointer

    if (mssOption != null) {
      packet[t + 20] = 2 // MSS kind
      packet[t + 21] = 4 // MSS length
      writeUInt16(packet, t + 22, mssOption.coerceIn(536, DEFAULT_MSS))
    }

    if (payloadLength > 0) {
      System.arraycopy(payload, payloadOffset, packet, t + tcpHeaderLen, payloadLength)
    }

    val tcpChecksum =
      computeTransportChecksum(
        srcIp = srcIp,
        dstIp = dstIp,
        protocol = IpProtocols.TCP,
        segment = packet,
        segmentOffset = t,
        segmentLength = tcpLen,
      )
    writeUInt16(packet, t + 16, tcpChecksum)
    return packet
  }

  /** RFC 1071 one's complement checksum over a byte range. */
  fun computeChecksum(data: ByteArray, offset: Int, length: Int): Int {
    var sum = 0L
    var i = offset
    val end = offset + length
    while (i + 1 < end) {
      sum += ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
      i += 2
    }
    if (i < end) {
      sum += (data[i].toInt() and 0xFF) shl 8
    }
    while ((sum ushr 16) != 0L) {
      sum = (sum and 0xFFFFL) + (sum ushr 16)
    }
    return sum.inv().toInt() and 0xFFFF
  }

  /** TCP/UDP checksum including the IPv4 pseudo-header. */
  fun computeTransportChecksum(
    srcIp: ByteArray,
    dstIp: ByteArray,
    protocol: Int,
    segment: ByteArray,
    segmentOffset: Int,
    segmentLength: Int,
  ): Int {
    var sum = 0L
    // Pseudo-header: src IP (4), dst IP (4), zero + protocol (2), segment length (2)
    sum += ((srcIp[0].toInt() and 0xFF) shl 8) or (srcIp[1].toInt() and 0xFF)
    sum += ((srcIp[2].toInt() and 0xFF) shl 8) or (srcIp[3].toInt() and 0xFF)
    sum += ((dstIp[0].toInt() and 0xFF) shl 8) or (dstIp[1].toInt() and 0xFF)
    sum += ((dstIp[2].toInt() and 0xFF) shl 8) or (dstIp[3].toInt() and 0xFF)
    sum += protocol and 0xFF
    sum += segmentLength and 0xFFFF

    var i = segmentOffset
    val end = segmentOffset + segmentLength
    while (i + 1 < end) {
      sum += ((segment[i].toInt() and 0xFF) shl 8) or (segment[i + 1].toInt() and 0xFF)
      i += 2
    }
    if (i < end) {
      sum += (segment[i].toInt() and 0xFF) shl 8
    }
    while ((sum ushr 16) != 0L) {
      sum = (sum and 0xFFFFL) + (sum ushr 16)
    }
    return sum.inv().toInt() and 0xFFFF
  }

  fun readUInt16(buffer: ByteArray, offset: Int): Int =
    ((buffer[offset].toInt() and 0xFF) shl 8) or (buffer[offset + 1].toInt() and 0xFF)

  fun readUInt32(buffer: ByteArray, offset: Int): Long =
    ((buffer[offset].toLong() and 0xFF) shl 24) or
      ((buffer[offset + 1].toLong() and 0xFF) shl 16) or
      ((buffer[offset + 2].toLong() and 0xFF) shl 8) or
      (buffer[offset + 3].toLong() and 0xFF)

  fun writeUInt16(buffer: ByteArray, offset: Int, value: Int) {
    buffer[offset] = ((value ushr 8) and 0xFF).toByte()
    buffer[offset + 1] = (value and 0xFF).toByte()
  }

  fun writeUInt32(buffer: ByteArray, offset: Int, value: Long) {
    buffer[offset] = ((value ushr 24) and 0xFF).toByte()
    buffer[offset + 1] = ((value ushr 16) and 0xFF).toByte()
    buffer[offset + 2] = ((value ushr 8) and 0xFF).toByte()
    buffer[offset + 3] = (value and 0xFF).toByte()
  }

  fun ipv4ToString(ip: ByteArray): String =
    "${ip[0].toInt() and 0xFF}.${ip[1].toInt() and 0xFF}.${ip[2].toInt() and 0xFF}.${ip[3].toInt() and 0xFF}"

  fun toInetAddress(ip: ByteArray): InetAddress =
    if (ip.size == 4) {
      Inet4Address.getByAddress(ip)
    } else {
      Inet6Address.getByAddress(ip)
    }

  fun ipKey(ip: ByteArray): Int =
    if (ip.size == 4) {
      ((ip[0].toInt() and 0xFF) shl 24) or
        ((ip[1].toInt() and 0xFF) shl 16) or
        ((ip[2].toInt() and 0xFF) shl 8) or
        (ip[3].toInt() and 0xFF)
    } else {
      ip.contentHashCode()
    }

  private val EMPTY_BYTES = ByteArray(0)
}
