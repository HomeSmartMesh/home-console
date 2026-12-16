# Home Console for Wear OS

Proposed proof of concept, 2026-12-13. The Android project will contain the phone app in `:app` and the watch companion in `:wear`. Each produces a separate APK. The proof of concept covers the user's phone and Galaxy Watch4 44 mm on One UI 8 Watch and Wear OS 6. The second phone and Watch5 are deferred until the proof of concept is complete. The watch requires Home Console on its paired Android phone. The initial read-only phone relay and watch build are available for the local fixture. Live-device verification and switching are pending. [Proof-of-concept plan](../plans/2026-12/13/watch-office-light/plan.md)

## What the proof of concept does

The initial watch build shows the reported state of **Office main** and offers **Refresh**. After the read-only exchange is verified on the Watch4, the next phase adds explicit **On** and **Off** actions. The phone relays requests to Silent through the existing Home API. An action stays pending until the phone returns the command outcome. Display confirmed, unconfirmed, or unavailable as appropriate. If the result is lost, refresh the reported state before another action. [Home API lighting contract](https://github.com/HomeSmartMesh/home-automation/tree/main/home-api)

Wear OS Data Layer handles the watch-to-phone hop. It uses Bluetooth when connected and can automatically fall back over Wi-Fi or LTE via Google's end-to-end encrypted relay. The phone still needs access to Silent. The proof of concept will assess the standard fallback before considering a custom LAN connection to the phone. [Data Layer routing](https://developer.android.com/training/wearables/data/overview)

## Install and test on the user's phone and Watch4

Before using ADB or starting a physical test, take the shared phone-test lease in the Electro Context checkout. Check the current handoff and fixture state. Use the isolated Watch preview package for the shared test phone so the existing Home Console installs can coexist. [Shared phone deployment record and lease](https://github.com/VectorMind/electro-context/blob/main/projects/home-automation/phone-test-deployment.md)

1. **Install the Home Console phone debug APK first.** Use the LAN build that includes Silent's scoped CA. Open it on home Wi-Fi, grant local network access if prompted, and check that **Lights → Office → office main** shows a live state and offers control. See the [LAN test build instructions](../android/README.md#install-a-lan-test-build-on-another-phone).
2. **Install the matching watch debug APK.** Use a Windows PC with Android SDK Platform Tools and the watch on the same Wi-Fi network. On the watch, tap **Settings → About watch → Software → Software version** five times. In **Developer options**, turn on **ADB debugging** and **Wireless debugging** and approve the network. Select **Pair new device**. Use the IP and pairing port shown there with `adb pair` and enter the code on the PC. Return to the main Wireless debugging screen for the usually different connection port. [Samsung Galaxy Watch instructions](https://developer.samsung.com/health/sensor/guide/connect-watch.html) · [Android wireless debugging](https://developer.android.com/training/wearables/get-started/debug-wifi)
3. In PowerShell, substitute the watch addresses and your APK path. ADB stays on the PC. Pair once per watch and reconnect as needed using the current connection address.

   ```powershell
   adb pair WATCH_IP:PAIRING_PORT
   adb connect WATCH_IP:CONNECTION_PORT
   adb devices -l
   adb -s WATCH_IP:CONNECTION_PORT install -r .\path\to\wear-debug.apk
   ```

4. Open **Home Console** on the watch. Check the reported state with the app outside the phone foreground. Lock the phone and tap **Refresh** on the watch. Once switching is available, repeat with **On** and **Off** and compare the lamp and watch state. See the [test matrix](#test-matrix) for the Bluetooth and fallback cases.

An APK update with the same application ID and signing key can reuse `install -r` and keep app data. Watch-only UI changes only need the watch APK. Install both updated APKs when changing the relay protocol. [ADB commands](https://developer.android.com/tools/adb)

## Developer build and debugging

Open [android/](../android/) in Android Studio and use the SDK and Java setup in the [Android build guide](../android/README.md). Use Wear OS Compose for the one-screen `:wear` app. Declare the watch hardware feature and mark the watch app as non-standalone. Keep the application ID aligned with `:app` for each variant. Both APKs need the same application ID and signing certificate. The default debug ID is `io.github.homesmartmesh.homeconsole.debug`. For the shared test phone, pass `-PhomeConsoleDebugIdSuffix=.watchpreview` to build both APKs with the isolated `io.github.homesmartmesh.homeconsole.watchpreview` ID. Build the pair with the same debug keystore. [Wear OS packaging](https://developer.android.com/training/wearables/packaging) · [Data Layer identity requirements](https://developer.android.com/training/wearables/data/overview)

Build from `android/`. Substitute the scoped debug resources prepared using the Android build guide. The phone APK normally lands in `app/build/outputs/apk/debug/` and the watch APK in `wear/build/outputs/apk/debug/`.

```powershell
.\gradlew.bat '-PhomeConsoleDebugIdSuffix=.watchpreview' "-PhomeConsoleDebugResDir=C:\path\to\silent-debug-res" :app:assembleDebug :wear:assembleDebug
adb devices -l
adb -s PHONE_SERIAL install -r .\app\build\outputs\apk\debug\app-debug.apk
adb -s WATCH_IP:CONNECTION_PORT install -r .\wear\build\outputs\apk\debug\wear-debug.apk
```

The phone can use USB or wireless ADB. In Android Studio, create or select the `app` and `wear` run configurations and target the appropriate device. Open a Logcat tab for each device and filter by the debug package. Filter Logcat on the `HomeConsoleWatch` tag to see whether the phone was nearby at discovery, whether it received the request, and whether the watch got a response. Keep secrets and full payloads out of logs. For the Bluetooth-only test, switch off the watch's Wi-Fi and any mobile data after installation. Wireless ADB will disconnect. Collect retained logs after reconnecting and record the time of each action so the phone and watch logs can be matched.

### Relay implementation

1. Advertise a phone-only relay capability. On the watch, use `CapabilityClient` to find the reachable phone that supports it. Prefer a nearby instance when resolving the paired phone and permit a reachable non-nearby node so the managed fallback can work. Handle missing or ambiguous phone selection explicitly. [Capability discovery](https://developer.android.com/training/wearables/data/discover-devices)
2. Use `MessageClient.sendRequest()` and a narrowly scoped phone `WearableListenerService` for the request and response. Start with a read-only state request and verify it with the phone backgrounded. Add explicit desired On/Off requests with a correlation ID. The phone owns the target mapping and accepts only the Office main state and switch operations. [MessageClient reference](https://developers.google.com/android/reference/com/google/android/gms/wearable/MessageClient) · [Phone listener reference](https://developers.google.com/android/reference/com/google/android/gms/wearable/WearableListenerService)
3. Reuse `HomeApi` and the existing phone network and TLS configuration. Check live availability and writability, then use the existing lighting path with scope `light`, ID `hue:27`, field `on` and a Boolean value. Treat an empty result or a result without confirmation as unconfirmed. Bound request handling and use a fresh state read to reconcile an ambiguous response. Send writes only for fresh user actions and avoid automatic replay after a timeout or reconnect.
4. For repeatable development, `tools/fixture.py` hosts state and lighting commands and uses the same Office main ID (`hue:27`) as the live build. Run the fixture on the PC and use the debug origin and `adb -s PHONE_SERIAL reverse tcp:8077 tcp:8077` on the **phone**. The watch still uses Data Layer. Use the LAN build for the final test with the real lamp. [Fixture setup](../android/README.md)

### Test matrix

| Case | Expected result |
| --- | --- |
| Read state with the relay installed and the phone app backgrounded | Watch gets the current Office main state through the phone. |
| Bluetooth in range, watch Wi-Fi and any LTE off, phone locked after first unlock | On and Off affect only Office main. The watch shows confirmation only after Silent confirms. |
| Phone locked and idle for a while, in its usual room | Repeat both actions on the user's Watch4. Record confirmation times and where Bluetooth stops working. |
| Bluetooth off on the watch, watch on Wi-Fi with internet, phone still online and able to reach Silent | Rediscover the relay and attempt both actions. A confirmed result with Bluetooth off verifies the managed fallback under those conditions. Record time to reconnect and command latency. |
| Phone reachable, Silent unreachable | The watch reports that Silent is unavailable or that the change is unconfirmed. |
| Phone relay unreachable | The watch reports the phone is unavailable or times out. Reconnection does not replay a pending gesture. |
| Phone freshly rebooted, before and after first unlock | Record behavior before unlock. Verify that the relay works again after first unlock. |

Record the watch model, phone model and OS, connection conditions, observed lamp state, and elapsed time. Update the shared phone deployment record with the installed APK identities before releasing the lease.

### If discovery or installation fails

- **ADB cannot see the watch.** Check both devices are on the same network with peer-to-peer access, check `adb devices -l`, and reconnect using the current connection port. The pairing port is used only by `adb pair`. [Wireless ADB troubleshooting](https://developer.android.com/training/wearables/get-started/debug-wifi)
- **The watch cannot find the companion.** Open the phone app once after install. Check the actual target devices, matching application IDs and signing certificates, the phone capability declaration, and the request path in the listener filter.
- **The phone receives a request but the light does not respond.** Inspect the phone's Silent reachability, certificate and local network access, and verify that the individual Office main control works from the phone's Lights panel. Compare the returned command status with the reported light state.
