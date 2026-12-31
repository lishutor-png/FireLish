package com.example.firewall

import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.util.concurrent.ConcurrentHashMap

/**
 * Non-blocking UDP & DNS NAT relay using protected DatagramChannels.
 * Every outbound channel is passed to [protectChannel] before connecting
 * so forwarded traffic bypasses the TUN interface and never loops.
 */
class UdpRelay(
  private val selector: Selector,
  private val protectChannel: (DatagramChannel) -> Boolean,
  private val writeToTun: (ByteArray) -> Unit,
  private val onPacketForwarded: () -> Unit,
) {
  data class SessionKey(
    val srcIp: Int,
    val srcPort: Int,
    val dstIp: Int,
    val dstPort: Int,
  )

  private class UdpSession(
    val key: SessionKey,
    val srcIpBytes: ByteArray,
    val dstIpBytes: ByteArray,
    val channel: DatagramChannel,
    val selectionKey: SelectionKey,
    val isDns: Boolean,
    @Volatile var lastActiveMs: Long = System.currentTimeMillis(),
  )

  private val sessions = ConcurrentHashMap<SessionKey, UdpSession>()
  private val receiveBuffer = ByteBuffer.allocate(MAX_UDP_PAYLOAD)

  val activeSessionCount: Int
    get() = sessions.size

  /** Must be called on the selector thread. */
  fun forward(packet: ParsedPacket.Ipv4Udp, rawBuffer: ByteArray) {
    val key =
      SessionKey(
        srcIp = PacketParser.ipKey(packet.srcIp),
        srcPort = packet.srcPort,
        dstIp = PacketParser.ipKey(packet.dstIp),
        dstPort = packet.dstPort,
      )

    var session = sessions[key]
    if (session == null || !session.channel.isOpen) {
      if (sessions.size >= MAX_SESSIONS) {
        evictOldest()
      }
      session = openSession(key, packet) ?: return
      sessions[key] = session
    }

    val payloadBuf = ByteBuffer.wrap(rawBuffer, packet.payloadOffset, packet.payloadLength)
    try {
      session.channel.write(payloadBuf)
      session.lastActiveMs = System.currentTimeMillis()
      onPacketForwarded()
    } catch (_: Exception) {
      closeSession(key)
    }
  }

  /** Must be called on the selector thread when a key is readable. */
  fun handleReadable(selectionKey: SelectionKey) {
    val session = selectionKey.attachment() as? UdpSession ?: return
    if (!session.channel.isOpen) {
      closeSession(session.key)
      return
    }
    try {
      receiveBuffer.clear()
      val bytesRead = session.channel.read(receiveBuffer)
      if (bytesRead <= 0) return
      session.lastActiveMs = System.currentTimeMillis()
      val payload = ByteArray(bytesRead)
      receiveBuffer.flip()
      receiveBuffer.get(payload)

      val responsePacket =
        PacketParser.buildIpv4UdpPacket(
          srcIp = session.dstIpBytes,
          srcPort = session.key.dstPort,
          dstIp = session.srcIpBytes,
          dstPort = session.key.srcPort,
          payload = payload,
          payloadLength = bytesRead,
        )
      writeToTun(responsePacket)
      onPacketForwarded()

      // DNS queries are single request/response exchanges; expire promptly after reply
      if (session.isDns) {
        session.lastActiveMs = System.currentTimeMillis() - (DNS_IDLE_TIMEOUT_MS - 1500L)
      }
    } catch (_: Exception) {
      closeSession(session.key)
    }
  }

  /** Must be called periodically on the selector thread. */
  fun cleanupExpired(nowMs: Long = System.currentTimeMillis()) {
    val iterator = sessions.entries.iterator()
    while (iterator.hasNext()) {
      val (key, session) = iterator.next()
      val timeout = if (session.isDns) DNS_IDLE_TIMEOUT_MS else UDP_IDLE_TIMEOUT_MS
      if (nowMs - session.lastActiveMs > timeout || !session.channel.isOpen) {
        iterator.remove()
        safeClose(session)
      }
    }
  }

  fun closeAll() {
    val iterator = sessions.entries.iterator()
    while (iterator.hasNext()) {
      val (_, session) = iterator.next()
      iterator.remove()
      safeClose(session)
    }
  }

  private fun openSession(key: SessionKey, packet: ParsedPacket.Ipv4Udp): UdpSession? {
    var channel: DatagramChannel? = null
    return try {
      channel = DatagramChannel.open()
      channel.configureBlocking(false)
      if (!protectChannel(channel)) {
        // Never allow unprotected outbound sockets (would cause TUN packet loop!)
        channel.close()
        return null
      }
      val remote = InetSocketAddress(PacketParser.toInetAddress(packet.dstIp), packet.dstPort)
      channel.connect(remote)
      val selectionKey = channel.register(selector, SelectionKey.OP_READ)
      val session =
        UdpSession(
          key = key,
          srcIpBytes = packet.srcIp.copyOf(),
          dstIpBytes = packet.dstIp.copyOf(),
          channel = channel,
          selectionKey = selectionKey,
          isDns = packet.isDns,
        )
      selectionKey.attach(session)
      session
    } catch (_: Exception) {
      runCatching { channel?.close() }
      null
    }
  }

  private fun evictOldest() {
    val oldest = sessions.entries.minByOrNull { it.value.lastActiveMs } ?: return
    closeSession(oldest.key)
  }

  private fun closeSession(key: SessionKey) {
    val session = sessions.remove(key) ?: return
    safeClose(session)
  }

  private fun safeClose(session: UdpSession) {
    runCatching { session.selectionKey.cancel() }
    runCatching { session.channel.close() }
  }

  companion object {
    const val ATTACHMENT_TYPE = "udp"
    private const val MAX_UDP_PAYLOAD = 2048
    private const val MAX_SESSIONS = 256
    private const val DNS_IDLE_TIMEOUT_MS = 15_000L
    private const val UDP_IDLE_TIMEOUT_MS = 60_000L
  }
}
