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

**About** in the bottom row shows the version of the app and its updates. **Services** shows the state of the services and opens the web pages of the other tools.


## Build on silent

Since 2026-12-24, release builds are made on the home server silent, not on a Windows PC. Everything is in `~/android` there: `env.sh`, `jdk` (Amazon Corretto 21), `sdk`, a checkout in `home-console`, and the public CA resources in `home-console-res`.

```sh
UPLOAD=no ~/android/build-home-console.sh
```

This runs the unit tests and builds the signed release APK. A first build took 13 minutes. Without `UPLOAD=no`, the script also offers the build to the installed app ([publish_release.py](silent/publish_release.py)) and uploads it as `HomeApp.apk` to the owner's private Google Drive folder `Projects/home-automation/home-app`. Since 0.14.0 every upload replaces that one file. The files of older versions beside it, up to `HomeApp-0.13.0.apk`, stay untouched.

- **The signing key is `~/.android/debug.keystore` on silent.** Never create it again and never commit it. The app updates in place only when it is signed with the same key. Its certificate SHA-256 is `43b052d6…0a03`. Builds up to 0.12.0 had another key.
- **Improvements accumulate.** The owner says when a new version is deployed. Until then, build with `UPLOAD=no` and leave the version unchanged.
- **At a deployment**, raise `versionCode` and `versionName`, build with the upload, and record the installed build in the [shared phone record](https://github.com/VectorMind/electro-context/blob/main/projects/home-automation/phone-test-deployment.md).

**Notifications** need `android/app/google-services.json` in the checkout on silent. It belongs to the owner's Firebase project and can be downloaded again in the Firebase console, under the project settings of the Android app. The build works without it, but then the app gets no notifications. The secret key for sending is on silent, [listed with the other places](../specification/deployment.md#where-things-are).

**The built-in connection** away from home is a Go library in [tunnel](tunnel), with WireGuard's own Go code. `tunnel/build.sh` tests it and builds it into `app/src/main/jniLibs`, which Git ignores. It needs Go 1.27.5 in `~/android/go` and the Android NDK r30 in `~/android/sdk/ndk/android-ndk-r30`, both unpacked from the official downloads of go.dev and Google. An app built without the library works, but needs Android's VPN away from home.

### Look at screens without a phone

Silent has no emulator. A temporary Robolectric test can draw the real screens as images. Use a copy of the repository, so that the test and its dependencies never reach Git.

- Add `org.robolectric:robolectric:4.16.1`, `androidx.compose.ui:ui-test-junit4` and `androidx.compose.ui:ui-test-manifest` to the copy, and set `testOptions { unitTests.isIncludeAndroidResources = true }`.
- Annotate the test with `@GraphicsMode(GraphicsMode.Mode.NATIVE)` and `@Config(sdk = [35], qualifiers = "w384dp-h780dp-xhdpi")`, which matches the S24+. Save `onRoot().captureToImage()` as PNG.
- Check font scales 1.0 and 1.3. Remove the copy afterwards.

The secure hardware key and notifications through Google can only be tried on the phone.

## Shared test phone

Home history and the Wear OS proof of concept share the user's handset. Take the shared test lease before ADB, installation, fixture changes or physical testing on that handset or its paired watch. Update the same record with the installed build before handing the device off. [Shared deployment and exclusive lease](https://github.com/VectorMind/electro-context/blob/main/projects/home-automation/phone-test-deployment.md)

## Install a LAN test build on another phone

Build the single debug APK with the scoped Silent CA resource configuration above. Share that APK privately.
On the phone, download it, open it from My Files, and grant the installer permission for that source if prompted.
Samsung Auto Blocker may need to be temporarily switched off for the install. Restore the previous installation
settings afterwards. Open Home Console on the home Wi-Fi, or anywhere with the WireGuard VPN to the home network connected. USB debugging and a system-wide CA install are unnecessary.
The app's minimum version is Android 13. For updates, use the same package name and signing key.

The debug footer also has a Batteries preview with sample data. Attention first and By room show the same sample devices.
