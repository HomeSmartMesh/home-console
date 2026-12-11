# Implementation and verification

On 2026-12-11, replaced expanded-by-default socket charts with fixed-height summaries. The full summary opens history and offers hourly, daily and monthly peak bars. Read-only switches show their reported position. Writable switches use the Home API and reflect the confirmed state.

All eight Android tests passed. An API 37 phone emulator verified that the age, watt readings and first successful kWh history response left the room positions unchanged. It opened and closed the chart, rendered all three periods, kept the TV relay disabled, and displayed the confirmed Sonos Front fixture command. A Silent-compatible debug APK built successfully. Initial layout verification used the loopback fixture.

## Live rollout

On 2026-12-11, installed Home Console 0.7.0 in place on the Galaxy S24+ after Silent passed the runtime checks. The compact and expanded 24 h views share the hourly peak watts line. The longer tabs show daily and monthly kWh bars. On the phone, Wi-Fi mesh showed 0.12 kWh, 3.62 kWh and approximately 38.68 kWh in its three footer totals. Verified all three charts from Silent, TV's disabled switch and Sonos Front's available switch. No live relay command was sent.

APK SHA-256 3a159e73eda2ea516c7fa4a4b0ce77243813611955b9e8fca47becb9bc4c981e

The room-order and expansion follow-up passed the Android build and all eight unit tests. Phone and tablet emulator checks confirmed tapping the device title, first-tap collapse in the header and at the arrow, and expansion closing the previous socket. The period selector and an allowed fixture relay worked independently. Installed the follow-up on the Galaxy S24+ at 11:33 CET on 2026-12-11. Verified Bathroom, Kitchen, Office, Living room, and Bedroom in that order with Silent online.
