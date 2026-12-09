# Android platform and first rollout

Opened 2026-12-09. Status: open.

## Outcome

Verify one Android build on the Galaxy Tab S7+ and Galaxy S24+ with the light and heating workflows. Establish an install and update path that works over Wi-Fi with developer options disabled on both devices. See the [Android platform specification](../../../../specification/android.md).

## Distribution options

| Channel | How it works | Trade-off |
| --- | --- | --- |
| Google Play internal testing | Upload a signed AAB in Play Console, allowlist tester Google accounts, and open the opt-in link using those accounts on the devices. Install and update through the Play Store. | Preferred for regular use. An ordinary Google account suffices for testers. The uploader needs a Play Console developer account and its registration and verification. |
| Direct signed APK | Place an APK in trusted storage and open it on either device over Wi-Fi. Allow the chosen installer to install unknown apps. | Useful for an early private build without a Play account. Fresh APKs have to be installed manually. Samsung Auto Blocker can block this path where supported and enabled. |
| Android Studio / ADB | Run to an emulator or temporarily pair a physical device over Wi-Fi or USB for logs and rapid iteration. | Physical device installation through ADB requires Developer options and the appropriate debugging setting. Use the emulator or the optional Galaxy A16 if needed. |

Google Play's closed-test requirement for eligible new personal accounts applies to requesting production access. The internal test can be used without a public rollout. A new Play Console account has a one-time US$25 registration fee. Personal-account verification may require the Play Console app on a physical Android device. [Play internal testing](https://support.google.com/googleplay/android-developer/answer/9845334) · [Production access requirements](https://support.google.com/googleplay/android-developer/answer/14151465) · [Play Console registration](https://support.google.com/googleplay/android-developer/answer/6112435) · [Device verification](https://support.google.com/googleplay/android-developer/answer/14316361)

If distributing an early APK and later switching to Play, decide signing before the first install. Android requires signing continuity for in-place updates. Use a distinct test application ID for disposable APKs or arrange for the Play distribution signing key to match the direct distribution key. The Play upload key alone does not establish that match. [Android app signing](https://developer.android.com/studio/publish/app-signing)

[Samsung install settings](https://www.samsung.com/us/support/troubleshoot/TSG10001914/) · [USB and wireless debugging](https://developer.android.com/studio/run/device)

## Work and exit checks

- Choose the production application ID and channel before creating a release signing identity. Document the keys' owners and recovery process without recording the keys themselves.
- Pin the Android build tools, Gradle wrapper, dependencies, and SDK levels in the Android implementation. Record source commit and compatible `/api/home/v1/` contract for each build.
- Install and update the same build lineage on the tablet and primary phone with developer options disabled. On the tablet, check portrait, landscape, split-screen, and returning to the same selected control after resize.
- Confirm each device can resolve Silent and trust its HTTPS certificate. Use the chosen LAN access policy. If a control credential is introduced, store it securely on-device. Test allowing, denying, and revoking local-network permission on Android 17.
- Verify confirmed light and heating state plus reconnect after closing the app. Use a test backend or read-only Silent access until live control commissioning is complete. Watch integration and Thread radio recovery are outside this work package.

See [implementation and device results](implementation.md) for the first debug build and remaining checks.
