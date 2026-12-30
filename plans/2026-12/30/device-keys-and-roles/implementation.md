Status: Step 1 is built and tested. The new Home API runs on Silent. App 0.22.0 is released. The gateway isn't switched

# Device keys and roles, implementation and checks

## State on 2026-12-30

| Part | State |
| --- | --- |
| Home API with two entrances, hardware check and `roles.json` | On `main` of Home Automation at `e72c0c1` and running on Silent. [How it works](https://github.com/HomeSmartMesh/home-automation/blob/main/home-api/README.md) |
| Gateway | Still sends other devices to port 8077, which needs no key. The new file is `home-api/user/silent.Caddyfile` in Home Automation. The installed one is `~/.config/home-automation-api/Caddyfile` on Silent |
| App | 0.22.0 (54), built on Silent at `aa6df55`, offered to the installed app and uploaded as `HomeApp.apk` on 2026-12-30. Not confirmed on the phone yet |
| Owner's phone | Its key from 0.16.0 has no proof of hardware. It keeps working for the agents until the gateway is switched. The list on Silent marks it `old key, approve it again` |

## What is left

1. The owner updates the phone to 0.22.0.
2. The app shows a code. Approve it with `--role admin` under a new name, then remove the old entry `phone`.
3. **Ask the owner**, then install the new gateway file and reload `home-api-gateway.service`. This locks out 0.21.0.
4. Install the app on the second phone from Drive and approve it with `--role user`.

Way back for the server: the files in `~/.local/share/home-automation-api/before-lighting.iPV7wKWz`, and the device list as it was in `~/.config/home-automation-api/state.before-device-keys.db`.

## Checks on 2026-12-30

| Check | Result |
| --- | --- |
| Unit tests on Linux | Home API 144 passed. App 59 passed |
| New gateway file with a real Caddy on test ports | Without a key: state, lights, version and APK 401, also with forged address headers. Changed paths gave only 401 or 404. `user`: home and APK 200, agents 403. `admin`: agents 200. Removed device: 401 at the next request |
| Proof of hardware with Google's published samples | Accepted: Pixel and Sony phones, processor and StrongBox. Refused: two unlocked phones and one certificate that isn't from Google. Two samples weren't checked, because their download failed |
| App on an emulator, against the new entrance with sample data | The emulator's key is refused, because it has no secure hardware. With a test server that accepts it: the code, then as `user` no Agents tab and no dot on Health, after removal the approval page again, as `admin` the Agents tab and the dot. The approval page fits at font scale 1.3. The test found a crash at the first start, which is fixed |
| Live on Silent after the installation | Port 8077 and the gateway answer as before. Port 8078 refuses everything except the sign-in. The 3D view and `monitor/check.py` get their data |
| Not checked | Proof of hardware on the owner's phone, and the watch through an approved phone |

## Before the change, 2026-12-30

| Check | Result |
| --- | --- |
| Live gateway without a key | State of the home 200, agents 401. No shared write token is set |
| Other ways in | From a PC on the home network or VPN, the broker, the web pages, Zigbee2MQTT, Home MCP and Grafana accept connections. The broker's configuration allows anonymous clients. Grafana answers without a sign-in. No command was sent to any of them |
| Not checked | Firewall rules, which need administrator rights, port forwarding in the router, and whether the guest Wi-Fi is separated |
