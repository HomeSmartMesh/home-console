# Android platform and distribution

Proposed compatibility baseline for Home Console.

| Setting | Proposal |
| --- | --- |
| Minimum OS | Android 13, `minSdk = 33` |
| Compile and target | Android 17, `compileSdk = 37` and `targetSdk = 37` |
| UI | One Kotlin and Jetpack Compose app using Material 3 Adaptive window size classes |
| Backend | Shared Silent HTTPS API at `/api/home/v1/`, with health, snapshots and commands |
| Primary release route | Signed Android App Bundle through an account-restricted Google Play internal test |

| Device | Role |
| --- | --- |
| Galaxy Tab S7+, Android 13 / One UI 5.1.1 | Required. Core light and heating controls in portrait, landscape, and split-screen. |
| Galaxy S24+, Android 17 / One UI 9.0 | Primary phone. Full supported feature set and Android 17 behavior checks. |
| Galaxy A16 | Best effort on a compatible OS. Check its installed Android version when testing. Advanced features may be omitted. |

Compact windows show one pane and navigation suited to the available space. Expanded windows can show a list of controls and the selected light or heating details side by side. Keep the current selection on rotation and resize. Use the same state and command interfaces in both layouts. [Compose adaptive layouts](https://developer.android.com/develop/adaptive-apps/guides/get-started-with-adaptive-apps)

The heating screen checks Silent automatically, polls snapshots while visible, and refreshes on return. It performs no scheduled reads in the background. Server reachability and reading freshness are displayed separately. Configure the origin at build time.

The app requests Android 17's `ACCESS_LOCAL_NETWORK` runtime permission when the user connects to Silent. On Android 13 the same HTTPS client needs the normal `INTERNET` permission. Show a distinct state for denied or revoked LAN access and allow the user to retry or open settings. The Android SDK version is independent of the shared API version. [Android 17 SDK](https://developer.android.com/about/versions/17/setup-sdk) · [Local network permission](https://developer.android.com/privacy-and-security/local-network-permission)

Keep the application ID stable after the first distributed build. Increase `versionCode` for updates and record the `versionName`, source commit, and compatible backend API version. Keep signing keys and credentials outside Git. Installation and updates must work without enabling developer options on the tablet or primary phone. [Android app signing](https://developer.android.com/studio/publish/app-signing)

See the [Android platform and first rollout packet](../plans/2026-12/09/android-first-rollout/plan.md) for channel options, setup decisions, and device checks.

## Visual style

The app uses the Slate blue theme defined in `Style.kt`. Every screen draws from its colour tokens and shared components, so new screens should use them too:

- **Theme colours.** The accent is slate blue (`#3A5878`) on a light grey-blue screen (`#F2F4F6`) with white cards. Material's default purple and the earlier greens are not used.
- **Fixed-meaning colours.** These keep their meaning on every screen:
  - Green dot: a fresh reading.
  - Grey dot: a stale or unverified reading.
  - Yellow: a light or relay that is on.
  - Blue: humidity.
  - Red: temperature.
  - Other charts use the default chart colour.
- **Layout.** Screen margins are 16 dp and the gap between cards is 8 dp. Cards have 12 dp padding, a 12 dp radius and a 1 dp shadow, with no border. Rooms or groups that contain several cards get a muted section title above them, not a framed header band.
- **Rows.** Each row reads in this order:
  1. A bare 24 dp icon.
  2. The name, in sentence case.
  3. The freshness dot, and its age when the reading is old.
  4. The values, each followed by a smaller muted unit.
  5. The switch, where there is one.
  6. A chevron as the last element.
- **Expanding.** The chevron is the only expand marker. It points down when the row is closed and turns to point up when it is open. Expanded content sits in a tinted inset (`#EEF2F6`) inside the same card.
- **Switches.** There is one switch, `HomeSwitch`. A switch the user can change has a raised knob with a shadow. A read-only switch, for example a relay without control or a feed that is unavailable, has a flat, pale knob that still shows on or off. It has no lock icon and no dashes.
- **Sliders.** Sliders keep a visible thumb marker so that it is clear they can be adjusted.
- **Segmented buttons.** These show no check mark.
