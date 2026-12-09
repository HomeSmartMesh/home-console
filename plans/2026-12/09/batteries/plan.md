# Battery monitoring

Home Automation owns battery observations, device identity and replacement records. Home Console displays the current reading and history. Add Batteries beside Services while comparing two debug layouts with the same sample devices.

| Layout | When it helps |
|---|---|
| Attention first | Start with low readings or devices with no recent report, then browse the remaining devices. |
| By room | Check every sensor, radiator valve, window handle, or light switch while walking through a room. |

Use Attention first as the initial view and keep By room as a filter. Device details should offer a deliberate replacement record and show the last verified date. Surface an InfluxDB jump as a possible change until confirmed by the user. Calculate a typical interval only where several confirmed cycles exist. Keep percentages, voltage-only reports, stale readings, and missing telemetry distinguishable. Use stable device identifiers for recorded changes and resolve historical names separately.

Current scope is layout exploration and a read-only history audit. The prototype uses labeled sample devices. A follow-up will specify the read API, replacement write and coverage for non-Zigbee battery devices.
