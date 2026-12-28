Status: Closed

Replaced on 2026-12-28 by [Reach Silent without starting the VPN](../../28/built-in-vpn/plan.md), whose exit checks include the connections that weren't confirmed here.

# Implementation

Written on 2026-12-24 for app 0.13.0 (43), over `5af9ced`.

- `lanNetworks` observes VPNs too and `homeNetwork` picks the network. The watch relay uses the same choice.
- The offline label reads "Connect to home Wi-Fi or VPN".

## Checks

| Check | Result |
| --- | --- |
| Home API health from a PC on the WireGuard subnet (`10.200.200.1`) | HTTP 200 on 2026-12-24 |
| Unit tests and release build on Silent | 32 tests passed on 2026-12-24, vital lint excluded as before. APK SHA-256 `b815097741e3bf8a6a2de364c24a1331cd7f70f836c617752a1c6b92127b9182`. New signer `43b052d6…0a03`, so the previous app must be uninstalled once |
| Phone | On 2026-12-24 the owner installed 0.13.0 from Drive, allowed the local network permission and reported it working. Which of the three connections in the plan were tried was not recorded |
