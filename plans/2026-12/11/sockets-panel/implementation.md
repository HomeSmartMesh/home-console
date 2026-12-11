# Implementation and verification

On 2026-12-11, updated the Compose socket layout, connected its wide mode to the dashboard break point, and recorded the display rules under HC-11 and HC-13. The existing Home API snapshot and socket history provide all inputs.

The normal debug APK built and all eight unit tests passed. The Android API 37 emulator ran against a loopback fixture at 412 × 915 dp and 1200 × 1600 dp. Verified the room and appliance icons, visible lanes, on and off positions, unknown relay state, overpower, 0 W, stale and missing power, report age above one minute, and partial and missing energy. The trace preserved gaps. The live marker described the same 52.3 W as the TV's live number. The relay control had no click or check action and tapping it generated no request. The normal debug APK was rebuilt after the fixture run.

Initial layout verification used the loopback fixture.

Follow-up on 2026-12-11. Added a continuous room border, stronger header shading, and more space between cards. Moved the report dot and age next to the watt value. The normal debug APK and eight unit tests passed. Fixture screenshots and accessibility bounds verified the room frames and inline report status at both emulator widths.

## Galaxy S24+ verification

On 2026-12-11, installed Home Console 0.7.0 (version code 12) as an in-place debug update on the Galaxy S24+ (SM-S926B). The build uses Silent's LAN HTTPS origin and its existing app-scoped public CA following the Android README. All eight unit tests passed.

The phone showed Silent online and loaded the 24-hour and 30-day kWh totals. Verified live wattage on the right, the dashed Now line without an endpoint marker, and left-aligned guide labels. PC showed 108 W against an hourly peak of 203 W. Poster Light showed a live zero, and LIFX lamp showed a live reading close to the peak. Those two cases verified that labels remain distinct near the edges. The chart preserves any missing hours. The device-name dot reflects the freshness of the power observation.

APK SHA-256 6b823baff01d68618839bceae9436f4807cf1813450f6fc7e535343a0a042c47
