# First heating verification

Verified 2026-12-09. Android `97ae6ef`, Home Automation `91b5ca8`.

- Both the default APK and the APK built for the temporary HTTPS listener built offline. The S24+ (Android 17, API 37) ran the latter with a temporary CA scoped to Silent's IP.
- The screen showed Silent online and a measured 20.5 °C with a reported 20 °C target. Raising the draft to 21 °C sent no write. Apply sent exactly one MQTT setpoint request through the standalone API and simulated thermostat. The screen retained the reported 20 °C while waiting, then showed 21 °C after feedback.
- The test saw no state polls during 13 seconds in the background. Returning to the app immediately fetched a new snapshot. Pausing the temporary listener changed health to unavailable and marked the target last known. Restoring it brought the online indication back automatically.
- Four backend state tests and the isolated HTTP/MQTT smoke passed, including the versioned health endpoint. The web app's SSE route remained available in that smoke.
- A separate passive production-broker sample reported the real thermostat's occupied setpoint and system mode. No fresh ambient room reading or window contact report arrived during the sample. No real device write was made. The isolated broker, simulated thermostat, temporary HTTPS listener and their keys were removed.

Open checks: permanent HTTPS and app trust, fresh ambient data and verified window-interlock behavior before a real setpoint change, and the Tab S7+ layout. The APK currently on the S24+ was built for the temporary test address.

## Persistent read-only dashboard

Home Automation `c2a20da` is running on Silent, and the S24+ ran the Android code recorded in `671c9eb`. Both user services returned after a restart with the same CA. The app builds with a root scoped to `10.0.0.91` and uses `https://10.0.0.91:8443`. System-wide certificate trust was left untouched.

The phone displayed a room-temperature report, the thermostat sensor, target, mode, and three outlet states with relative age and provenance. The native Hue Bridge reader supplied 26 lights. The freshness tests cover the 30-second cutoff and reject green for stale, missing, or unverified readings. The live API rejected a heating write, and the existing Astro and Hue services stayed active. Tablet verification remains open.

LAN route follow-up (55860c2). The S24+ held its Wi-Fi address while Android routed normal requests over cellular. Home Console 0.3.1 now observes available Wi-Fi and Ethernet networks only while visible and uses the selected network for each Silent request. Verified Silent online on the S24+ while Android's default route remained cellular. The local-network permission, existing certificate, and Silent deployment remained in place.

## Five-room overview

Home Automation `425a414` is deployed on Silent and serves all five room records through trusted HTTPS. Backend unit tests and the isolated MQTT/HTTP smoke passed. Living room, bedroom and kitchen had ambient and thermostat readings. Bathroom had thermostat feedback with no ambient report, and Office had no report in the sample. The UI presents those differences explicitly.

Home Console `cd08d28` built and passed five freshness and temperature-comparison tests. Version 0.4.0 installed on the S24+. A physical UI check of room expansion and scrolling remains pending until the phone is unlocked. No heating control was enabled.

## Heating comparison indicators

On 2026-12-09, Home Console 0.4.2 (dd2ec90) showed narrower cards and partly filled comparison bars on the S24+ against Silent. Living room and Kitchen showed blue down arrows, Office showed a red up arrow, and Bedroom and Bathroom left the comparison blank. Five Android unit tests passed, including near-target classification and clamping at the scale endpoints.
