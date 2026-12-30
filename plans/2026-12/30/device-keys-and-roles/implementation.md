Status: Step 1 is live since 2026-12-30. The second phone is left

# Device keys and roles, implementation and checks

## State on 2026-12-30

| Part | State |
| --- | --- |
| Home API with two entrances, hardware check and `roles.json` | On `main` of Home Automation at `e72c0c1` and running on Silent. [How it works](https://github.com/HomeSmartMesh/home-automation/blob/main/home-api/README.md) |
| Gateway | Since 2026-12-30, 17:54, other devices get to port 8078 and need an approved key. App 0.21.0 is locked out, as the owner agreed. The way back is `~/.config/home-automation-api/Caddyfile.before-device-keys` on Silent |
| `agents devices` on Silent | Lists to approve a waiting phone, change a role or remove a phone. Home Automation `493a260`, agent-runner `75d3ce6` |
| App | 0.22.0 (54), built on Silent at `aa6df55`, offered to the installed app and uploaded as `HomeApp.apk` on 2026-12-30. The owner reports that it works on the phone |
| Owner's phone | Approved as `s24` with `admin` on 2026-12-30. Silent accepted its key as made in StrongBox, the separate security chip. The old entry `phone` is removed |

## What is left

1. The owner opens the app on the phone after the switch and confirms that it still works, at home and away, and the watch too.
2. Install the app on the second phone from Drive. Run `agents devices` and pick it with the role `user`.
3. The approval page of 0.22.0 still shows the long old command, which works too. The next version shows `agents devices`.

Way back for the server: the files in `~/.local/share/home-automation-api/before-lighting.iPV7wKWz`, and the device list as it was in `~/.config/home-automation-api/state.before-device-keys.db`.

## Checks on 2026-12-30

| Check | Result |
| --- | --- |
| Unit tests on Linux | Home API 144 passed. App 59 passed |
| New gateway file with a real Caddy on test ports | Without a key: state, lights, version and APK 401, also with forged address headers. Changed paths gave only 401 or 404. `user`: home and APK 200, agents 403. `admin`: agents 200. Removed device: 401 at the next request |
| Proof of hardware with Google's published samples | Accepted: Pixel and Sony phones, processor and StrongBox. Refused: two unlocked phones and one certificate that isn't from Google. Two samples weren't checked, because their download failed |
| App on an emulator, against the new entrance with sample data | The emulator's key is refused, because it has no secure hardware. With a test server that accepts it: the code, then as `user` no Agents tab and no dot on Health, after removal the approval page again, as `admin` the Agents tab and the dot. The approval page fits at font scale 1.3. The test found a crash at the first start, which is fixed |
| Live on Silent after the installation | Port 8077 and the gateway answer as before. Port 8078 refuses everything except the sign-in. The 3D view and `monitor/check.py` get their data |
| Live gateway after the switch | Without a key: state, health, lights, agents, version and APK 401, also with a forged address header. The sign-in answers. Port 8077, the 3D view and `monitor/check.py` work |
| `agents devices` | Tested in a real terminal on Linux with test phones. On Silent it lists the owner's phone. 146 tests of the Home API and 31 of agent-runner pass |
| Not checked | The owner's phone and the watch after the switch |

## Before the change, 2026-12-30

| Check | Result |
| --- | --- |
| Live gateway without a key | State of the home 200, agents 401. No shared write token is set |
| Other ways in | From a PC on the home network or VPN, the broker, the web pages, Zigbee2MQTT, Home MCP and Grafana accept connections. The broker's configuration allows anonymous clients. Grafana answers without a sign-in. No command was sent to any of them |
| Not checked | Firewall rules, which need administrator rights, port forwarding in the router, and whether the guest Wi-Fi is separated |
