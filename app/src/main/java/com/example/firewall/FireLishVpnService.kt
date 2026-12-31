package com.example.firewall

import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.ServiceCompat
import com.example.data.FirewallPreferencesRepository
import com.example.model.FirewallDiagnostics
import com.example.model.FirewallMode
import com.example.model.FirewallState
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Local-only Android VpnService firewall for FireLish.
 *
 * Supported architectures (both selectable in Settings & Info):
 * 1. ISOLATED_BLOCK (default): Uses Builder.addAllowedApplication(pkg) to route ONLY selected
 *    blocked apps into the local TUN interface and drops all IPv4/IPv6 packets inside the TUN.
 *    Allowed apps bypass the tunnel directly with native IPv4/IPv6 connectivity and zero overhead.
 * 2. FULL_TUN_FORWARDING: Uses Builder.addDisallowedApplication(packageName) to route ALL other
 *    apps into the local TUN, resolves each packet's UID (ConnectivityManager.getConnectionOwnerUid
 *    on API 29+, /proc/net fallback on API 26–28), drops packets belonging to blocked UIDs, safely
 *    drops IPv6 packets to prevent leaks, and forwards allowed IPv4 TCP/UDP/DNS traffic through
 *    protect()-ed non-blocking NIO channels.
 */
class FireLishVpnService : VpnService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private lateinit var prefsRepository: FirewallPreferencesRepository
  private lateinit var uidResolver: AndroidUidResolver

  private val isRunning = AtomicBoolean(false)
  private val tunWriteLock = Any()

  @Volatile private var vpnInterface: ParcelFileDescriptor? = null
  @Volatile private var tunOutput: FileOutputStream? = null
  @Volatile private var tunReaderThread: Thread? = null
  @Volatile private var selectorThread: Thread? = null
  @Volatile private var selector: Selector? = null
  @Volatile private var tcpRelay: TcpRelay? = null
  @Volatile private var udpRelay: UdpRelay? = null

  private val selectorCommands = ConcurrentLinkedQueue<() -> Unit>()

  private val activeMode = AtomicReference(FirewallMode.ISOLATED_BLOCK)
  private val activeBlockedPackages = AtomicReference<List<String>>(emptyList())
  private val activeBlockedUids = AtomicReference<Set<Int>>(emptySet())

  private val droppedPackets = AtomicLong(0L)
  private val droppedDnsPackets = AtomicLong(0L)
  private val droppedIpv6Packets = AtomicLong(0L)
  private val forwardedPackets = AtomicLong(0L)
  @Volatile private var lastDiagnosticsPushMs = 0L

  override fun onCreate() {
    super.onCreate()
    prefsRepository = FirewallPreferencesRepository(applicationContext)
    val cm = getSystemService(ConnectivityManager::class.java)
    uidResolver = AndroidUidResolver(cm)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val action = intent?.action ?: ACTION_START
    when (action) {
      ACTION_STOP -> {
        serviceScope.launch {
          prefsRepository.setFirewallEnabled(false)
          prefsRepository.clearBootRecoveryAndRevoked()
          stopFirewallAndSelf()
        }
        return START_NOT_STICKY
      }
      ACTION_UPDATE_RULES -> {
        if (isRunning.get()) {
          serviceScope.launch { reloadRules() }
        }
        return START_STICKY
      }
      else -> {
        promoteToForeground(activeBlockedPackages.get().size)
        serviceScope.launch { startOrRestartFromPreferences() }
        return START_STICKY
      }
    }
  }

  override fun onRevoke() {
    serviceScope.launch {
      prefsRepository.setFirewallEnabled(false)
      prefsRepository.setLastRevoked(true)
    }
    NotificationHelper.showRevokedNotification(this)
    tearDownTunnel()
    FirewallRuntimeState.updateState(FirewallState.Revoked)
    stopForegroundCompat()
    stopSelf()
    super.onRevoke()
  }

  override fun onDestroy() {
    tearDownTunnel()
    serviceScope.cancel()
    super.onDestroy()
  }

  private suspend fun startOrRestartFromPreferences() {
    val prefs = prefsRepository.preferencesFlow.first()
    if (!prefs.firewallEnabled) {
      stopFirewallAndSelf()
      return
    }
    if (prepare(this) != null) {
      prefsRepository.setFirewallEnabled(false)
      FirewallRuntimeState.updateState(FirewallState.PermissionRequired)
      stopForegroundCompat()
      stopSelf()
      return
    }

    prefsRepository.clearBootRecoveryAndRevoked()
    NotificationHelper.cancelRecoveryNotifications(this)

    val (validPackages, uids) =
      AndroidUidResolver.resolveBlockedUids(packageManager, prefs.blockedPackages, packageName)

    startEngine(prefs.engineMode, validPackages, uids)
  }

  private suspend fun reloadRules() {
    val prefs = prefsRepository.preferencesFlow.first()
    if (!prefs.firewallEnabled) {
      stopFirewallAndSelf()
      return
    }
    val (validPackages, uids) =
      AndroidUidResolver.resolveBlockedUids(packageManager, prefs.blockedPackages, packageName)

    val previousMode = activeMode.get()
    val previousPackages = activeBlockedPackages.get()

    if (previousMode == prefs.engineMode && prefs.engineMode == FirewallMode.FULL_TUN_FORWARDING && isRunning.get()) {
      // Live atomic UID update without resetting existing TCP/UDP sessions!
      activeBlockedPackages.set(validPackages)
      activeBlockedUids.set(uids)
      updateForegroundNotification(validPackages.size)
      FirewallRuntimeState.updateState(FirewallState.Active(prefs.engineMode, validPackages.size))
      pushDiagnostics(force = true)
      return
    }

    if (previousMode == prefs.engineMode && previousPackages == validPackages && isRunning.get()) {
      return
    }

    startEngine(prefs.engineMode, validPackages, uids)
  }

  @Synchronized
  private fun startEngine(
    mode: FirewallMode,
    validBlockedPackages: List<String>,
    blockedUids: Set<Int>,
  ) {
    FirewallRuntimeState.updateState(FirewallState.Starting)
    tearDownTunnel()

    activeMode.set(mode)
    activeBlockedPackages.set(validBlockedPackages)
    activeBlockedUids.set(blockedUids)
    resetCounters()

    // In Isolated Block Mode with 0 blocked apps, do NOT open an empty tunnel
    // (addAllowedApplication requires at least one app; otherwise all apps would be captured).
    if (mode == FirewallMode.ISOLATED_BLOCK && validBlockedPackages.isEmpty()) {
      updateForegroundNotification(0)
      FirewallRuntimeState.updateState(FirewallState.Idle(mode))
      FirewallRuntimeState.updateDiagnostics(
        FirewallDiagnostics(tunOpen = false, mode = mode, blockedPackageCount = 0, blockedUidCount = 0)
      )
      return
    }

    val pfd =
      try {
        buildTunInterface(mode, validBlockedPackages)
      } catch (e: Exception) {
        val msg = e.message ?: "Failed to establish local VPN interface."
        FirewallRuntimeState.updateState(FirewallState.Error(msg))
        FirewallRuntimeState.updateDiagnostics(
          FirewallDiagnostics(tunOpen = false, mode = mode, lastError = msg)
        )
        return
      }

    if (pfd == null) {
      val msg = "Android returned a null TUN file descriptor."
      FirewallRuntimeState.updateState(FirewallState.Error(msg))
      FirewallRuntimeState.updateDiagnostics(
        FirewallDiagnostics(tunOpen = false, mode = mode, lastError = msg)
      )
      return
    }

    vpnInterface = pfd
    tunOutput = FileOutputStream(pfd.fileDescriptor)
    isRunning.set(true)

    if (mode == FirewallMode.FULL_TUN_FORWARDING) {
      startForwardingSelectorLoop()
    }

    startTunReaderLoop(pfd, mode)
    updateForegroundNotification(validBlockedPackages.size)
    FirewallRuntimeState.updateState(FirewallState.Active(mode, validBlockedPackages.size))
    pushDiagnostics(force = true)
  }

  private fun buildTunInterface(
    mode: FirewallMode,
    validBlockedPackages: List<String>,
  ): ParcelFileDescriptor? {
    val builder =
      Builder()
        .setSession("FireLish Local Firewall")
        .setMtu(TUN_MTU)
        .addAddress(TUN_IPV4_ADDRESS, 32)
        .addAddress(TUN_IPV6_ADDRESS, 128)
        .addRoute("0.0.0.0", 0)
        .addRoute("::", 0)
        .setBlocking(true)

    if (mode == FirewallMode.ISOLATED_BLOCK) {
      // Route ONLY selected blocked packages into the TUN sinkhole.
      // All other apps keep native kernel connectivity with zero overhead.
      for (pkg in validBlockedPackages) {
        runCatching { builder.addAllowedApplication(pkg) }
      }
    } else {
      // Route ALL apps EXCEPT FireLish itself so protected forwarded sockets never loop.
      runCatching { builder.addDisallowedApplication(packageName) }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      builder.setMetered(false)
    }
    return builder.establish()
  }

  private fun startForwardingSelectorLoop() {
    val sel = Selector.open()
    selector = sel
    val writeFn: (ByteArray) -> Unit = { packet -> writePacketToTun(packet) }
    val fwdCounter = { forwardedPackets.incrementAndGet(); Unit }

    val udp =
      UdpRelay(
        selector = sel,
        protectChannel = { ch -> protect(ch.socket()) },
        writeToTun = writeFn,
        onPacketForwarded = fwdCounter,
      )
    val tcp =
      TcpRelay(
        selector = sel,
        protectChannel = { ch -> protect(ch.socket()) },
        writeToTun = writeFn,
        onPacketForwarded = fwdCounter,
      )
    udpRelay = udp
    tcpRelay = tcp

    val thread =
      Thread(
        {
          var lastCleanupMs = System.currentTimeMillis()
          try {
            while (isRunning.get() && sel.isOpen) {
              drainSelectorCommands()
              sel.select(SELECTOR_TIMEOUT_MS)
              drainSelectorCommands()

              val keys = sel.selectedKeys()
              if (keys.isNotEmpty()) {
                val it = keys.iterator()
                while (it.hasNext()) {
                  val key = it.next()
                  it.remove()
                  if (!key.isValid) continue
                  when (key.channel()) {
                    is java.nio.channels.DatagramChannel -> {
                      if (key.isReadable) udp.handleReadable(key)
                    }
                    is java.nio.channels.SocketChannel -> {
                      tcp.handleSelection(key)
                    }
                  }
                }
              }

              val now = System.currentTimeMillis()
              if (now - lastCleanupMs >= CLEANUP_INTERVAL_MS) {
                lastCleanupMs = now
                udp.cleanupExpired(now)
                tcp.cleanupExpired(now)
                pushDiagnostics(force = false)
              }
            }
          } catch (_: Exception) {
            // Selector closed during shutdown
          } finally {
            udp.closeAll()
            tcp.closeAll()
            runCatching { sel.close() }
          }
        },
        "FireLish-Selector",
      )
    thread.isDaemon = true
    selectorThread = thread
    thread.start()
  }

  private fun startTunReaderLoop(pfd: ParcelFileDescriptor, mode: FirewallMode) {
    val thread =
      Thread(
        {
          val input = FileInputStream(pfd.fileDescriptor)
          val buffer = ByteArray(PACKET_BUFFER_SIZE)
          try {
            while (isRunning.get()) {
              val read = input.read(buffer)
              if (read < 0) break // TUN closed
              if (read == 0) continue

              val parsed = PacketParser.parse(buffer, read) ?: continue
              handleIncomingPacket(parsed, buffer, read, mode)
            }
          } catch (e: IOException) {
            if (isRunning.get()) {
              FirewallRuntimeState.updateState(
                FirewallState.Error(e.message ?: "TUN stream interrupted")
              )
            }
          } finally {
            runCatching { input.close() }
            if (isRunning.get()) {
              pushDiagnostics(force = true)
            }
          }
        },
        "FireLish-TunReader",
      )
    thread.isDaemon = true
    tunReaderThread = thread
    thread.start()
  }

  private fun handleIncomingPacket(
    packet: ParsedPacket,
    buffer: ByteArray,
    length: Int,
    mode: FirewallMode,
  ) {
    val ownerUid =
      if (mode == FirewallMode.FULL_TUN_FORWARDING && packet is ParsedPacket.Ipv4Tcp) {
        uidResolver.findOwnerUid(
          protocol = packet.protocol,
          srcIp = packet.srcIp,
          srcPort = packet.srcPort,
          dstIp = packet.dstIp,
          dstPort = packet.dstPort,
        )
      } else if (mode == FirewallMode.FULL_TUN_FORWARDING && packet is ParsedPacket.Ipv4Udp) {
        uidResolver.findOwnerUid(
          protocol = packet.protocol,
          srcIp = packet.srcIp,
          srcPort = packet.srcPort,
          dstIp = packet.dstIp,
          dstPort = packet.dstPort,
        )
      } else {
        null
      }

    val decision =
      PacketFilterPolicy.decide(
        packet = packet,
        mode = mode,
        blockedUids = activeBlockedUids.get(),
        ownerUid = ownerUid,
      )

    when (decision) {
      FilterAction.DROP_ISOLATED_MODE,
      FilterAction.DROP_BLOCKED_UID -> {
        droppedPackets.incrementAndGet()
        if (packet is ParsedPacket.Ipv6) {
          droppedIpv6Packets.incrementAndGet()
          if (packet.isDns) droppedDnsPackets.incrementAndGet()
        } else if (packet is ParsedPacket.Ipv4Udp && packet.isDns) {
          droppedDnsPackets.incrementAndGet()
        }
        pushDiagnostics(force = false)
      }
      FilterAction.DROP_IPV6_GUARD -> {
        droppedPackets.incrementAndGet()
        droppedIpv6Packets.incrementAndGet()
        if (packet is ParsedPacket.Ipv6 && packet.isDns) {
          droppedDnsPackets.incrementAndGet()
        }
        pushDiagnostics(force = false)
      }
      FilterAction.DROP_UNSUPPORTED_PROTOCOL -> {
        droppedPackets.incrementAndGet()
        pushDiagnostics(force = false)
      }
      FilterAction.ALLOW_FORWARD -> {
        // Copy packet bytes because the TUN reader reuses its buffer on the next read().
        val copy = buffer.copyOf(length)
        val sel = selector ?: return
        when (packet) {
          is ParsedPacket.Ipv4Udp -> {
            val relay = udpRelay ?: return
            enqueueSelectorCommand(sel) { relay.forward(packet, copy) }
          }
          is ParsedPacket.Ipv4Tcp -> {
            val relay = tcpRelay ?: return
            enqueueSelectorCommand(sel) { relay.handleClientPacket(packet, copy) }
          }
          else -> Unit
        }
      }
    }
  }

  private fun enqueueSelectorCommand(sel: Selector, block: () -> Unit) {
    if (!isRunning.get() || !sel.isOpen) return
    selectorCommands.add(block)
    runCatching { sel.wakeup() }
  }

  private fun drainSelectorCommands() {
    while (true) {
      val cmd = selectorCommands.poll() ?: break
      runCatching { cmd() }
    }
  }

  private fun writePacketToTun(packet: ByteArray) {
    if (!isRunning.get()) return
    synchronized(tunWriteLock) {
      val out = tunOutput ?: return
      runCatching { out.write(packet) }
    }
  }

  private fun pushDiagnostics(force: Boolean) {
    val now = System.currentTimeMillis()
    if (!force && now - lastDiagnosticsPushMs < DIAGNOSTICS_THROTTLE_MS) return
    lastDiagnosticsPushMs = now
    FirewallRuntimeState.updateDiagnostics(
      FirewallDiagnostics(
        tunOpen = isRunning.get() && vpnInterface != null,
        mode = activeMode.get(),
        blockedPackageCount = activeBlockedPackages.get().size,
        blockedUidCount = activeBlockedUids.get().size,
        droppedPackets = droppedPackets.get(),
        droppedDnsPackets = droppedDnsPackets.get(),
        droppedIpv6Packets = droppedIpv6Packets.get(),
        forwardedPackets = forwardedPackets.get(),
        activeTcpSessions = tcpRelay?.activeSessionCount ?: 0,
        activeUdpSessions = udpRelay?.activeSessionCount ?: 0,
      )
    )
  }

  private fun resetCounters() {
    droppedPackets.set(0L)
    droppedDnsPackets.set(0L)
    droppedIpv6Packets.set(0L)
    forwardedPackets.set(0L)
    lastDiagnosticsPushMs = 0L
  }

  @Synchronized
  private fun tearDownTunnel() {
    isRunning.set(false)
    selectorCommands.clear()
    runCatching { selector?.wakeup() }
    runCatching { udpRelay?.closeAll() }
    runCatching { tcpRelay?.closeAll() }
    runCatching { selector?.close() }
    runCatching { tunOutput?.close() }
    runCatching { vpnInterface?.close() }
    udpRelay = null
    tcpRelay = null
    selector = null
    tunOutput = null
    vpnInterface = null
    tunReaderThread?.interrupt()
    selectorThread?.interrupt()
    tunReaderThread = null
    selectorThread = null
  }

  private fun stopFirewallAndSelf() {
    tearDownTunnel()
    FirewallRuntimeState.resetToOff()
    stopForegroundCompat()
    stopSelf()
  }

  private fun promoteToForeground(blockedCount: Int) {
    val notification = NotificationHelper.buildActiveNotification(this, blockedCount)
    val type =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
      } else {
        0
      }
    runCatching {
      ServiceCompat.startForeground(
        this,
        NotificationHelper.NOTIFICATION_ACTIVE_ID,
        notification,
        type,
      )
    }
  }

  private fun updateForegroundNotification(blockedCount: Int) {
    if (!NotificationHelper.canPostNotifications(this)) return
    val notification = NotificationHelper.buildActiveNotification(this, blockedCount)
    val nm = getSystemService(android.app.NotificationManager::class.java) ?: return
    runCatching { nm.notify(NotificationHelper.NOTIFICATION_ACTIVE_ID, notification) }
  }

  private fun stopForegroundCompat() {
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
  }

  companion object {
    const val ACTION_START = "com.example.firelish.ACTION_START"
    const val ACTION_STOP = "com.example.firelish.ACTION_STOP"
    const val ACTION_UPDATE_RULES = "com.example.firelish.ACTION_UPDATE_RULES"

    private const val TUN_MTU = 1420
    private const val PACKET_BUFFER_SIZE = 32767
    private const val TUN_IPV4_ADDRESS = "10.215.173.1"
    private const val TUN_IPV6_ADDRESS = "fd00:1:fd00:1:fd00:1:fd00:1"
    private const val SELECTOR_TIMEOUT_MS = 500L
    private const val CLEANUP_INTERVAL_MS = 5_000L
    private const val DIAGNOSTICS_THROTTLE_MS = 400L
  }
}
