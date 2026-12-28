Status: Open

# Implementation

Nothing is built yet.

## Checks

| Check | Result |
| --- | --- |
| Where the WireGuard server runs | The router, on 2026-12-28. A trace from a PC on the VPN reaches Silent one hop after the server. From Silent, the path to the VPN subnet narrows to WireGuard's packet size at the router. The router's page names the Speedport Smart 4 |
| `GoBackend` of the official Android library | Read on 2026-12-28. It starts `VpnService` for every tunnel |
| `wireguard-go` | `tun/netstack` offers TCP without a system interface. Its Linux-only socket code is left out on Android. Read on 2026-12-28, not run |
| Tools | Neither Go nor the NDK is on Silent or the PC |
