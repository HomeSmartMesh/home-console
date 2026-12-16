Status: Open

# Live Home room history implementation

Home Console 0.8.6 (19) loads real room history as each lane opens. The Galaxy verified Office and Bedroom expansion, live humidity and temperature, the rolling timeline ending at Now and the Office contact report. The main release uses Silent LAN HTTPS. The APK includes the current launcher icon and Retro handle changes. All 13 Android unit tests passed.

The shared Electro history packet records the backend rollout, the installed APK identity, and pending physical contact and demand checks.

Home Console 0.8.12 (25) shows verified Heating demand in expanded Home rooms. The grey-to-red percentage track shares the 24-hour axis with climate and contacts and hatches periods beyond the 61-minute observation window. On the Galaxy S24+, Living room rendered 2% alongside live humidity, temperature, and Opening. All 13 Android unit tests passed. The shared Electro history packet records the deployed endpoint and rollback APK.

## Lane value gutter on December 16

The owner chose the narrow numbers gutter (variant D) from the [Electro lane label mockups](https://claude.ai/artifact/9Jg1iiSUa7xt6iht3N7aTD#artboard-D-narrow-gutter). The [Electro handoff](https://github.com/VectorMind/electro-context/blob/main/plans/2026-12/13/home-history-phone/handoff.md#lane-value-gutter-selected-december-16) has the scope.

`RoomHistory.kt` now gives every lane the same 42 dp gutter, scaled by font scale. This covers the time axis, humidity, temperature, Heating demand and each Opening lane, so plot edges stay identical. The climate plots are now 58 dp, scaled by font scale. They show dashed guides at the max and min heights, and the gutter shows max, min and the latest value, bold in the series colour. `spreadLabels` keeps those three labels at least 13 dp apart and inside the plot. The lane heading shows the unit in place of the range. Heating demand shows the latest percentage when the final span is known. Opening lanes show **open** in history blue or **closed** when the final span is known. TalkBack descriptions include the range and latest value, and the gutter text is excluded from semantics to avoid duplication.

Verified on the desktop on December 16: the debug assemble succeeded, and all 16 unit tests passed, including 3 new `RoomHistoryLabelsTest` cases. Installed Home Console 0.8.15 (28) on the Galaxy S24+ and verified Living room at font scales 1.0 and 1.3. All six lanes share plot edges. Labels on the 13 dp lanes are measured unbounded so they no longer clip, after 0.8.14 clipped them at 1.3. At font scale 2.0, the app overflows everywhere, which predates this change. The Electro phone deployment record has the APK hash and captures. Not yet committed.
