# First heating screen and foreground lifecycle

Opened 2026-12-09. Status: open for live-device commissioning.

The first packet exercised a setpoint against an isolated thermostat. The current commissioning scope makes heating view-only. A later packet will design the setpoint editor. Keep device readiness separate from Silent's HTTPS reachability.

Use the configured app origin and the shared `/api/home/v1/` contract. Check service health when the screen starts, poll authoritative snapshots while visible, accelerate polling while a command is pending, and stop scheduling requests on background. Recheck when the app returns. Keep reported values marked last known when the service drops out. [Android platform spec](../../../../specification/android.md) Â· [Service contract](../light-and-heating/plan.md)

Verify phone controls, non-publishing draft, pending and confirmed outcomes, lost and restored HTTPS, and background polling against an isolated thermostat. For live commissioning, confirm the living room's ambient source and observe the window interlock before enabling writes. Verify the layout and install flow on the Tab S7+.

Poster Light and Sonos-related controls are follow-up work. Hue gets a separate native Python integration plan for its bridge-specific capabilities.

See [implementation and verification](implementation.md) for the S24+ heating and lifecycle results.

## Multi-room heating overview

The room list includes living room, bedroom, kitchen, bathroom and office. Keep reported room temperature and target visible in each card. Expand for thermostat details. If the room sensor is unavailable, show the thermostat reading under its own label. The temperature strip compares the available reading with the reported setpoint and stays neutral when either value is missing or at least an hour old. Heating age labels show a short relative time. Silent’s online pill omits its age while fresh.

The balcony temperature tag is documented but no current outdoor reading was verified. Add outdoor or seasonal context once its source is validated. The SPZB0001 thermostats expose heating demand. Treat it as demand and leave it out of the simple view until a separate heating-details packet defines how to present it.
