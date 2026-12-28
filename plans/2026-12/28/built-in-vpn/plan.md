# Reach Silent from anywhere without starting the VPN

Opened 2026-12-28 at the owner's request, taken from the [open topics of the Home App](../../27/app-next/plan.md). The owner said go the same day. [Implementation and checks](implementation.md)

## Outcome

The Home App shows and controls the home from any connection. The owner doesn't start a VPN for it. When Android's own VPN is on, the app uses that one and leaves its built-in connection off.

## What was found on 2026-12-28

- **The WireGuard server is the home router**, a Telekom Speedport Smart 4. Silent isn't involved. Profiles are made in the router's pages, as a file or a QR code.
- **The official WireGuard library for Android doesn't fit.** Its `GoBackend` always starts Android's `VpnService`, so it takes the phone's only VPN slot, like the WireGuard app does.
- **`wireguard-go`, from the same project, fits.** Its `netstack` package runs the tunnel and a small TCP stack inside one process. It needs no `VpnService`, no VPN permission and no slot, and carries only what the app sends into it.
- **Such a tunnel is ordinary UDP traffic for Android.** By design it can also run while another VPN is on. Not tried on the phone.
- **One profile can serve both, in turn.** In a test, each new connection with the same key took over within 0.3 seconds. When both were used at once, the one that lost got no answer.
- **Knowing that a VPN is on isn't enough.** `homeNetwork` accepts a VPN with a default route as a way home, which also matches a commercial VPN. It also accepts any Wi-Fi, so on a foreign Wi-Fi the app tries Silent there and fails. The app has to ask Silent itself.

## How it would work

The app picks the way in this order, and again whenever Android's connections change:

| Situation | Way to Silent |
| --- | --- |
| Android's VPN is on and routes to Silent's address | Android's VPN. The app says so when Silent doesn't answer |
| Android's VPN is on without that route, no Wi-Fi | None. The app says that another VPN is on |
| Wi-Fi or Ethernet, and Silent answers directly | Direct, as at home today |
| Wi-Fi or Ethernet, and Silent doesn't answer within about a second | Built-in connection |
| Mobile data only | Built-in connection, at once |

An answer only counts when it has Silent's own certificate, so another device with the same address on a foreign network isn't mistaken for it.

1. A small Go library holds the tunnel. It opens a proxy on the phone's loopback address that forwards to Silent's gateway and nowhere else.
2. `HomeApi`, `AgentApi` and `AppUpdate` open their connections through that proxy. The address and the certificate check stay as they are, so encryption still ends in the app.
3. The tunnel runs only while the app is open, or for one request of the watch. It sends no keepalive packets, so it costs no battery in the background. Notifications come through Google and don't need it.
4. The router's name is looked up again when the connection stalls, because the home's internet address can change.

## The profile

- **The app uses the phone's existing profile**, as the owner decided on 2026-12-28. The router has only one level of access, so a second profile would not limit anything. The first tests use it. In the coming days the owner makes one profile per device and one for the app, so the app then gets its own.
- The profile must not be in use on another device at the same time, such as the PC. Then one of the two gets no answers.
- About gets **Connection away from home** with **Add profile**. It reads the ZIP file that the WireGuard app exports, or a single profile. The app keeps it encrypted with a key from Android's Keystore and leaves it out of backups.
- The profile is never in the repository, the APK or a chat. The app uses its addresses and keys, and ignores its routes and DNS.
- A lost phone is locked out by deleting its profile in the router.

## Limits

- Other apps on the phone could reach Silent's gateway through the loopback proxy while the Home App is open. They can do the same today at home or with the WireGuard app on. The proxy asks for a random password.
- The library adds 6.8 MB before compression.
- Web pages opened from Services run in the browser and still need Android's VPN.
- SSH and other apps still need the WireGuard app.

## Steps

1. **Try the core.** Install Go and the Android NDK on Silent, build the library, and test it there against a WireGuard server in the same test, with no real profile. Also covers a changed server address and a stalled connection.
2. **Choose the way.** Replace the guess in `LanNetworks.kt` with the table above, with unit tests for each row.
3. **Add the profile** in About, and connect the three clients and the watch.
4. **Release**, and check it on the phone.

## Decisions for the owner

- When another VPN is on that doesn't lead home, the first version stays off, as the owner asked. The built-in connection could probably be used there too. Decide after it has been tried.

## Exit checks

- Unit tests and the release build pass, and the build still works without the Go library's tools on a new computer.
- On the S24+ with the WireGuard app off: Silent online on mobile data and on a foreign Wi-Fi.
- With the WireGuard app on: the built-in connection stays off, also right after switching it on or off.
- At home without a VPN: direct, as fast as before.
- Changing between these recovers without restarting the app, and an app update downloads completely over mobile data.
