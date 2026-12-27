Status: Open

# Implementation

- `AppUpdate.kt` holds the check, the download into Android's installer, its reports and the card on the Services page. The bottom row shows a dot beside the version.
- `android/silent/` has the build and upload scripts, which existed only on Silent before, and `publish_release.py`.
- The gateway path is in Home Automation, `home-api/user/silent.Caddyfile`.

## Checks

| Check | Result |
| --- | --- |
| Unit tests | 41 passed on 2026-12-27 on Silent, two of them new: the copy accepts only the announced size and SHA-256 |
| Publishing and gateway path | On 2026-12-27 on Silent, with a second Caddy on loopback and the 0.17.0 APK under the number 48: `version.json` and the APK are served, a folder listing and paths outside the folder give 404, and publishing an older version is refused |
| Flow in the app | A temporary test on 2026-12-27 used that server: check, missing permission, download, hash check, handover to a simulated installer and a failure report. Card drawn at 384 dp and font scales 1.0 and 1.3. The link in the bottom row wasn't drawn |
| Gateway on Silent | Restarted with the new path on 2026-12-27. Home API and agents answer as before, and `version.json` is served over HTTPS. The previous configuration is beside it as `Caddyfile.before-app-updates` |
| Release | 0.18.0 (48) built on Silent at `8b6dea5` on 2026-12-27, 41 unit tests passed. Uploaded as `HomeApp.apk`, replacing 0.17.0, and published on Silent. APK SHA-256 `596dc675c61a885096e151f735df6f6159f1fa9ae8ca4a0bd8fbf4ba573eb71b`, same signer |

## Still to do

- The owner installs 0.18.0 from Drive.
- The owner picks one of three mocks: A, a dot that opens an About panel above the bottom row. B, an About section only inside Services. C, a dot that leads to an About page. All have "Hide this version".
- Build the chosen look, release it as 0.18.1 and install it from inside the app. Android's own window can only be tried on the phone.

## Known for later

Google plans to require verified developers for apps installed outside its store, worldwide from 2027. It offers a free account for hobby use on up to 20 devices, and an advanced way for owners of a phone. No date for Germany was found on 2026-12-27. [Android developer verification](https://developer.android.com/developer-verification)
