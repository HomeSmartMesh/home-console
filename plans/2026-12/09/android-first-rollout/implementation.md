# First Android example

Verified 2026-12-09. Implementation commit `3e8fe17` in Home Console.

- The debug client renders Poster Light and the living-room measured and target temperatures. It reads a server snapshot and foreground SSE. It marks values as last known after losing the connection.
- Windows built the debug APK offline using Gradle 9.6.0, AGP 9.5.3, the Android Studio JDK, and API 37. The installed build reported minimum API 33 and target API 37.
- On the Galaxy S24+ (SM-S926B, Android 17 / API 37), an ADB reverse connection to a disposable loopback fixture verified the first snapshot, streamed changes, a new GET after resuming from the home screen, and last-known labels after stopping the server. An early run exposed stale state after foreground restart. The fixed build passed the rerun.
- The phone showed Android's local-network permission dialog and the app handled denial. The test did not connect to the production API or issue a device command.

Next checks are the real Silent HTTPS endpoint and trust configuration, permission grant on Android 17, and the Tab S7+ install, rotation, and split-screen layouts.

Connection follow-up (9345a29). On the S24+, stopping the fixture preserved last-known readings and left a stable Retry action. Restarting the fixture produced no requests until Retry was tapped. Verified a fresh snapshot after that tap. Silent served HTTP on 10.0.0.91 ports 80 and 4000; no listeners were present on 443 or 8077 and home.silent.home.arpa did not resolve from the development PC.

LAN HTTPS check (Home Automation 9bbc075, Android dce4239). The S24+ connected over Wi-Fi to a temporary read-only listener on Silent at https://10.0.0.91:18443. It verified the IP certificate through a debug-only CA, accepted the Android local-network permission, loaded without login, and reconnected after resuming. Desktop verified snapshot, SSE, and HTTP 409 on a rejected write. A live sample showed fresh light state, last-known heating target, and no ambient temperature. Isolated broker tests passed with the write token off and on. The temporary listener and signing keys were removed after testing. Permanent HTTPS ingress and tablet verification remain open.
