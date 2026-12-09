# Room setpoints and Away

Home Automation owns the setpoint limits, presets, Away target, Zigbee writes, and confirmations. Home Console owns the controls and their pending feedback.

- Bedroom offers Day 18 °C and Night 21 °C. Living room offers Unoccupied 16 °C, Cosy 19 °C, and Warm 21 °C. Kitchen offers Unoccupied 16 °C and Warm 20 °C. Office offers Cold 16 °C, Cosy 20 °C, and Warm 22 °C. Bathroom has manual controls.
- Away requests 12 °C across all configured thermostats. Request a live report before writing to a stale thermostat and show any unconfirmed room by name.
- Keep setpoint and window mode separate. Verify only the occupied target is written.
- Keep the Lighting layout and switch styling steady while a request is pending.
