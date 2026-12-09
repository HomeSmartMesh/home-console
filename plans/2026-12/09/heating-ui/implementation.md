# First heating verification

Verified 2026-12-09. Android `97ae6ef`, Home Automation `91b5ca8`.

- Both the default APK and the APK built for the temporary HTTPS listener built offline. The S24+ (Android 17, API 37) ran the latter with a temporary CA scoped to Silent's IP.
- The screen showed Silent online and a measured 20.5 °C with a reported 20 °C target. Raising the draft to 21 °C sent no write. Apply sent exactly one MQTT setpoint request through the standalone API and simulated thermostat. The screen retained the reported 20 °C while waiting, then showed 21 °C after feedback.
- The test saw no state polls during 13 seconds in the background. Returning to the app immediately fetched a new snapshot. Pausing the temporary listener changed health to unavailable and marked the target last known. Restoring it brought the online indication back automatically.
- Four backend state tests and the isolated HTTP/MQTT smoke passed, including the versioned health endpoint. The web app's SSE route remained available in that smoke.
- A separate passive production-broker sample reported the real thermostat's occupied setpoint and system mode. No fresh ambient room reading or window contact report arrived during the sample. No real device write was made. The isolated broker, simulated thermostat, temporary HTTPS listener and their keys were removed.

Open checks: permanent HTTPS and app trust, fresh ambient data and verified window-interlock behavior before a real setpoint change, and the Tab S7+ layout. The APK currently on the S24+ was built for the temporary test address.
