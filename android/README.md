# Home Console Android

The first debug build reads the light and heating snapshot and foreground event stream from `/api/home/v1/`. The server form takes an HTTPS origin. LAN testing needs no login. Device commands are outside this first example.

Open this directory in Android Studio or use its checked-in Gradle 9.6.0 wrapper. Use Android Studio's bundled Java and installed Android SDK 37. The app builds with minimum API 33 and target API 37. The debug application ID is `io.github.homesmartmesh.homeconsole.debug`.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleDebug :app:installDebug
```

For the debug fixture, start `python tools/fixture.py` from this directory. In another terminal, run `adb reverse tcp:8077 tcp:8077` with the authorized phone attached. Open Home Console on the phone and tap **Use USB test server**. The fixture changes the light from off to on and the measured temperature from 19.5 to 20.5 °C after 12 seconds. The target stays at 21 °C. Stop the fixture and remove the tunnel with `adb reverse --remove tcp:8077`. Release builds accept HTTPS only.

For Silent, enter the HTTPS origin configured by the owning backend service. Android 17 asks for local network permission on connection. The real endpoint requires its own trusted certificate and commissioning. For a private-CA debug build, pass `-PhomeConsoleDebugResDir=<absolute path>` pointing to an external debug resource directory. Supply `xml/network_security_config.xml` scoped to the test host and the public CA certificate under `raw/`. Keep the signing key outside the APK. The regular debug resource set is used when the property is omitted.
