# Home App over VPN and mobile data

Opened 2026-12-24 at the owner's request. [Implementation and checks](implementation.md)

## Problem

Since 0.3.1 the app sends requests only through a Wi-Fi or Ethernet network (`LanNetworks.kt`). On mobile data it shows "Connect to home Wi-Fi", even when WireGuard is connected.

## Decision

Also accept a VPN whose routes include Silent's address, and prefer it over Wi-Fi. Mobile data without the VPN stays unsupported, since Silent has a private address and is not exposed to the internet. No backend change is needed: the gateway already accepts `10.200.200.0/24`.

## Exit checks

- Unit tests and the release build pass.
- On the S24+: Silent online over mobile data with WireGuard, over home Wi-Fi without it, and over home Wi-Fi with it. Switching between them recovers without restarting the app.
