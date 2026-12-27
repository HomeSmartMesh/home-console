Status: Open

# Implementation

- `AgentChat.kt` holds the calls and the state of the tab, `AgentsScreen.kt` the screen. The tab refreshes every second during a job and every 15 seconds otherwise, only while it is visible.
- `ReadChats` keeps on the phone which answers were opened. Chats from before the first start count as read.
- The tab bar has five tabs. Their labels use their own layout, since the margins of the stock one leave no room on a phone.
- The gateway on Silent serves `/api/agents/v1/` to VPN addresses and adds the key of the service itself. See `home-api/README.md` in Home Automation.

## Checks

| Check | Result |
| --- | --- |
| Unit tests | 36 passed on 2026-12-27 on Silent, four of them new |
| Screens drawn by a temporary test against a stand-in service | New chat, picker, answer, follow-up, stop and list on 2026-12-27, at 384 dp. Tabs also at font scale 1.3 |
| Gateway | 200 from the VPN and 404 from the home subnet on 2026-12-27 |
| Release | 0.14.0 (44) built on Silent at `df01806` and uploaded as `HomeApp.apk` on 2026-12-27. APK SHA-256 `59eca44dd4ba19bee172e20a4c40ebcc065d8bd10c01f557d12fc1cff5a69149`, same signer as 0.13.0 |
| Landing page and full-window chat, for 0.15.0 | 38 unit tests passed on 2026-12-27 on Silent. A temporary test against a stand-in service drew and used every screen at 384 dp and font scales 1.0 and 1.3, and checked that a chat hides the tabs and that back returns to them |
| Release | 0.15.0 (45) built on Silent at `630c688` and uploaded as `HomeApp.apk` on 2026-12-27, replacing 0.14.0. APK SHA-256 `c6ada2745fdf6d2a7b44194aeb7494124cc7aa9837651ba206ae15227b03dbfb`, same signer as 0.13.0 |
| Phone | Waiting for the owner |
