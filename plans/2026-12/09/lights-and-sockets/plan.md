# Room lighting and sockets

The Home Automation repository owns the room inventory, direct Hue Bridge controls, MQTT lighting outlets, socket watts, and LAN write setting. Home Console owns the room tiles, brightness controls, separate Sockets tab, and foreground state updates.

- Use the paired Hue device inventory and explicitly mapped lighting outlets for house and room actions.
- Keep all-off one-way. Confirm each target from a device observation and report partial results.
- Keep the PC and Sonos outlets read-only in Sockets, with the measured watts when available.
- Verify the field and source in InfluxDB before designing the socket-history view.

Exit checks include mixed-room switching, Hue-only dimming, the all-off target boundary, quiet freshness, and live watts from Silent.
