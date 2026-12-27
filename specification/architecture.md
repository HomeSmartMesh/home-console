# Home Console service architecture

The Android app and Astro Home Control use one shared automation API on Silent. Silent hosts device integrations and consolidates their reported state. The API remains available through the HTTPS ingress during an Astro restart. The Android app checks reachability and refreshes the current snapshot while visible. Existing service web apps remain available through the launcher.

## Request paths

```mermaid
flowchart LR
    Android["Home Console Android"] --> Ingress["Silent LAN HTTPS ingress"]
    Web["Home Control browser"] --> Ingress
    Ingress -->|"Web pages"| Astro["home-web.service"]
    Ingress -->|"/api/home/v1/"| API["Shared Home Automation API"]
    API <--> DB[("SQLite state and command outcomes")]
    API <-->|"Commands and device feedback"| MQTT["Mosquitto"]
    MQTT <--> Zigbee["Zigbee2MQTT"]
    Zigbee <--> Devices["Thermostats and controlled outlets"]
    MQTT -->|"Window events"| Heat["heat_cut.service"]
    Heat -->|"Existing window rule"| MQTT
    MQTT -->|"Wall switch events"| Hue["hue.service: Python adapter"]
    API -.->|"Future private command interface"| Hue
    API -->|"Native Python reads today"| Bridge
    Hue <--> Bridge["Hue Bridge local API"]
```

The read-only Android slices use `GET /api/home/v1/health` and `GET /api/home/v1/state`. The screen refreshes snapshots while visible. The server keeps timestamps and provenance for device reports, service reception, and Hue checks. Web can use the existing event feed. Both use the same reported states and command outcomes.

## Services and owners

| Area | Service or API owner | Client interface |
| --- | --- | --- |
| Home Console | Android app in Home Console | Shared Home Automation API for controls and health. Open other tools through their existing web links. |
| Home Webapp | `home-web.service`, Astro Home Control repo | Serves the browser UI. The browser calls the same HTTPS API as Android. |
| Heating and controlled outlets | Shared API in `home-api/` plus Mosquitto and Zigbee2MQTT in Home Automation | Shared state and commands. Existing `heat_cut.service` retains the window rule. Poster Light and the existing Sonos power outlets use their existing mappings when added. Sonos playback or volume would be a separate capability decision. |
| Hue lighting | Existing `hue.service` in `py/hue/` in Home Automation | Future Hue capability in the shared API. The shared API calls a private Python service interface on Silent, then the adapter calls the Hue Bridge directly. |
| Media Library and NFC tag assignments | Existing Media Library and Audio Context services | Existing web interface initially. Media and tag workflows stay with their owning services. |
| Thread, Zigbee, metrics and logs | Existing OTBR, Zigbee2MQTT, Grafana, InfluxDB and log collection services | Existing administrative web interfaces. These are separate from Home Console's live control API. |

## Hue boundary

Start in the existing `/home/wass/raspi/py/hue/` project. `hue.service` already receives physical button events and drives the Hue Bridge using Python. Its room rules include delayed switch-off and cancellation. Extract the bridge and room operations into modules in that folder, then add a small loopback-only read and command interface to the same worker. Both wall switches and Home Console should use the same room operations. Keep bridge credentials and device-specific configuration on Silent. Preserve existing button behavior during migration.

The shared API can expose room and light state, brightness, and selected scenes after a Hue work packet defines the required capabilities. Hue bridge changes should feed reported state back to the shared API, including changes made by the vendor app. MQTT remains useful for existing switch triggers. Hue bridge commands and bridge state go through the native adapter.

Consider a separate Hue adapter unit only if its lifecycle needs to be independent of the existing switch worker. If split later, place bridge access in one owner and have the switch worker and shared API call that owner. [Existing Hue Python integration](https://github.com/HomeSmartMesh/home-automation/tree/main/py/hue)

## Silent availability today

Silent runs the Home API, the agent service and the Caddy HTTPS ingress as enabled user services with lingering. The app uses `https://10.0.0.91:8443`. Astro and the port-80 dashboard keep their existing HTTP listeners. The installed Android build trusts Silent's CA for its IP only.

While visible, the app checks state again about every 12 seconds when idle, with request timeouts adding to that interval if Silent is unreachable. Returning to the app triggers a health check and snapshot immediately. A reachable API with stale thermostat data keeps Silent's online indicator separate from the stale readings. No manual refresh is required. [Heating lifecycle and verification](../plans/2026-12/09/heating-ui/implementation.md)
