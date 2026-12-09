# Verification

2026-12-09. All 17 backend tests, the isolated broker HTTP/SSE smoke and all five Android unit tests passed. The smoke confirmed a half-degree Bedroom target on a simulated thermostat while its window mode stayed off. A backend fixture verified per-room failure reporting for Away. The Android emulator verified the exact step buttons, consecutive taps, both Bedroom presets, slider release, Away across five simulated rooms, and identical Lights control bounds during a pending command.

The S24+ rendered the live Away and Bedroom controls. Silent advertised all presets with heating writes enabled on the dedicated route. The installed Zigbee2MQTT converter writes only the occupied target attribute. A live read-only probe received replies from Living room, Bedroom and Office. Kitchen and Bathroom did not respond within the sample window. No real heating setpoint was changed during verification. The physical-device write and tablet layout checks remain open.
