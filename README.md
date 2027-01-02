# FireLish

**Block the Ads, Keep the Fun!** — *Cut the Signal, Silence the Ads.*

FireLish is a lightweight, Modern Clean native Android local firewall built with Kotlin, Jetpack Compose (Plus Jakarta Sans), DataStore Preferences, and Android's `VpnService`. It features a branded splash screen, a clean dashboard with live firewall status, real blocked/allowed app counters, blocked app previews, and a dedicated Application Management screen with search, `ALL` / `BLOCKED` / `ALLOWED` filters, and multi-selection batch blocking.

## Architecture

FireLish implements two real on-device `VpnService` filtering modes (selectable in **Settings & Info**):

1. **Isolated Block Mode (Default, Recommended)**
   - Calls `VpnService.Builder.addAllowedApplication(pkg)` for each selected blocked app.
   - Routes all IPv4 (`0.0.0.0/0`) and IPv6 (`::/0`) traffic from blocked apps into the local TUN interface, drains the TUN descriptor, parses and counts dropped packets, and drops 100% of TCP, UDP, DNS, and IPv6 traffic from blocked apps.
   - Non-selected apps bypass the TUN completely at kernel level with full native IPv4/IPv6 connectivity and zero battery/RAM overhead.

2. **Full TUN Forwarding Mode**
   - Calls `VpnService.Builder.addDisallowedApplication(packageName)` to exclude FireLish itself (preventing routing loops) and captures all other apps' traffic through the local TUN.
   - Resolves each packet's Linux UID via `ConnectivityManager.getConnectionOwnerUid()` on Android 10+ (API 29+) and `/proc/net/{tcp,udp}` fallback on Android 8.0–9.0 (API 26–28).
   - Drops packets (TCP, UDP, and DNS) belonging to blocked UIDs.
   - Drops IPv6 packets entering the TUN (`DROP_IPV6_GUARD`) to prevent traffic leaks because the userspace forwarder is IPv4-only.
   - Forwards allowed IPv4 TCP (`TcpRelay`), UDP, and DNS (`UdpRelay`) traffic via non-blocking NIO channels protected with `VpnService.protect()`.

## Platform Limitations & Privacy

- **Zero external servers, accounts, analytics, or traffic content logging.**
- **`INTERNET` permission** is declared strictly so `VpnService` can open protected outbound sockets when forwarding allowed apps in Full TUN Forwarding Mode.
- **No `QUERY_ALL_PACKAGES` permission** — uses a `<queries>` launcher intent filter to list user-facing installed apps and games.
- **One VPN at a time**: Android revokes FireLish (`onRevoke()`) if another VPN starts; FireLish immediately updates its status and posts a recovery banner/notification.
- **IPv6 & ICMP**: In Full TUN Mode, IPv6 and non-TCP/UDP protocols (e.g., ICMP) are dropped inside the TUN to prevent leaks. Use Isolated Block Mode for full native IPv6/ICMP/QUIC support on allowed apps.
- **Restart (`BOOT_COMPLETED`)**: Attempts to restore automatically only when VPN consent is already granted and Android permits background start; otherwise posts a one-tap recovery alert instead of retrying in a loop.

## Building an APK with GitHub Actions

1. Push this project repository to GitHub (the workflow file is at `.github/workflows/build-apk.yml`). It uses **JDK 21** (required by Robolectric 4.16.1 for API 36 and AGP 9.1.1), accepts Android SDK licenses, and automatically generates a temporary `debug.keystore` if not present.
2. Open the **Actions** tab in your GitHub repository.
3. Select **Build FireLish APK** and click **Run workflow** (or push to `main`/`master`).
4. Once finished, download the `firelish-debug-apk` artifact containing `app-debug.apk`.

To build a signed release APK, configure repository secrets (`KEYSTORE_PATH`/base64 keystore, `STORE_PASSWORD`, `KEY_PASSWORD`) and run `./gradlew :app:assembleRelease`.

## Verification Note

Unit and Robolectric tests (`./gradlew :app:testDebugUnitTest`) verify IPv4/IPv6/TCP/UDP/DNS packet parsing, RFC 1071 checksums, `/proc/net` UID lookup, UID blocking/forwarding policy, IPv6 leak guarding, DataStore persistence, and Compose UI behavior. End-to-end packet blocking across live apps and `BOOT_COMPLETED` behavior under OEM battery managers must also be verified on a physical Android device (API 26+).
