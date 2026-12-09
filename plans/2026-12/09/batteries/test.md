# InfluxDB history audit

Read-only inspection on 2026-12-09. Silent's Influx bucket mqtt stores a field named battery in heating, network, and weather measurements. There were 33 Zigbee device name keys with valid 0–100 readings in the previous 90 days. All 33 had a reading in the previous seven days and eight reported at most 20%. The scoped one-year check covered 20 heating, switch and window series.

The audit took the last sample of each source series per UTC day and combined matching group/name samples for that day. A possible replacement required a recent low baseline, a jump of at least 25 percentage points to at least 85%, and a second high daily observation. This found living heat rising from a baseline of 30% to 95% on 22 February 2026. A single candidate cannot establish a typical interval. Jumps missed by irregular observations or moderate starting percentages may also be real replacements.

Recent valve readings were Living room 100%, Bedroom 25%, Kitchen 50%, Office 100%, and Bathroom 40%. Six bedroom and office weather devices reported single-digit levels. These are reported battery percentages. The evidence keys are transport group and historical device name, so device renames, coverage outside lzig and changes in device identity are still open.

Reproduction query and the per-device audit output are in the workspace cache under home-console-first/lan-deploy.

## Preview verification

Home Console 0.6.1 (860ba1b) was installed and checked on the S24+. Both Batteries layouts display clearly labeled sample devices and expand replacement history. The same build is packaged as a single debug-signed APK with minSdk 33 and Silent's scoped CA. Installation on the A16 remains untested.

Home Automation 52d505b is deployed on Silent. The app displayed Malms with four lights and Living Top with five, and the isolated group test verified that switching and dimming only addressed the selected group. All 18 backend tests, the isolated smoke test and five Android unit tests passed.
