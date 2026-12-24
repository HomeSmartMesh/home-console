# Home Console Android

Home Console reads state and submits user commands through Silent's versioned HTTPS API. Reachability is shown separately from individual readings. Polling stops in the background and refreshes on return.

Open this directory in Android Studio or use its checked-in Gradle 9.6.0 wrapper. Use Android Studio's bundled Java and installed Android SDK 37. The app builds with minimum API 33 and target API 37. The debug application ID is `io.github.homesmartmesh.homeconsole.debug`.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:installDebug
```

For the debug fixture, start `python tools/fixture.py` from this directory. In another terminal, run `adb reverse tcp:8077 tcp:8077` and install with `.\gradlew.bat -PhomeConsoleOrigin=http://127.0.0.1:8077 :app:installDebug`. Open the app and check the Heating and Lights tabs for fresh, aged, and unknown readings. Stop the fixture and remove the tunnel with `adb reverse --remove tcp:8077`. Release builds accept HTTPS only.

The build defaults to `https://10.0.0.91:8443`. Override it at build time with `-PhomeConsoleOrigin=<HTTPS origin>` when testing a different listener. Android 17 asks for local network permission on connection. The real endpoint requires its own trusted certificate and commissioning. For a private-CA debug build, pass `-PhomeConsoleDebugResDir=<absolute path>` pointing to an external debug resource directory. Run `python tools/prepare_lan_ca.py <public-root.crt> 10.0.0.91 <absolute path> --debug` to prepare the scoped debug resources. For a release, omit `--debug` and use `-PhomeConsoleReleaseResDir=<absolute path>`. Keep the signing key outside the APK. The regular debug resource set is used when the property is omitted.

In a debug build connected to Silent, tap **Services** in the footer and switch between **List** and **Grid**. The Home API, MQTT broker, and Hue Bridge use the existing health and state responses. The four LAN tool shortcuts open their existing HTTP pages in the browser. The Services entry is available in debug builds.


## Shared test phone

Home history and the Wear OS proof of concept share the user's handset. Take the shared test lease before ADB, installation, fixture changes or physical testing on that handset or its paired watch. Update the same record with the installed build before handing the device off. [Shared deployment and exclusive lease](https://github.com/VectorMind/electro-context/blob/main/projects/home-automation/phone-test-deployment.md)

## Install a LAN test build on another phone

Build the single debug APK with the scoped Silent CA resource configuration above. Share that APK privately.
On the phone, download it, open it from My Files, and grant the installer permission for that source if prompted.
Samsung Auto Blocker may need to be temporarily switched off for the install. Restore the previous installation
settings afterwards. Open Home Console on the home Wi-Fi, or anywhere with the WireGuard VPN to the home network connected. USB debugging and a system-wide CA install are unnecessary.
The app's minimum version is Android 13. For updates, use the same package name and signing key.

The debug footer also has a Batteries preview with sample data. Attention first and By room show the same sample devices.
