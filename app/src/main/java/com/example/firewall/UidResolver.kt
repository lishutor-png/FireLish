package com.example.firewall

import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import java.io.File
import java.net.InetSocketAddress

fun interface ConnectionUidLookup {
  fun findOwnerUid(
    protocol: Int,
    srcIp: ByteArray,
    srcPort: Int,
    dstIp: ByteArray,
    dstPort: Int,
  ): Int
}

/**
 * Resolves the Linux UID owning an outbound packet.
 * - Android 10+ (API 29+): uses ConnectivityManager.getConnectionOwnerUid().
 * - Android 8.0–9.0 (API 26–28): falls back to parsing /proc/net/tcp and /proc/net/udp.
 */
class AndroidUidResolver(
  private val connectivityManager: ConnectivityManager,
) : ConnectionUidLookup {

  override fun findOwnerUid(
    protocol: Int,
    srcIp: ByteArray,
    srcPort: Int,
    dstIp: ByteArray,
    dstPort: Int,
  ): Int {
    if (protocol != IpProtocols.TCP && protocol != IpProtocols.UDP) {
      return Process.INVALID_UID
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      return runCatching {
          val local = InetSocketAddress(PacketParser.toInetAddress(srcIp), srcPort)
          val remote = InetSocketAddress(PacketParser.toInetAddress(dstIp), dstPort)
          connectivityManager.getConnectionOwnerUid(protocol, local, remote)
        }
        .getOrDefault(Process.INVALID_UID)
    }

    return ProcNetUidParser.findUid(protocol, srcIp, srcPort, dstIp, dstPort)
  }

  companion object {
    fun resolveBlockedUids(
      packageManager: PackageManager,
      blockedPackages: Set<String>,
      selfPackageName: String,
    ): Pair<List<String>, Set<Int>> {
      val validPackages = mutableListOf<String>()
      val uids = mutableSetOf<Int>()
      for (pkg in blockedPackages) {
        if (pkg == selfPackageName) continue
        val info =
          runCatching { packageManager.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
        validPackages.add(pkg)
        if (info.uid >= 0) {
          uids.add(info.uid)
        }
      }
      return validPackages to uids
    }
  }
}

/**
 * Parses Linux /proc/net/{tcp,udp} tables for API 26–28 fallback UID lookup.
 * Also pure JVM-testable via [findUidInLines].
 */
object ProcNetUidParser {

  fun findUid(
    protocol: Int,
    srcIp: ByteArray,
    srcPort: Int,
    dstIp: ByteArray,
    dstPort: Int,
  ): Int {
    val filePath =
      when (protocol) {
        IpProtocols.TCP -> if (srcIp.size == 4) "/proc/net/tcp" else "/proc/net/tcp6"
        IpProtocols.UDP -> if (srcIp.size == 4) "/proc/net/udp" else "/proc/net/udp6"
        else -> return Process.INVALID_UID
      }
    return runCatching {
        val file = File(filePath)
        if (!file.canRead()) return Process.INVALID_UID
        file.useLines { lines -> findUidInLines(lines, srcIp, srcPort, dstIp, dstPort) }
      }
      .getOrDefault(Process.INVALID_UID)
  }

  internal fun findUidInLines(
    lines: Sequence<String>,
    srcIp: ByteArray,
    srcPort: Int,
    dstIp: ByteArray,
    dstPort: Int,
  ): Int {
    val srcPortHex = "%04X".format(srcPort and 0xFFFF)
    val dstPortHex = "%04X".format(dstPort and 0xFFFF)
    val srcIpHex = if (srcIp.size == 4) ipv4ToProcHex(srcIp) else null
    val dstIpHex = if (dstIp.size == 4) ipv4ToProcHex(dstIp) else null

    var portOnlyFallback = Process.INVALID_UID

    for (rawLine in lines) {
      val line = rawLine.trim()
      if (line.isEmpty() || line.startsWith("sl")) continue
      val cols = line.split(WHITESPACE_REGEX)
      if (cols.size < 8) continue
      val local = cols[1].split(':')
      val remote = cols[2].split(':')
      if (local.size != 2 || remote.size != 2) continue
      val uid = cols[7].toIntOrNull() ?: continue

      if (local[1].equals(srcPortHex, ignoreCase = true)) {
        val exactSrc = srcIpHex == null || local[0].equals(srcIpHex, ignoreCase = true)
        val exactDst =
          remote[1].equals(dstPortHex, ignoreCase = true) &&
            (dstIpHex == null || remote[0].equals(dstIpHex, ignoreCase = true))
        if (exactSrc && exactDst) {
          return uid
        }
        // UDP sockets are often unconnected (00000000:0000 remote)
        if (remote[1] == "0000" && portOnlyFallback == Process.INVALID_UID) {
          portOnlyFallback = uid
        }
      }
    }
    return portOnlyFallback
  }

  /** /proc/net stores IPv4 addresses in little-endian 32-bit hex. */
  internal fun ipv4ToProcHex(ip: ByteArray): String =
    "%02X%02X%02X%02X".format(
      ip[3].toInt() and 0xFF,
      ip[2].toInt() and 0xFF,
      ip[1].toInt() and 0xFF,
      ip[0].toInt() and 0xFF,
    )

  private val WHITESPACE_REGEX = Regex("\\s+")
}
