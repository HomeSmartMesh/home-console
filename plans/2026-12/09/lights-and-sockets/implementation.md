# Implementation and verification

Verified on 2026-12-09. Home Automation `73d6c02` supplies the runtime deployed on Silent. Home Console Android `0ff53c5` builds as 0.5.0 and is installed on the S24+.

- Silent reports seven rooms, 26 Hue lights and two Zigbee lighting outlets through the existing HTTPS API. Bedroom combines its Hue lights with Poster Light. Office combines Hue and the LIFX outlet. Lighting writes are enabled with `allow_lighting_writes`, independent of the disabled legacy heating writes.
- Ten Python tests and the isolated MQTT/HTTP/SSE smoke passed. The smoke confirmed a simulated Poster Light room command and partial results when Hue was unavailable. Five Android unit tests passed.
- The emulator fixture verified a mixed room switch, its Hue-only dimmer and all-off. The S24+ verified live room tiles, Bedroom details and PC/Sonos watts against Silent. No household light was switched during verification.
- InfluxDB already records all three sockets in bucket `mqtt`, measurement `socket`, field `power`, keyed by the Zigbee device name. A seven-day read-only query returned 18,083 PC, 14,009 Sonos Front and 23,342 Sonos Rear samples. The history chart remains open.

## Hue state and compact rooms

Verified on 2026-12-09. Home Automation `fd14d4f` is running on Silent, and Home Console 0.5.1 (`00da45c`) is installed on the S24+.

- Before the fix, the five reachable Hallway lights reported off while an unreachable Corridor light retained an on value in the bridge response. Hallway now showed off on the S24+ and Corridor showed unavailable in its own status-only tile.
- Toilet1 and Toilet2 reported on at 1%. A simulated switch-on from minimum brightness confirmed the server restores 50% and preserves ordinary brightness levels on the standard power path. No household light was switched during verification.
- All nine Living room fixtures and the room dimmer fit together on the S24+. Services displayed Zigbee2MQTT online after Silent received the active health response.
- Thirteen Python tests, the isolated MQTT/HTTP/SSE smoke and all five Android unit tests passed.
