Status: Open

# Implementation

- [android/tunnel](../../../../android/tunnel) is the Go library with the tunnel, its proxy and its tests.
- `HomeWays.kt` replaces `LanNetworks.kt` and chooses the way. `HomeApi`, `AgentApi` and `AppUpdate` open their connections through it. The watch relay uses the same choice.
- `Tunnel.kt` reads and keeps the profile and runs the library. `TunnelCard.kt` is the card on About.
- Without a profile nothing changes for the app.

## Checks

| Check | Result |
| --- | --- |
| Where the WireGuard server runs | The router, on 2026-12-28. A trace from a PC on the VPN reaches Silent one hop after the server. From Silent, the path to the VPN subnet narrows to WireGuard's packet size at the router. The router's page names the Speedport Smart 4 |
| `GoBackend` of the official Android library | Read on 2026-12-28. It starts `VpnService` for every tunnel |
| Library on Silent, against a WireGuard server inside the test | 7 tests passed on 2026-12-28: first answer after 50 ms, 8 MB both ways, password, no other target, new address of the home, one profile in turn, stop |
| One profile used twice at once | The connection that lost had no answer for 12 seconds, the other went on |
| Password with Android's HTTP client | OkHttp 2.7.5, whose code Android's client is based on, got through the proxy to a test server with TLS on 2026-12-28. The password doesn't reach the server |
| Tools on Silent | Go 1.27.5 and NDK r30, both checksums matched |
| App on Silent | 53 unit tests passed on 2026-12-28, 8 of them new, for the choice of the way and the profile file |
| Look of the card | Not seen as an image. Maven Central refused the drawing library with too many requests |
| Release | 0.21.0 (53) built on Silent at `24d45b8` on 2026-12-28, with both test sets passed. Published on Silent and uploaded as `HomeApp.apk`, SHA-256 `540355910e3fd92def280cc63ee998bb518d4fd9ed7aa5c0a2e11648838d0c46`, same signer. The APK grew from 26.4 to 33.2 MB |
| Phone, built-in connection | Works with the real profile and router. On 2026-12-28 the owner reported Silent online in 0.21.0 with Android's VPN off, and About showed "Built-in connection". The network the phone was on wasn't named |
| Phone, Android's VPN | With WireGuard on, About showed Android's VPN, reported by the owner on 2026-12-28 |
| Phone, still open | Back to the built-in connection after switching WireGuard off, home Wi-Fi without a VPN, a foreign Wi-Fi, and an app update over mobile data |
