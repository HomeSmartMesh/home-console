# Home Console product spec

Status: Draft for review, 2026-12-09

## Outcome

Give the Android user one place to find the apps on Silent, perform frequent home actions, and see whether the displayed state is current. The first implementation targets one light and one heating zone. Access to all seven dashboard entries remains part of the wider product scope.

## Proposed user-visible behavior

| ID | Requirement |
| --- | --- |
| HC-01 | Show connection state on Home. Provide a way to open all seven current Silent dashboard entries, including the native features' existing web views. |
| HC-02 | Show the reported on/off state of a verified light. Show a requested change as pending until authoritative device state confirms the result. |
| HC-03 | Show every configured heating room in an overview, with measured temperature and reported target up front and expandable thermostat sensor and mode details. A read-only scale fills to the measured difference, with a blue down arrow below target, a red up arrow above target, and an equals sign near target. Leave the comparison blank when recent readings are unavailable. Expanded details offer a slider, ±1 °C controls and room presets colored by temperature on the cool-to-warm scale. Send the slider choice on release. The Away action requests 12 °C in all rooms and reports unconfirmed rooms. |
| HC-04 | Label cached or expired states as stale. When disconnected, show that controls requiring live state are unavailable. On reconnect, reload authoritative state before accepting new changes. Expired requests require a new user action. |
| HC-05 | Show when a command timed out or failed. A submitted request and a confirmed device state are distinct states in the UI. |
| HC-06 | Provide access to Media Library and its existing workflows. Preserve the existing catalog, tag assignment and reader sync contracts owned by Audio Context and the NFC reader projects. |
| HC-07 | Show read-only summaries when service-owned interfaces can supply them. Offer each existing diagnostics view from Services. Show Zigbee2MQTT health from its active coordinator check separately from broker reachability. |
| HC-08 | Silent assembles device observations into the current light and heating state and owns command outcomes. Android can be closed indefinitely and load a complete, current snapshot when reopened. |
| HC-09 | While in the foreground, Android renders server snapshots and complete replacement records. It uses no background service, direct MQTT subscription, or message replay for light and heating state. |
| HC-10 | Web and Android consume the same authoritative state. Changes at a device or through an owning service are reflected in both UIs. |
| HC-11 | Show a separate status for Silent reachability and for each measured or reported value. For Silent reachability and heating, green means verified and under 30 seconds old. Show a short relative age for heating readings. Lights and Sockets use a five-minute display window. |
| HC-12 | Show room tiles in Lights with room switches and expandable lights. The one-way house switch turns off controllable lights. Corridor is status-only. Summarize room power from available, verified readings. Room switching includes lighting outlets, and brightness applies only to dimmable Hue lights. An expanded room keeps its controls inside the same card. Configured groups provide their own switch and slider and expand into individual lights. Show Off for dimmable lights with confirmed power off. Show a green dot for verified readings up to five minutes old and a short age for older readings. |
| HC-13 | Show monitored appliances and outlets by room in Sockets. Show watts and report age, 24-hour and 30-day energy totals, and an hourly power trace when power varies. Leave missing telemetry and partial history explicit. Monitoring does not add relay controls. |

## Device integration

Start with the living-room thermostat and its existing Home Automation command and feedback path. The shared API owns accepted targets, device confirmations, and command outcomes. Android keeps requested targets separate from reported targets. Room controls submit immediately, with slider updates sent on release.

Poster Light and the Sonos-related controls can follow using their existing device mappings. Hue will use a native Python integration on Silent with its own supported capabilities, exposed through the shared client API. The existing Hue worker already talks directly to a Hue Bridge through Python. Reuse its ownership boundary when planning simplified Hue controls. [Existing Hue integration](https://github.com/HomeSmartMesh/home-automation/tree/main/py/hue)

## Android platform

See the [Android platform and distribution baseline](android.md) for device support, adaptive layout, permission behavior, and release installation.

## System boundaries

Home Automation and the deployed services on Silent own automation rules and device state. Home Console owns navigation, presentation, and client-side connection and command feedback. Electro Context links the device, firmware, app, and server owners. Changes to a backend contract require a linked plan with the owning service.

A dedicated Home Automation backend service on Silent owns state consolidation, durable storage, validation, and command outcomes. It runs independently of the Astro web app. Web and Android consume the same versioned HTTPS API for snapshots, foreground server-sent events, and commands.

The backend restores last-known values after a restart with their original observation times. It reports freshness separately from storage and reconciles with current device feedback before reporting recovered state as live. It persists command outcomes and deduplication records, and reconciles ambiguous writes without automatically replaying them.

Android owns presentation and user input. The first heating screen checks server health and refreshes state in the foreground with stateless requests. It stops polling in the background and resumes from a fresh snapshot. A reverse proxy can serve the web UI and API under one HTTPS origin and route directly to the backend even when Astro is offline. See the [shared light and heating plan](../plans/2026-12/09/light-and-heating/plan.md) for ingress, persistence, and commissioning checks.
