# First heating screen and foreground lifecycle

Opened 2026-12-09. Status: open for live-device commissioning.

Exercise the living-room thermostat first. Render a settled screen with temperature, reported target, a draft stepper, and explicit Apply. A target is confirmed by the backend after fresh device feedback. Keep device readiness separate from Silent's HTTPS reachability.

Use the configured app origin and the shared `/api/home/v1/` contract. Check service health when the screen starts, poll authoritative snapshots while visible, accelerate polling while a command is pending, and stop scheduling requests on background. Recheck when the app returns. Keep reported values marked last known when the service drops out. [Android platform spec](../../../../specification/android.md) · [Service contract](../light-and-heating/plan.md)

Verify phone controls, non-publishing draft, pending and confirmed outcomes, lost and restored HTTPS, and background polling against an isolated thermostat. For live commissioning, confirm the living room's ambient source and observe the window interlock before enabling writes. Verify the layout and install flow on the Tab S7+.

Poster Light and Sonos-related controls are follow-up work. Hue gets a separate native Python integration plan for its bridge-specific capabilities.

See [implementation and verification](implementation.md) for the S24+ heating and lifecycle results.
