package com.example.firewall

import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Minimal RFC 793 userspace TCP relay backed by protected non-blocking SocketChannels.
 * Used exclusively in Full TUN Forwarding Mode for ALLOWED IPv4 apps.
 * Every outbound SocketChannel is passed to [protectChannel] before connecting
 * to strictly prevent routing loops back into the TUN interface.
 */
class TcpRelay(
  private val selector: Selector,
  private val protectChannel: (SocketChannel) -> Boolean,
  private val writeToTun: (ByteArray) -> Unit,
  private val onPacketForwarded: () -> Unit,
) {
  data class SessionKey(
    val srcIp: Int,
    val srcPort: Int,
    val dstIp: Int,
    val dstPort: Int,
  )

  private enum class State {
    CONNECTING,
    SYN_SENT_TO_CLIENT,
    ESTABLISHED,
    CLOSE_WAIT,
    CLOSING,
  }

  private class TcpSession(
    val key: SessionKey,
    val srcIpBytes: ByteArray,
    val dstIpBytes: ByteArray,
    val channel: SocketChannel,
    var selectionKey: SelectionKey,
    var clientNextSeq: Long,
    var serverNextSeq: Long,
    var clientWindow: Int,
    var mss: Int,
    var state: State = State.CONNECTING,
    var clientFinReceived: Boolean = false,
    var serverFinSent: Boolean = false,
    val toServerQueue: ArrayDeque<ByteBuffer> = ArrayDeque(),
    var queuedToServerBytes: Int = 0,
    @Volatile var lastActiveMs: Long = System.currentTimeMillis(),
  )

  private val sessions = ConcurrentHashMap<SessionKey, TcpSession>()
  private val readBuffer = ByteBuffer.allocate(READ_CHUNK_SIZE)
  private val isnSeed = AtomicLong(10_000L + (System.nanoTime() and 0x7FFF_FFFFL))

  val activeSessionCount: Int
    get() = sessions.size

  /** Must be called on the selector thread. */
  fun handleClientPacket(packet: ParsedPacket.Ipv4Tcp, rawBuffer: ByteArray) {
    val key =
      SessionKey(
        srcIp = PacketParser.ipKey(packet.srcIp),
        srcPort = packet.srcPort,
        dstIp = PacketParser.ipKey(packet.dstIp),
        dstPort = packet.dstPort,
      )

    if (packet.isRst) {
      closeSession(key)
      return
    }

    if (packet.isSyn && !packet.isAck) {
      // New TCP connection (or retransmitted SYN)
      val existing = sessions[key]
      if (existing != null) {
        existing.lastActiveMs = System.currentTimeMillis()
        if (existing.state == State.SYN_SENT_TO_CLIENT) {
          sendToClient(
            session = existing,
            flags = TcpFlags.SYN or TcpFlags.ACK,
            seq = (existing.serverNextSeq - 1L) and UINT32_MASK,
            ack = existing.clientNextSeq,
            mssOption = existing.mss,
          )
        } else if (existing.state == State.ESTABLISHED) {
          // Stale session reused same 4-tuple — reset and open fresh
          closeSession(key)
          openSession(key, packet)
        }
        return
      }
      if (sessions.size >= MAX_SESSIONS) {
        evictOldest()
      }
      openSession(key, packet)
      return
    }

    val session = sessions[key]
    if (session == null) {
      // Unknown flow; send RST so client doesn't hang forever
      if (!packet.isRst) {
        val rstAck = (packet.seqNumber + packet.payloadLength + if (packet.isFin) 1 else 0) and UINT32_MASK
        writeToTun(
          PacketParser.buildIpv4TcpPacket(
            srcIp = packet.dstIp,
            srcPort = packet.dstPort,
            dstIp = packet.srcIp,
            dstPort = packet.srcPort,
            seqNumber = packet.ackNumber,
            ackNumber = rstAck,
            flags = TcpFlags.RST or TcpFlags.ACK,
            windowSize = 0,
          )
        )
      }
      return
    }

    session.lastActiveMs = System.currentTimeMillis()
    session.clientWindow = packet.windowSize.coerceAtLeast(1024)

    if (session.state == State.SYN_SENT_TO_CLIENT && packet.isAck) {
      session.state = State.ESTABLISHED
      enableReadInterest(session)
    }

    // Forward payload strictly in sequence order (simple drop of duplicate/out-of-order segments
    // prompts TCP client to retransmit cleanly while keeping memory bounded).
    if (packet.payloadLength > 0) {
      if (packet.seqNumber == session.clientNextSeq) {
        if (session.queuedToServerBytes + packet.payloadLength <= MAX_PENDING_WRITE_BYTES) {
          val copy = ByteArray(packet.payloadLength)
          System.arraycopy(rawBuffer, packet.payloadOffset, copy, 0, packet.payloadLength)
          session.toServerQueue.addLast(ByteBuffer.wrap(copy))
          session.queuedToServerBytes += copy.size
          session.clientNextSeq = (session.clientNextSeq + packet.payloadLength) and UINT32_MASK
          flushToServer(session)
          onPacketForwarded()
        }
        // ACK updated clientNextSeq (or previous if buffer temporarily full -> backpressure)
        sendToClient(
          session = session,
          flags = TcpFlags.ACK,
          seq = session.serverNextSeq,
          ack = session.clientNextSeq,
        )
      } else {
        // Re-ACK expected sequence number
        sendToClient(
          session = session,
          flags = TcpFlags.ACK,
          seq = session.serverNextSeq,
          ack = session.clientNextSeq,
        )
      }
    }

    if (packet.isFin) {
      val expectedFinSeq = (packet.seqNumber + packet.payloadLength) and UINT32_MASK
      if (!session.clientFinReceived && expectedFinSeq == session.clientNextSeq) {
        session.clientFinReceived = true
        session.clientNextSeq = (session.clientNextSeq + 1L) and UINT32_MASK
        sendToClient(
          session = session,
          flags = TcpFlags.ACK,
          seq = session.serverNextSeq,
          ack = session.clientNextSeq,
        )
        if (session.queuedToServerBytes == 0) {
          runCatching { session.channel.shutdownOutput() }
        }
        if (session.serverFinSent) {
          closeSession(key)
        } else {
          session.state = State.CLOSE_WAIT
        }
      }
    }
  }

  /** Must be called on the selector thread for OP_CONNECT, OP_READ, or OP_WRITE. */
  fun handleSelection(selectionKey: SelectionKey) {
    val session = selectionKey.attachment() as? TcpSession ?: return
    if (!selectionKey.isValid || !session.channel.isOpen) {
      closeSession(session.key)
      return
    }
    try {
      if (selectionKey.isConnectable) {
        val finished = session.channel.finishConnect()
        if (!finished) return
        session.lastActiveMs = System.currentTimeMillis()
        session.state = State.SYN_SENT_TO_CLIENT
        // Remove OP_CONNECT; wait for client's ACK before enabling OP_READ
        selectionKey.interestOps(0)
        val synAckSeq = session.serverNextSeq
        session.serverNextSeq = (session.serverNextSeq + 1L) and UINT32_MASK
        sendToClient(
          session = session,
          flags = TcpFlags.SYN or TcpFlags.ACK,
          seq = synAckSeq,
          ack = session.clientNextSeq,
          mssOption = session.mss,
        )
        return
      }

      if (selectionKey.isWritable) {
        flushToServer(session)
      }

      if (selectionKey.isValid && selectionKey.isReadable) {
        readFromServer(session)
      }
    } catch (_: Exception) {
      sendRstAndClose(session)
    }
  }

  /** Must be called periodically on the selector thread. */
  fun cleanupExpired(nowMs: Long = System.currentTimeMillis()) {
    val iterator = sessions.entries.iterator()
    while (iterator.hasNext()) {
      val (_, session) = iterator.next()
      val timeout =
        when (session.state) {
          State.CONNECTING,
          State.SYN_SENT_TO_CLIENT,
          State.CLOSING -> SHORT_TIMEOUT_MS
          State.CLOSE_WAIT -> CLOSE_WAIT_TIMEOUT_MS
          State.ESTABLISHED -> ESTABLISHED_TIMEOUT_MS
        }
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

  private fun openSession(key: SessionKey, synPacket: ParsedPacket.Ipv4Tcp) {
    var channel: SocketChannel? = null
    try {
      channel = SocketChannel.open()
      channel.configureBlocking(false)
      channel.socket().tcpNoDelay = true
      if (!protectChannel(channel)) {
        // Strict loop prevention: never connect an unprotected socket
        channel.close()
        return
      }
      val remote =
        InetSocketAddress(PacketParser.toInetAddress(synPacket.dstIp), synPacket.dstPort)
      val connectedImmediately = channel.connect(remote)
      val initialSeq = isnSeed.addAndGet(64_001L) and UINT32_MASK
      val mss = (synPacket.mss ?: PacketParser.DEFAULT_MSS).coerceIn(536, PacketParser.DEFAULT_MSS)
      val ops = if (connectedImmediately) 0 else SelectionKey.OP_CONNECT
      val selectionKey = channel.register(selector, ops)

      val session =
        TcpSession(
          key = key,
          srcIpBytes = synPacket.srcIp.copyOf(),
          dstIpBytes = synPacket.dstIp.copyOf(),
          channel = channel,
          selectionKey = selectionKey,
          clientNextSeq = (synPacket.seqNumber + 1L) and UINT32_MASK,
          serverNextSeq = initialSeq,
          clientWindow = synPacket.windowSize.coerceAtLeast(1024),
          mss = mss,
        )
      selectionKey.attach(session)
      sessions[key] = session

      if (connectedImmediately) {
        session.state = State.SYN_SENT_TO_CLIENT
        val synAckSeq = session.serverNextSeq
        session.serverNextSeq = (session.serverNextSeq + 1L) and UINT32_MASK
        sendToClient(
          session = session,
          flags = TcpFlags.SYN or TcpFlags.ACK,
          seq = synAckSeq,
          ack = session.clientNextSeq,
          mssOption = session.mss,
        )
      }
    } catch (_: Exception) {
      runCatching { channel?.close() }
      // Send RST back to client on immediate connection failure
      writeToTun(
        PacketParser.buildIpv4TcpPacket(
          srcIp = synPacket.dstIp,
          srcPort = synPacket.dstPort,
          dstIp = synPacket.srcIp,
          dstPort = synPacket.srcPort,
          seqNumber = 0L,
          ackNumber = (synPacket.seqNumber + 1L) and UINT32_MASK,
          flags = TcpFlags.RST or TcpFlags.ACK,
          windowSize = 0,
        )
      )
    }
  }

  private fun flushToServer(session: TcpSession) {
    while (session.toServerQueue.isNotEmpty()) {
      val buf = session.toServerQueue.peekFirst() ?: break
      val before = buf.remaining()
      val written = session.channel.write(buf)
      if (written > 0) {
        session.queuedToServerBytes = (session.queuedToServerBytes - (before - buf.remaining())).coerceAtLeast(0)
        session.lastActiveMs = System.currentTimeMillis()
      }
      if (buf.hasRemaining()) {
        // Socket send buffer full; register OP_WRITE
        addInterest(session, SelectionKey.OP_WRITE)
        return
      }
      session.toServerQueue.pollFirst()
    }
    removeInterest(session, SelectionKey.OP_WRITE)
    if (session.clientFinReceived && session.state == State.CLOSE_WAIT) {
      runCatching { session.channel.shutdownOutput() }
    }
  }

  private fun readFromServer(session: TcpSession) {
    val chunkCap = session.mss.coerceIn(536, READ_CHUNK_SIZE)
    readBuffer.clear()
    readBuffer.limit(chunkCap)
    val bytesRead = session.channel.read(readBuffer)
    if (bytesRead == -1) {
      if (!session.serverFinSent) {
        session.serverFinSent = true
        val finSeq = session.serverNextSeq
        session.serverNextSeq = (session.serverNextSeq + 1L) and UINT32_MASK
        sendToClient(
          session = session,
          flags = TcpFlags.FIN or TcpFlags.ACK,
          seq = finSeq,
          ack = session.clientNextSeq,
        )
      }
      removeInterest(session, SelectionKey.OP_READ)
      session.state = State.CLOSING
      if (session.clientFinReceived) {
        closeSession(session.key)
      }
      return
    }
    if (bytesRead <= 0) return

    session.lastActiveMs = System.currentTimeMillis()
    readBuffer.flip()
    val payload = ByteArray(bytesRead)
    readBuffer.get(payload)

    val dataSeq = session.serverNextSeq
    session.serverNextSeq = (session.serverNextSeq + bytesRead) and UINT32_MASK
    sendToClient(
      session = session,
      flags = TcpFlags.PSH or TcpFlags.ACK,
      seq = dataSeq,
      ack = session.clientNextSeq,
      payload = payload,
    )
    onPacketForwarded()
  }

  private fun sendToClient(
    session: TcpSession,
    flags: Int,
    seq: Long,
    ack: Long,
    payload: ByteArray = EMPTY_BYTES,
    mssOption: Int? = null,
  ) {
    val window = (MAX_PENDING_WRITE_BYTES - session.queuedToServerBytes).coerceIn(0, 65535)
    val packet =
      PacketParser.buildIpv4TcpPacket(
        srcIp = session.dstIpBytes,
        srcPort = session.key.dstPort,
        dstIp = session.srcIpBytes,
        dstPort = session.key.srcPort,
        seqNumber = seq,
        ackNumber = ack,
        flags = flags,
        windowSize = window,
        payload = payload,
        mssOption = mssOption,
      )
    writeToTun(packet)
  }

  private fun sendRstAndClose(session: TcpSession) {
    runCatching {
      sendToClient(
        session = session,
        flags = TcpFlags.RST or TcpFlags.ACK,
        seq = session.serverNextSeq,
        ack = session.clientNextSeq,
      )
    }
    closeSession(session.key)
  }

  private fun enableReadInterest(session: TcpSession) {
    addInterest(session, SelectionKey.OP_READ)
  }

  private fun addInterest(session: TcpSession, op: Int) {
    if (session.selectionKey.isValid) {
      session.selectionKey.interestOps(session.selectionKey.interestOps() or op)
    }
  }

  private fun removeInterest(session: TcpSession, op: Int) {
    if (session.selectionKey.isValid) {
      session.selectionKey.interestOps(session.selectionKey.interestOps() and op.inv())
    }
  }

  private fun evictOldest() {
    val oldest = sessions.entries.minByOrNull { it.value.lastActiveMs } ?: return
    sendRstAndClose(oldest.value)
  }

  private fun closeSession(key: SessionKey) {
    val session = sessions.remove(key) ?: return
    safeClose(session)
  }

  private fun safeClose(session: TcpSession) {
    session.toServerQueue.clear()
    session.queuedToServerBytes = 0
    runCatching { session.selectionKey.cancel() }
    runCatching { session.channel.close() }
  }

  companion object {
    private const val UINT32_MASK = 0xFFFF_FFFFL
    private const val READ_CHUNK_SIZE = 1360
    private const val MAX_PENDING_WRITE_BYTES = 65_535
    private const val MAX_SESSIONS = 128
    private const val SHORT_TIMEOUT_MS = 20_000L
    private const val CLOSE_WAIT_TIMEOUT_MS = 30_000L
    private const val ESTABLISHED_TIMEOUT_MS = 180_000L
    private val EMPTY_BYTES = ByteArray(0)
  }
}
