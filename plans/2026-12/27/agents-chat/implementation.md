Status: Open

# Implementation

- `AgentChat.kt` holds the calls and the state of the tab, `AgentsScreen.kt` the screen. The tab refreshes every second during a job and every 15 seconds otherwise, only while it is visible.
- The tab bar has five tabs. Their labels use their own layout, since the margins of the stock one leave no room on a phone.
- The gateway on Silent serves `/api/agents/v1/` to VPN addresses and adds the key of the service itself. See `home-api/README.md` in Home Automation.

## Checks

| Check | Result |
| --- | --- |
| Unit tests | 36 passed on 2026-12-27 on Silent, four of them new |
| Screens drawn by a temporary test against a stand-in service | New chat, picker, answer, follow-up, stop and list on 2026-12-27, at 384 dp. Tabs also at font scale 1.3 |
| Gateway | 200 from the VPN and 404 from the home subnet on 2026-12-27 |
| Release | 0.14.0 (44) built on Silent at `df01806` and uploaded as `HomeApp.apk` on 2026-12-27. APK SHA-256 `59eca44dd4ba19bee172e20a4c40ebcc065d8bd10c01f557d12fc1cff5a69149`, same signer as 0.13.0 |
| Phone | Waiting for the owner |
