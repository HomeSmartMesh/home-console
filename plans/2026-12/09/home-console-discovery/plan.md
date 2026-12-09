# Home Console discovery

Opened 2026-12-09. Status: open.

## Outcome

Choose the first Android navigation and agree which Silent capabilities get native controls, summaries, or links. The first implementation covers light and heating. The [shared light and heating packet](../light-and-heating/plan.md) owns the deployed action trace and service contract.

## Current deployment

Read-only inspection on 2026-12-09 found seven dashboard entries. Each returned an HTTP response of 200 at its app or health endpoint. That verifies reachability from the inspection host.

| Dashboard entry | Observed deployment |
| --- | --- |
| Home Control | `astro.service`, Astro Home Control checkout at `145e17e` |
| Media Library | `media-library.service` and `media-library-drive.service` user units, deployed from Audio Context |
| Zigbee2MQTT | `zigbee2mqtt.service` |
| OpenThread Border Router | `otbr-web.service` |
| Grafana | `grafana-server.service` |
| InfluxDB | `influxdb.service` |
| Promtail | `promtail.service` |

The dashboard also has system and user units. The host ran Mosquitto, Loki, and workers for Hue, heating cut-off, bathroom automation, Thread tags, MQTT-to-Influx writes, PC power, and Watchbots. The Home Automation checkout was at `45217ee` with the historical `HomeSmartMesh/raspi` remote. Docker reported zero running containers. [Silent dashboard](http://silent/) · [Home Automation](https://github.com/HomeSmartMesh/home-automation) · [Astro Home Control](https://github.com/MicroWebStacks/astro-home-control)

## Feature options

| Feature | Proposed screen | Actions and information | First release proposal | Evidence or open question |
| --- | --- | --- | --- | --- |
| Lights | Home, Rooms | Toggle a favorite light and show confirmed state. Add dimming or room groups later if supported. | First native action | Hue and Zigbee2MQTT are running. Verify the supported device command and state paths. |
| Heating | Home, room detail | See measured and target temperature, then adjust the target within the existing rules. | Native read. Add a write once the deployed control and confirmation paths are verified. | Home Control advertises heating. Verify setpoint limits and how window cut-off appears. |
| Sensors | Room detail | Show recent temperature, humidity, or window state where available, with age. | Temperature for the first heating zone | Thread tags and Zigbee2MQTT are running. Map units and room/device identities. |
| Media and NFC tags | Media Library | Browse media and see tag assignments. Existing web app handles edits. | Link | Audio Context and the NFC reader projects own assignments and sync. Assess a native catalog after the first release. |
| Zigbee | Services | Open the device and network map. Consider availability and battery summaries later. | Link | Zigbee2MQTT is a dashboard entry. Verify a stable read interface before adding summaries. |
| Thread | Services | Open Border Router status. Consider a read-only network summary later. | Link | OpenThread Border Router is a dashboard entry. |
| Charts and energy | Services | Open Grafana dashboards and InfluxDB explorer. Evaluate useful home summaries later. | Links | Both are dashboard entries. Confirm relevant series before proposing charts. |
| Log collection | Services | Open Promtail targets and see service reachability if supported. | Link | Promtail targets is a dashboard entry. Loki runs separately. |
| PC power and bathroom | Rooms or Services | Possible PC wake and bathroom state or overrides, subject to existing service capabilities. | Explore later | Workers are running. User-facing controls and permissions are unverified. |

## Screen and navigation options

| Screen | Proposed contents |
| --- | --- |
| Home | Silent connection, favorite light, heating summary, and Media Library shortcut |
| Rooms | Room list and room detail with lights, measured temperature, and verified target controls |
| Services | Existing web apps grouped by everyday use, device network, and monitoring, with read-only health where available |
| Connection settings | Host selection, connection state and troubleshooting |

Three design directions to compare are quick actions, a room-first view, and a service-status-first view. Start from the task the phone should make fastest. Keep the underlying app inventory available in each direction and record the preferred layout before UI implementation.

| Sketch | Starting point |
| --- | --- |
| [Quick actions](sketches/quick-actions.png) | Open on a favorite light and show heating and media nearby. |
| [Rooms](sketches/rooms.png) | Pick a room to find its temperature, target, and lights. |
| [Service status](sketches/service-status.png) | See which services are reachable before opening an app. |

Room names, temperature readings, and status values in the sketches are illustrative.

## Connection direction

An independent backend on Silent owns current light and heating state and durable command outcomes. Android and the web app use its shared API. See the [shared light and heating packet](../light-and-heating/plan.md) for the service boundary and verification.

## Open decisions and exit checks

- Select the first screen direction and confirm the native versus linked scope in the feature table.
- Carry the selected light and heating screen behavior into the focused packet.
- Verify that the central workspace and this repo point to each other. Move accepted behavior into the spec before starting the first implementation packet.
