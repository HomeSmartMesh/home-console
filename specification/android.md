# Android platform and distribution

Compatibility baseline for Home Console.

| Setting | Value |
| --- | --- |
| Minimum OS | Android 13, `minSdk = 33` |
| Compile and target | Android 17, `compileSdk = 37` and `targetSdk = 37` |
| UI | One Kotlin and Jetpack Compose app using Material 3 Adaptive window size classes |
| Backend | Shared Silent HTTPS API at `/api/home/v1/`, with health, snapshots and commands |
| Release route | Signed APK from Silent through the owner's private Google Drive. [Build](../android/README.md#build-on-silent) |

| Device | Role |
| --- | --- |
| Galaxy Tab S7+, Android 13 / One UI 5.1.1 | Required. Core light and heating controls in portrait, landscape, and split-screen. |
| Galaxy S24+, Android 17 / One UI 9.0 | Primary phone. Full supported feature set and Android 17 behavior checks. |
| Galaxy A16 | Best effort on a compatible OS. Check its installed Android version when testing. Advanced features may be omitted. |

Compact windows show one pane and navigation suited to the available space. Expanded windows can show a list of controls and the selected light or heating details side by side. Keep the current selection on rotation and resize. Use the same state and command interfaces in both layouts. [Compose adaptive layouts](https://developer.android.com/develop/adaptive-apps/guides/get-started-with-adaptive-apps)

The heating screen checks Silent automatically, polls snapshots while visible, and refreshes on return. It performs no scheduled reads in the background. Server reachability and reading freshness are displayed separately. Configure the origin at build time. The app reaches Silent over home Wi-Fi, Ethernet, or a VPN that routes to it, which also covers mobile data. A VPN with that route is preferred over Wi-Fi because WireGuard does not let apps bypass it. Silent is never exposed to the internet.

With a WireGuard profile, added once on About, the app also reaches Silent by itself. Its built-in connection runs inside the app, without Android's VPN, and carries only its own requests to the gateway. It stays off while a VPN of Android is on. On Wi-Fi the app asks Silent directly first, and only an answer with Silent's certificate counts. After 1.2 seconds without one, and at once on mobile data, the built-in connection starts. It ends a minute after the app is left, or after a running app update. The profile is encrypted with a key from Android's key store and stays out of backups. It can be the one of the WireGuard app, because only one of the two is on at a time. [Plan](../plans/2026-12/28/built-in-vpn/plan.md)

**The app works only on an approved phone.** It makes a P-256 key in the secure hardware of the phone, which never gives the private half out, and sends the certificates that prove it. Until Silent knows the key, the app shows only a code computed from the public half and the command that approves it, `~/raspi/home-api/devices.py approve <code> --name <name> --role <admin or user>`. Silent answers with the parts that the role gets. The Agents tab is there only for `admin`. For each sign-in the phone signs a fresh number and gets a session for an hour. An app update keeps the key, a new installation or clearing the app's data makes another one. The Home API keeps the devices and their roles, and passes the chat on to the agents. [Sign-in](https://github.com/HomeSmartMesh/home-automation/blob/main/home-api/README.md#devices-and-notifications), [calls of the chat](https://github.com/VectorMind/agent-runner/blob/main/api.md)

When an agent has finished, Silent sends a notification through Firebase Cloud Messaging, with the question and the start of the answer. It arrives anywhere, without the VPN, and the owner accepts that Google sees this text. A tap opens the chat, which needs a way to Silent. No notification appears for the chat on the screen, and opening a chat removes its notification. The app asks for Android's notification permission on the Agents tab after the approval. The build reads the owner's `android/app/google-services.json`, which Git ignores. Without that file the app builds and runs without notifications.

Silent notifies each warning of the home once, and sends no notification of any kind outside 9:00 to 21:00. While the app is open, a warning only shows a dot, no notification. The state of the home carries the number of unread warnings, and opening their list marks them as read. The Home API decides which batteries need attention, for the Batteries page and for the warnings. [Rules and table of the warnings](https://github.com/HomeSmartMesh/home-automation/blob/main/alerts/README.md)

The app requests Android 17's `ACCESS_LOCAL_NETWORK` runtime permission when the user connects to Silent. On Android 13 the same HTTPS client needs the normal `INTERNET` permission. Show a distinct state for denied or revoked LAN access and allow the user to retry or open settings. A dialog explains the missing permission when the app opens. It leads to Android's prompt, or to the app's settings page once Android no longer shows the prompt. The Android SDK version is independent of the shared API version. [Android 17 SDK](https://developer.android.com/about/versions/17/setup-sdk) · [Local network permission](https://developer.android.com/privacy-and-security/local-network-permission)

Silent sends its newest version of the app with every state, at home or over the VPN. A newer version shows as a banner above the bottom row, without a notification or a dialog. Once hidden, only a dot stays on About. The app downloads it on a tap, goes on after a dropout, checks its size and SHA-256 and hands it to Android's installer, which asks for confirmation. Android needs the permission to install apps once for the Home App. [Plan](../plans/2026-12/27/in-app-updates/plan.md)

Keep the application ID stable after the first distributed build. Increase `versionCode` for updates and record the `versionName`, source commit, and compatible backend API version. Keep signing keys and credentials outside Git. Installation and updates must work without enabling developer options on the tablet or primary phone. [Android app signing](https://developer.android.com/studio/publish/app-signing)

See the [Android platform and first rollout packet](../plans/2026-12/09/android-first-rollout/plan.md) for channel options, setup decisions, and device checks.

## Visual style

The [UI design](ui-design.md) page defines the colours, layout, rows, expanding, switches and charts that every screen uses.
