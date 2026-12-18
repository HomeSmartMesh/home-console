Status: Open

# Implementation

Option B, built on 2026-12-18 in app 0.10.1 (39) and Home Automation `a3bbecb`.

- **Home API:** rooms can resume or pause from `heating/commands` with scope `mode`. Targets can be set while a room is paused. Each room reports `paused` and the target it will resume at, and each contact reports when it opened and whether it is silent. [API contract](https://github.com/HomeSmartMesh/home-automation/blob/main/home-api/README.md#window-override)
- **Heat Cut** is unchanged. It acts only when the first window opens or the last one closes, which is what ends an override.
- **App:** strip, window icon and tiles as described in [UI design](../../../../specification/ui-design.md#windows-on-the-heating-tab). Two details differ from the mock. The window icon sits beside the heating word, because long room names leave no space for it. The tiles show the state by icon and colour only, which keeps them low.

## Checks

| Check | Result |
| --- | --- |
| Living Room (Shelly) set to off, target 20 °C while paused, Heat anyway, target back to 21 °C | Each confirmed by the valve in 6 s |
| Office (Eurotronic), same steps with 17 °C and back to 18 °C | Each confirmed within 1 s. The valve stayed at 0% after the target change and resumed at 17 °C |
| Pause with no window open | Refused |
| App with staged window states on the Galaxy S24+ | Paused, heating anyway, silent sensor and paused without a window all shown. Heat anyway changed the strip |
| Font scale 1.3 | Strip and tiles wrap without clipping. The Heating and Sockets tab names, the Bedroom name and the % sign in the lane clip or break, as they did before this change |

0.10.0 showed "?" beside closed tiles after an API restart. From 0.10.1 the window icon on Home and Heating keeps a sensor's last state until it has been silent for 3 hours, the same rule as the tiles.

A paused Eurotronic valve reports 5 °C as its target. The API remembers the last real target for that reason.

## Remaining

- Open a real window, press Heat anyway, then close and reopen it to see the next pause arrive.
- Check the two-column layout on the Tab S7+.
