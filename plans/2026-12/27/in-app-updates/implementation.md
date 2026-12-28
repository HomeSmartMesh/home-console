Status: Open

# Implementation

- `AppUpdate.kt` holds the version from Silent, the download into Android's installer, its reports, the banner and the About page. 0.18.0 still had its own check on the Services page.
- `home-api/app_release.py` in Home Automation adds `app` to `/state`.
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
| Failed checks in 0.18.0 | The owner saw the check fail several times on 2026-12-27. The likely cause is packet loss: from the owner's PC 3 of 15 pings to Silent were lost and one connection took 16 seconds, and the check gave up after 3 seconds. Not measured on the phone |
| Version with every state | Live on Silent since 2026-12-27, Home Automation `fb1a106`. All 14 test files of the Home API pass |
| Banner, About and Batteries in Health | 43 unit tests passed on 2026-12-27 on Silent, with a download that continues after dropouts. A temporary test ran the whole screen against the live Home API: banner after the first pull, dot after Hide, About, Health and Batteries, drawn at 384 dp and font scales 1.0 and 1.3 |
| Releases | 2026-12-27, both built on Silent with 43 unit tests passed and the same signer. 0.19.0 (50) at `c914bef`, uploaded as `HomeApp.apk`, SHA-256 `ebd88612f2cc9596a128235a08eaf14ca38ca1af0f5db37115ccbe929b9de99f`. 0.19.1 (51) at `16c5ce4`, only on Silent and named in `/state`, SHA-256 `8c7478f683f8cb51ca60cff81112468904573f27a9da2e54d1906aab04f226f2` |

## Still to do

- The first update from inside the app worked: the phone showed 0.19.1 on 2026-12-28, which was only on Silent.
- On 2026-12-28 the owner opened a notification of the agents on the phone with 0.21.0 and reported all good, so the phone's approval outlived the updates.
- A cancelled update that is started again hasn't been tried.

## Known for later

Google plans to require verified developers for apps installed outside its store, worldwide from 2027. It offers a free account for hobby use on up to 20 devices, and an advanced way for owners of a phone. No date for Germany was found on 2026-12-27. [Android developer verification](https://developer.android.com/developer-verification)
