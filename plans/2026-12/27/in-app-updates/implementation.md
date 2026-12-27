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

## Still to do

- Copy the gateway configuration on Silent and restart the gateway.
- Link `~/android/build-home-console.sh` and `~/android/upload-home-console.sh` to the ones in `android/silent/`.
- Raise the version, build and release. The phone gets this first version from Drive.
- Release one more version and install it from inside the app. Android's own window can only be tried on the phone.

## Known for later

Google plans to require verified developers for apps installed outside its store, worldwide from 2027. It offers a free account for hobby use on up to 20 devices, and an advanced way for owners of a phone. No date for Germany was found on 2026-12-27. [Android developer verification](https://developer.android.com/developer-verification)
