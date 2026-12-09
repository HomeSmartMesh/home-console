# Home Console product spec

Status: Draft for review, 2026-12-09

## Outcome

Give the Android user one place to find the apps on Silent, perform frequent home actions, and see whether the displayed state is current. The first implementation targets one light and one heating zone. Access to all seven dashboard entries remains part of the wider product scope.

## Proposed user-visible behavior

| ID | Requirement |
| --- | --- |
| HC-01 | Show connection state on Home. Provide a way to open all seven current Silent dashboard entries, including the native features' existing web views. |
| HC-02 | Show the reported on/off state of a verified light. Show a requested change as pending until authoritative device state confirms the result. |
| HC-03 | Show measured temperature and target temperature separately. Offer setpoint changes only for a verified zone whose existing backend enforces valid values and control rules. |
| HC-04 | Label cached or expired states as stale. When disconnected, show that controls requiring live state are unavailable. On reconnect, reload authoritative state before accepting new changes. Expired requests require a new user action. |
| HC-05 | Show when a command timed out or failed. A submitted request and a confirmed device state are distinct states in the UI. |
| HC-06 | Provide access to Media Library and its existing workflows. Preserve the existing catalog, tag assignment and reader sync contracts owned by Audio Context and the NFC reader projects. |
| HC-07 | Show read-only summaries when service-owned interfaces can supply them. Offer each existing diagnostics view from Services. |
| HC-08 | Silent assembles device observations into the current light and heating state and owns command outcomes. Android can be closed indefinitely and load a complete, current snapshot when reopened. |
| HC-09 | While in the foreground, Android renders server snapshots and complete replacement records. It uses no background service, direct MQTT subscription, or message replay for light and heating state. |
| HC-10 | Web and Android consume the same authoritative state and command outcomes. A web client, Android client, or external automation can change the state seen by both UIs. |

## Device integration

Start with the living-room thermostat and its existing Home Automation command and feedback path. The shared API owns accepted targets, device confirmations, and command outcomes. Android shows a draft until the user applies it and keeps that draft separate from the reported target.

Poster Light and the Sonos-related controls can follow using their existing device mappings. Hue will use a native Python integration on Silent with its own supported capabilities, exposed through the shared client API. The existing Hue worker already talks directly to a Hue Bridge through Python. Reuse its ownership boundary when planning simplified Hue controls. [Existing Hue integration](https://github.com/HomeSmartMesh/home-automation/tree/main/py/hue)

## Android platform

See the [Android platform and distribution baseline](android.md) for device support, adaptive layout, permission behavior, and release installation.

## System boundaries

Home Automation and the deployed services on Silent own automation rules and device state. Home Console owns navigation, presentation, and client-side connection and command feedback. Electro Context links the device, firmware, app, and server owners. Changes to a backend contract require a linked plan with the owning service.

A dedicated Home Automation backend service on Silent owns state consolidation, durable storage, validation, and command outcomes. It runs independently of the Astro web app. Web and Android consume the same versioned HTTPS API for snapshots, foreground server-sent events, and commands.

The backend restores last-known values after a restart with their original observation times. It reports freshness separately from storage and reconciles with current device feedback before reporting recovered state as live. It persists command outcomes and deduplication records, and reconciles ambiguous writes without automatically replaying them.

Android owns presentation and user input. The first heating screen checks server health and refreshes state in the foreground with stateless requests. It stops polling in the background and resumes from a fresh snapshot. A reverse proxy can serve the web UI and API under one HTTPS origin and route directly to the backend even when Astro is offline. See the [shared light and heating plan](../plans/2026-12/09/light-and-heating/plan.md) for ingress, persistence, and commissioning checks.
