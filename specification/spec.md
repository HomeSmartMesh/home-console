# Home Console product spec

Status: Draft for review, 2026-12-09

## Outcome

Give the Android user one place to find the apps on Silent, perform frequent home actions, and see whether the displayed state is current. The first implementation targets one light and one heating zone. Access to all seven dashboard entries remains part of the wider product scope.

## Proposed user-visible behavior

| ID | Requirement |
| --- | --- |
| HC-01 | Show connection state on Home. Provide a way to open all seven current Silent dashboard entries, including the native features' existing web views. |
| HC-02 | Show the reported on/off state of a verified light. Show a requested change as pending until authoritative device state confirms the result. |
| HC-03 | Show every configured heating room with the same room pictograms as Lights and read-only summaries of measured temperature, reported target, valve opening, ambient relative humidity and, in rooms with a sensor, the radiator metal temperature. Display humidity as a whole percent with a low, medium or high drop, using 30% and 60% as the bounds of the middle band. Keep the two-column layout at wide widths. The temperature comparison scale shows a center target tick, a blue down arrow below target, a red up arrow above target, and an equals sign near target. Leave the comparison blank when recent readings are unavailable. Expanded details show thermostat sensor and mode and offer a slider, ±1 °C controls and room presets. Send the slider choice on release. The Away action requests 12 °C in all rooms and reports unconfirmed rooms. |
| HC-04 | Label cached or expired states as stale. When disconnected, show that controls requiring live state are unavailable. On reconnect, reload authoritative state before accepting new changes. Expired requests require a new user action. |
| HC-05 | Show when a command timed out or failed. A submitted request and a confirmed device state are distinct states in the UI. |
| HC-06 | Provide access to Media Library and its existing workflows. Preserve the existing catalog, tag assignment and reader sync contracts owned by Audio Context and the NFC reader projects. |
| HC-07 | Show read-only summaries when service-owned interfaces can supply them. Offer each existing diagnostics view from Services. Show Zigbee2MQTT health from its active coordinator check separately from broker reachability. |
| HC-08 | Silent assembles device observations into the current light and heating state and owns command outcomes. Android can be closed indefinitely and load a complete, current snapshot when reopened. |
| HC-09 | While in the foreground, Android renders server snapshots and complete replacement records. It uses no background service, direct MQTT subscription, or message replay for light and heating state. |
| HC-10 | Web and Android consume the same authoritative state. Changes at a device or through an owning service are reflected in both UIs. |
| HC-11 | Show a separate status for Silent reachability and for each measured or reported value. For Silent reachability and heating, green means verified and under 30 seconds old. Heating shows Fresh in the green window, then a short age in whole minutes starting at one minute. Keep missing and last-known readings identifiable. Lights and Sockets use a five-minute verified-reading window. Sockets show a freshness dot and add the observation age above 60 seconds. |
| HC-12 | Show room tiles in Lights with room switches and expandable lights. The one-way house switch turns off controllable lights. Corridor is status-only. Summarize room power from available, verified readings. Room switching includes lighting outlets, and room brightness applies to dimmable Hue lights. Show full-width room rows on phones and two columns at the same wide-screen breakpoint as Heating. Expanded controls stay inside the card and keep the room in its assigned column. Configured groups provide their own switch and slider and expand into individual lights. Show Off for dimmable lights with confirmed power off. Use Sunshine yellow (#FFD833) for the enabled switch fill when on and the active brightness track and thumb. Keep the standard switch thumb and inactive control colors. Show a green dot for verified readings up to five minutes old and a short age for older readings. |
| HC-13 | Show compact socket summaries grouped by Bathroom, Kitchen, Office, Living room, and then the remaining rooms. The entire summary opens one socket at a time. Its expanded header collapses it, and relay switches and period tabs keep their own actions. Keep the row height stable when readings arrive or age. Show a small 24-hour power trace beside live watts when data exists. Expand the meter area to show the same 24-hour hourly peak watts line. Keep live watts above the period selector, including on the kWh views. Fetch daily and monthly kWh bars on demand for 30 d and 365 d. Show all three kWh totals below every expanded chart and identify partial history and missing readings. Enable switch commands only when the server reports the socket as controllable and writable. Keep protected and unavailable relay states visible with disabled controls. |
| HC-14 | Open Home first. Show seven compact lanes with one ambient temperature and humidity per room, a room light switch when supported, and the shared Away and All lights off actions. Show outdoor temperature, humidity and sunset in a separate strip when available. |
| HC-15 | Reveal expanded panels within the dashboard viewport. Scroll the minimum distance needed to show the full panel when it fits. When it is taller than the viewport, align the header with the top and leave the remaining content scrollable. |
| HC-16 | Show Office Retro light as one brightness-only fixture with a master and an expandable curve. The two edge handles interpolate across the fixture. The midpoint activates on interaction and can be reset. Keep the full curve editable at every master level, and scale the output preview with the master. Drags beginning near a handle edit the curve while the surrounding page remains scrollable from elsewhere. Send changes on release, hide channel controls and indicate unavailable feedback. Physical power stays at the wall. |
| HC-17 | Expand one Home room at a time to show live climate and applicable contact history over a rolling 24-hour timeline ending at Now. Show verified heating demand as a percentage on the same timeline. Hatch time with missing or expired demand evidence. Room light switches keep their own actions. |
| HC-18 | Show on Heating when an open window pauses a room. The expanded details say which window it is and for how long. Offer **Heat anyway**, which overrides the pause until all the room's windows have closed, and **Pause** to end the override. Keep target changes available in every window state. A silent or failed window sensor never blocks heating. |

## Batteries

Show Changed since for each battery device with a short elapsed age. In details, show the recorded date, optional time and source alongside the history. Keep replacement age, last contact and telemetry observation age independent. Record manual changes with fixed inventory cell format and optional installed-cell details. Allow automatically recorded high-confidence changes and optional review of weaker suggestions. The shared [Battery change history and freshness plan](https://github.com/VectorMind/electro-context/blob/main/plans/2026-12/12/battery-change-history/plan.md) defines the API and verification scope.

## Unexpected radiator heat

Health and Heat Info offer **Force valve closed** for Eurotronic Spirit valves after a confirmation that names the room. The confirmation says the valve first opens fully for about 15 seconds and then closes, and that heating stays off until Auto is restored. The Home API owns the sequence. It sets direct mode at position 255, waits for a high demand report, then sets position 0 and waits for a demand report of 0. A Spirit can read back position 0 without moving its motor, so the API reports `verified` only with a fresh demand of 0 and a direct-mode, position-0 read-back. The app shows this outcome separately from radiator cooling. If the radiator is still warm after the cooldown, the button becomes **Force valve closed again**. The app also shows when the motor did not confirm the close and when a close could not be sent after the open. The [Eurotronic rogue-heating reference](https://github.com/VectorMind/electro-context/blob/main/projects/home-automation/eurotronic/rogue-heating.md) records the measured device behaviour.

## Device integration

Start with the living-room thermostat and its existing Home Automation command and feedback path. The shared API owns accepted targets, device confirmations, and command outcomes. Android keeps requested targets separate from reported targets. Room controls submit immediately, with slider updates sent on release.

Poster Light and the Sonos-related controls can follow using their existing device mappings. Hue will use a native Python integration on Silent with its own supported capabilities, exposed through the shared client API. The existing Hue worker already talks directly to a Hue Bridge through Python. Reuse its ownership boundary when planning simplified Hue controls. [Existing Hue integration](https://github.com/HomeSmartMesh/home-automation/tree/main/py/hue)

## Android platform

The launcher icon shows a teal cutaway house with a lit pendant and a cream radiator. Android applies its launcher mask to the adaptive icon. [Launcher icon artwork and decision](../plans/2026-12/15/launcher-icon/plan.md)

See the [Android platform and distribution baseline](android.md) for device support, adaptive layout, permission behavior, and release installation. See the [UI design](ui-design.md) for the visual style.

## System boundaries

Home Automation and the deployed services on Silent own automation rules and device state. Home Console owns navigation, presentation, and client-side connection and command feedback. Electro Context links the device, firmware, app, and server owners. Changes to a backend contract require a linked plan with the owning service.

A dedicated Home Automation backend service on Silent owns state consolidation, durable storage, validation, and command outcomes. It runs independently of the Astro web app. Web and Android consume the same versioned HTTPS API for snapshots, foreground server-sent events, and commands.

The backend restores last-known values after a restart with their original observation times. It reports freshness separately from storage and reconciles with current device feedback before reporting recovered state as live. It persists command outcomes and deduplication records, and reconciles ambiguous writes without automatically replaying them.

Android owns presentation and user input. The first heating screen checks server health and refreshes state in the foreground with stateless requests. It stops polling in the background and resumes from a fresh snapshot. A reverse proxy can serve the web UI and API under one HTTPS origin and route directly to the backend even when Astro is offline. See the [shared light and heating plan](../plans/2026-12/09/light-and-heating/plan.md) for ingress, persistence, and commissioning checks.
