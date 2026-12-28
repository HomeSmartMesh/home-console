Status: Closed

# Implementation

- `AgentChat.kt` holds the calls and the state of the tab, `AgentsScreen.kt` the screen. The tab refreshes every second during a job and every 15 seconds otherwise, only while it is visible.
- `ReadChats` keeps on the phone which answers were opened. Chats from before the first start count as read.
- The tab bar has five tabs. Their labels use their own layout, since the margins of the stock one leave no room on a phone.
- `DeviceKey.kt` makes the key and the code, `AgentApi` signs in. The version is in the bottom row and on the Services page.
- `Notifications.kt` gives the phone's Firebase token to the agent service, shows notifications while the app is open and opens the chat of a tapped one. `notify.py` in home-automation sends them since 2026-12-28, before that agent-runner did.
- The gateway on Silent serves `/api/agents/v1/` to the home subnet and the VPN, and the agent service checks the phone. See `home-api/README.md` in Home Automation.

## Checks

| Check | Result |
| --- | --- |
| Unit tests | 36 passed on 2026-12-27 on Silent, four of them new |
| Screens drawn by a temporary test against a stand-in service | New chat, picker, answer, follow-up, stop and list on 2026-12-27, at 384 dp. Tabs also at font scale 1.3 |
| Gateway | 200 from the VPN and 404 from the home subnet on 2026-12-27 |
| Release | 0.14.0 (44) built on Silent at `df01806` and uploaded as `HomeApp.apk` on 2026-12-27. APK SHA-256 `59eca44dd4ba19bee172e20a4c40ebcc065d8bd10c01f557d12fc1cff5a69149`, same signer as 0.13.0 |
| Landing page and full-window chat, for 0.15.0 | 38 unit tests passed on 2026-12-27 on Silent. A temporary test against a stand-in service drew and used every screen at 384 dp and font scales 1.0 and 1.3, and checked that a chat hides the tabs and that back returns to them |
| Release | 0.15.0 (45) built on Silent at `630c688` and uploaded as `HomeApp.apk` on 2026-12-27, replacing 0.14.0. APK SHA-256 `c6ada2745fdf6d2a7b44194aeb7494124cc7aa9837651ba206ae15227b03dbfb`, same signer as 0.13.0 |
| Phone, 0.15.0 | Installed by the owner on 2026-12-27, "working really cool" |
| Device keys on Silent | On 2026-12-27 through the live gateway with a temporary key: 401 without a key, 200 after approval and sign-in, 401 right after removal |
| App sign-in, for 0.16.0 | 39 unit tests passed on 2026-12-27 on Silent. A temporary test with a stand-in key and the real service code went through waiting, approval, chat, removal and a new approval, and drew the screens at font scales 1.0 and 1.3 |
| Release | 0.16.0 (46) built on Silent at `06c3e96` and uploaded as `HomeApp.apk` on 2026-12-27, replacing 0.15.0. APK SHA-256 `8f35aadf07699567d710da8b9a1688223c8f2fb447249dafa11dcb8d0ffe671b`, same signer |
| Phone, 0.16.0 | Approved by the owner on 2026-12-27, "it works" |
| Way in without a key | Closed on 2026-12-27. 401 without a key from the VPN and from home |
| Notifications, for 0.17.0 | 39 unit tests passed on 2026-12-27 on Silent. A temporary test with a simulated Android showed a notification, opened its chat from a closed and an open app, and removed it. Google accepted the sending key of Silent. The way through Google to the phone can only be tried on the phone |
| Release | 0.17.0 (47) built on Silent at `58babd3` and uploaded as `HomeApp.apk` on 2026-12-27, replacing 0.16.0. APK SHA-256 `a45436078271a296ee63842ca66963c018678e49f1fcf4ad14b77c5b193f6693`, same signer |
| Phone, 0.17.0 | Notifications tried by the owner on 2026-12-27, "all working great" |
