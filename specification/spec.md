# Home Console product spec

Status: Draft for review, 2026-12-09

## Outcome

Give the Android user one place to find the apps on Silent, perform frequent home actions, and see whether the displayed state is current. The first implementation targets one light and one heating zone. Access to all seven dashboard entries remains part of the wider product scope.

## Proposed user-visible behavior

| ID | Requirement |
| --- | --- |
| HC-01 | Show connection state on Home. Provide a way to open all seven current Silent dashboard entries, including the native features' existing web views. |
| HC-02 | Show the reported on/off state of a verified light. Show a requested change as pending until authoritative device state confirms the result. |
| HC-03 | Show every configured heating room with the same room pictograms as Lights and three read-only summary sections for measured temperature, reported target and ambient relative humidity. Display humidity as a whole percent with a low, medium or high drop, using 30% and 60% as the bounds of the middle band. Keep the two-column layout at wide widths. The temperature comparison scale shows a center target tick, a blue down arrow below target, a red up arrow above target, and an equals sign near target. Leave the comparison blank when recent readings are unavailable. Expanded details show thermostat sensor and mode and offer a slider, ±1 °C controls and room presets. Send the slider choice on release. The Away action requests 12 °C in all rooms and reports unconfirmed rooms. |
| HC-04 | Label cached or expired states as stale. When disconnected, show that controls requiring live state are unavailable. On reconnect, reload authoritative state before accepting new changes. Expired requests require a new user action. |
| HC-05 | Show when a command timed out or failed. A submitted request and a confirmed device state are distinct states in the UI. |
| HC-06 | Provide access to Media Library and its existing workflows. Preserve the existing catalog, tag assignment and reader sync contracts owned by Audio Context and the NFC reader projects. |
| HC-07 | Show read-only summaries when service-owned interfaces can supply them. Offer each existing diagnostics view from Services. Show Zigbee2MQTT health from its active coordinator check separately from broker reachability. |
| HC-08 | Silent assembles device observations into the current light and heating state and owns command outcomes. Android can be closed indefinitely and load a complete, current snapshot when reopened. |
| HC-09 | While in the foreground, Android renders server snapshots and complete replacement records. It uses no background service, direct MQTT subscription, or message replay for light and heating state. |
| HC-10 | Web and Android consume the same authoritative state. Changes at a device or through an owning service are reflected in both UIs. |
| HC-11 | Show a separate status for Silent reachability and for each measured or reported value. For Silent reachability and heating, green means verified and under 30 seconds old. Heating shows Fresh in the green window, then a short age in whole minutes starting at one minute. Keep missing and last-known readings identifiable. Lights and Sockets use a five-minute verified-reading window. Sockets show a freshness dot and add the observation age above 60 seconds. |
| HC-12 | Show room tiles in Lights with room switches and expandable lights. The one-way house switch turns off controllable lights. Corridor is status-only. Summarize room power from available, verified readings. Room switching includes lighting outlets, and brightness applies only to dimmable Hue lights. Show full-width room rows on phones and two columns at the same wide-screen breakpoint as Heating. Expanded controls stay inside the card and keep the room in its assigned column. Configured groups provide their own switch and slider and expand into individual lights. Show Off for dimmable lights with confirmed power off. Use Sunshine yellow (#FFD833) for the enabled switch fill when on and the active brightness track and thumb. Keep the standard switch thumb and inactive control colors. Show a green dot for verified readings up to five minutes old and a short age for older readings. |
| HC-13 | Show compact socket summaries grouped by Bathroom, Kitchen, Office, Living room, and then the remaining rooms. The entire summary opens one socket at a time. Its expanded header collapses it, and relay switches and period tabs keep their own actions. Keep the row height stable when readings arrive or age. Show a small 24-hour power trace beside live watts when data exists. Expand the meter area to show the same 24-hour hourly peak watts line. Fetch daily and monthly kWh bars on demand for 30 d and 365 d. Show all three kWh totals below every expanded chart and identify partial history and missing readings. Enable switch commands only when the server reports the socket as controllable and writable. Keep protected and unavailable relay states visible with disabled controls. |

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
