Status: Open

# Implementation

- `Warnings.kt` shows the list and marks it as read, `NewsDot` in `Style.kt` is the dot, `BatteryDevice.needsAttention` follows the Home API.
- Table, rules and calls are in Home Automation: `alerts/`, `home-api/warning_store.py` and `home-api/README.md`. `push.py` in agent-runner refuses to send outside the hours.

## Checks

| Check | Result |
| --- | --- |
| Backend | All tests of the Home API, the alerts, the monitor and agent-runner passed on Silent on 2026-12-28. Live since 11:45 CET, marking as read answers through the gateway |
| Screens | A temporary test with sample warnings on 2026-12-28 drew the dot on Health, the list and the read list at 384 dp. The dot leads to the list and goes after reading. Font scale 1.3 wasn't drawn |
| Release | 0.20.0 (52) built on Silent at `1dc5c0e` on 2026-12-28, 45 unit tests passed. Published on Silent and uploaded as `HomeApp.apk`, SHA-256 `e33c603071076a3b1e9be32da0b2be74c9830c0913275dbb280e6675ec8ee42a`, same signer |

## Still to do

- The phone has this since 0.21.0, installed on 2026-12-28. The owner hasn't said yet whether the dot appeared. Two warnings are unread for that: the bathroom switch battery and the waiting restart of the server.
- No real warning has gone through the new path to the phone yet.
