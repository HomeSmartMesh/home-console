# Home Console Android

The heating screen uses stateless requests to `/api/home/v1/` while visible. It checks server health, reads the current zone, and submits a target only when the user taps Apply. Silent confirms the target through device feedback. The app cancels polling in the background and refreshes on return.

Open this directory in Android Studio or use its checked-in Gradle 9.6.0 wrapper. Use Android Studio's bundled Java and installed Android SDK 37. The app builds with minimum API 33 and target API 37. The debug application ID is `io.github.homesmartmesh.homeconsole.debug`.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleDebug :app:installDebug
```

For the debug fixture, start `python tools/fixture.py` from this directory. In another terminal, run `adb reverse tcp:8077 tcp:8077` and install with `.\gradlew.bat -PhomeConsoleOrigin=http://127.0.0.1:8077 :app:installDebug`. Open the app, change the draft target, then tap **Apply target** to see a delayed confirmation. Stop the fixture and remove the tunnel with `adb reverse --remove tcp:8077`. Release builds accept HTTPS only.

The build defaults to `https://10.0.0.91`. Override it at build time with `-PhomeConsoleOrigin=<HTTPS origin>` when testing a different listener. Android 17 asks for local network permission on connection. The real endpoint requires its own trusted certificate and commissioning. For a private-CA debug build, pass `-PhomeConsoleDebugResDir=<absolute path>` pointing to an external debug resource directory. Supply `xml/network_security_config.xml` scoped to the test host and the public CA certificate under `raw/`. Keep the signing key outside the APK. The regular debug resource set is used when the property is omitted.
