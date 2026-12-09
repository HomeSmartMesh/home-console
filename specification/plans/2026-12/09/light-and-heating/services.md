# Silent service design

Observed 2026-12-09. Target scope: home applications, automation, and supporting services for the first light and heating release.

## What Silent runs today

The checkout at `/home/wass/raspi` was at `45217ee`, with no local change reported for `services.yaml`. Every entry under `used` matched a running systemd unit: `thread_tags`, `heat_cut`, `influx_mqtt`, `bathroom`, `hue`, `zigbee2mqtt`, `pc_power`, `watchbots`, `influxdb`, and `mosquitto`. The inventory below includes additional units discovered on the host. Docker was running with zero running containers. [Home Automation services.yaml](https://github.com/HomeSmartMesh/home-automation/blob/45217ee/services.yaml)

The current Astro mappings use MQTT topic root `lzig` for power commands and feedback and heater feedback. The installed Zigbee2MQTT configuration also specifies this base topic. The first mappings are Poster Light (TS0121 plug), the living-room SPZB0001 thermostat, and its TS0201 ambient sensor. The thermostat's published device definition exposes the occupied setpoint. Verify live non-retained feedback and the window interlock before cutover. The Thread agent was in auto-restart while its web unit was active. Its configured serial radio was absent.

## Target systemd services at the end of the first release

`home-automation-api.service` is a proposed name. The HTTPS proxy unit will use the selected package's unit name. The other names were observed on Silent. The list excludes general OS units and workloads outside Home Console. Existing units listed here remain deployed through the release; any separate cleanup requires its own verification.

| Role | Systemd units | Target responsibility |
| --- | --- | --- |
| HTTPS ingress | New or existing HTTPS proxy unit, to be selected | One LAN HTTPS origin. Forward the web path to Astro and `/api/home/v1/` directly to the shared API. |
| Shared Home Automation API | **`home-automation-api.service`** | Own light and heating snapshots, event streams, validated commands, and durable state and command outcomes. |
| Home Control web app | `astro.service` | Serve the web UI. For the migrated light and zone, use the shared API. Existing routes may adapt to it during migration. |
| MQTT and Zigbee | `mosquitto.service`, `zigbee2mqtt.service` | Broker device messages and deliver commands and feedback for the verified Zigbee devices. |
| Heating automation | `heat_cut.service` | Own existing window-driven heating behavior. Validate its interaction with the API's setpoint writes. |
| Other device automation | `hue.service`, `bathroom.service`, `pc_power.service`, `watchbots.service` | Preserve existing Hue lighting, bathroom rules, PC power, and Telegram alerts. |
| Thread | `thread_tags.service`, `otbr-web.service`, `otbr-agent.service` | UDP-to-MQTT sensor ingestion and border router functions. Restore or verify agent health as separate maintenance. Include Thread data in the first zone only if its actual source mapping requires it. |
| Time-series and dashboards | `influx_mqtt.service`, `telegraf.service`, `influxdb.service`, `grafana-server.service` | Collect MQTT-derived and host metrics, store history, and render dashboards. |
| Logs | `loki.service`, `promtail.service` | Keep current log ingestion during the first release. Plan a separate collector migration. |
| Silent landing page | `silent-dashboard-http.socket` and `silent-dashboard-http.service` (system), `silent-dashboard.service` (user) | Keep the current launcher. Its system socket and proxy forward traffic to the user-hosted page. |
| Media Library | `media-library.service`, `media-library-drive.service` (user) | Keep the existing web app and Drive integration. Android can open the web app. |

Use the systemd-managed data directory for the API's proposed SQLite store. Run the API as a dedicated service account and bind its HTTP listener to loopback behind the proxy. The API can start and expose its health while MQTT is reconnecting. Device readiness controls command availability. The API does not depend on `astro.service`. SQLite runs in the API process.

## Web and Android request paths

```mermaid
flowchart LR
    Web["Browser<br/>Home Control"]
    Android["Native Android<br/>Home Console"]
    Proxy["Silent LAN HTTPS<br/>reverse proxy"]
    Astro["astro.service<br/>serves browser UI"]
    Api["home-automation-api.service<br/>state, events, commands"]
    Store[("SQLite<br/>last-known state and command outcomes")]
    Broker["mosquitto.service<br/>MQTT broker"]
    Zigbee["zigbee2mqtt.service"]
    Devices["Verified light and thermostat"]
    Interlock["heat_cut.service<br/>window-driven heating rule"]

    Web -->|"HTTPS GET page and web assets"| Proxy
    Web <-->|"Same-origin HTTPS API and SSE"| Proxy
    Android <-->|"Native HTTPS API and foreground SSE"| Proxy
    Proxy -->|"Web routes"| Astro
    Proxy <-->|"/api/home/v1/"| Api
    Api <--> Store
    Api <-->|"MQTT writes and device feedback"| Broker
    Broker <-->|"MQTT commands and reports"| Zigbee
    Zigbee <-->|"Zigbee"| Devices
    Interlock <-->|"MQTT window events and heater control"| Broker
```

The diagram shows the proposed first route through Zigbee2MQTT, subject to verifying both selected devices. The API can also read existing sensor telemetry from Mosquitto when the zone needs it. Media, Zigbee and Thread diagnostics, and Grafana remain separate web destinations. They sit outside the light and heating command path.

All API paths are proposed under `/api/home/v1`. Astro can use the same contract server-side if it needs an initial rendered snapshot.

| API | Web and Android behavior | Backend behavior |
| --- | --- | --- |
| `GET /state` | Load or refresh light state, measured temperature, confirmed target, freshness, and relevant pending commands. | Read the server's consolidated snapshot. |
| `GET /events` | Open SSE while viewing controls. Treat the first event as a fresh baseline and later updates as complete replacements for changed records. | Send a current snapshot, then send complete snapshots when state or command outcomes change. |
| `POST /commands` | Send a request ID, a device or zone ID, and an explicit light state or heating target. | Authorize and validate the request, record acceptance, publish through the selected MQTT route, and confirm only from fresh device feedback. |
| `GET /commands/{requestId}` | Check an earlier request after a timeout or reconnect. | Return the authorized caller's recorded outcome. |

## Review and cleanup opportunities

- **Move the two migrated controls to one owner.** Astro currently builds state in memory and its power SSE handler removes prior listeners. Move consolidation and confirmation for the selected controls to the shared API, and remove Astro's duplicate write path for those controls after cutover. Keep automation rules such as window-triggered heater control in their existing owner.
- **Fix the Thread health indication.** The status page responded while `otbr-agent.service` was auto-restarting with an exit-code result. Use agent readiness for border-router status, and diagnose the restart loop separately. Verify whether the deployed agent and sensor paths depend on each other before drawing a dependency.
- **Give the deployment an actual inventory.** In Home Automation, update `services.yaml` or maintain a companion deployment manifest with unit type (system, user, or socket), owner, role, readiness check, and required upstreams. The current file omits live services such as Astro and Grafana and lists Docker examples that the host is not using.
- **Review ports at ingress cutover.** No HTTPS listener was observed on Silent in this inspection. The Astro listener is currently bound on all interfaces. When the proxy is verified, bind the shared API privately and review whether Astro and admin endpoints need direct LAN access. Keep the port-80 dashboard through the first release. The proxy could eventually serve the static launcher directly if its current socket and user service prove unnecessary.
- **Keep the telemetry collectors distinct unless evidence shows overlap.** The checked Telegraf configuration collects host and ping metrics and has an InfluxDB output. `influx_mqtt.service` maps device MQTT data into InfluxDB. Compare effective inputs and measurements before any consolidation. Neither collector supplies live control confirmation.
- **Replace Promtail in a separate observability change.** Grafana ended support on March 2, 2026. Evaluate Alloy as its replacement, verify that existing Loki queries still see the expected streams, and then retire `promtail.service`. [Grafana Promtail lifecycle](https://grafana.com/docs/loki/latest/send-data/promtail/)
