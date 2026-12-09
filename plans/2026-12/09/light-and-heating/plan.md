# Shared light and heating control

Opened 2026-12-09. Status: open.

## Scope and accepted decisions

The first delivery covers Poster Light and the living-room thermostat. Silent maintains their current state and command outcomes. Android renders authoritative state while in the foreground and gets a fresh snapshot after reopening or reconnecting. The web app and Android should use one service contract for these controls.

## Deployed behavior

Read-only inspection of the [Astro Home Control checkout at 145e17e](https://github.com/MicroWebStacks/astro-home-control/tree/145e17e) on Silent found:

- The Astro/Node process maintains in-memory state. The [power module](https://github.com/MicroWebStacks/astro-home-control/blob/145e17e/src/libs/power_state.js) maps power messages into device state. The [heating module](https://github.com/MicroWebStacks/astro-home-control/blob/145e17e/src/libs/heat_state.js) combines heater, ambient, and metal sensor messages into a zone view.
- The [power SSE handler](https://github.com/MicroWebStacks/astro-home-control/blob/145e17e/src/pages/api/power_events.js) removes existing power listeners on connection. The [heating SSE handler](https://github.com/MicroWebStacks/astro-home-control/blob/145e17e/src/pages/api/heat_events.js) sends updates as they arrive. A multi-client interface needs independent subscriptions and a fresh baseline.
- The [power write](https://github.com/MicroWebStacks/astro-home-control/blob/145e17e/src/pages/api/power.js) publishes, waits one second, and returns cached state. The [heating write](https://github.com/MicroWebStacks/astro-home-control/blob/145e17e/src/pages/api/heat.js) publishes a parsed setpoint and returns cached zone state. These response paths cannot establish that the specific request was observed by the device. Confirm constraints and feedback in the selected zone's actual command path before exposing a native write.

## Service boundary

See the [Silent service design](services.md) for the observed deployment, target systemd units, request-path diagram, and proposed API routes. The two additions for this release are the Home Automation API service and HTTPS ingress, reusing ingress if available.

Run an independent Home Automation service on Silent. The proposed owner is [Home Automation](https://github.com/HomeSmartMesh/home-automation), with an independent systemd unit and durable data directory. Reuse the deployed light and heating mappings after verifying them. Keep device communication and existing automation rules on Silent.

| Component | Responsibility |
| --- | --- |
| Home Automation backend | Subscribe to device feedback, consolidate light and zone state, persist last-known values and command outcomes, enforce command rules, and expose one versioned API. |
| Astro Home Control | Render the web UI and use the shared API. Reuse current routes as adapters during migration where useful. |
| Android | Render state and submit explicit requests. Manage the foreground HTTPS connection and recover from a fresh snapshot. |
| HTTPS reverse proxy | Serve the web UI and API from the same browser origin. Route the API directly to the backend so Android remains usable during web app restarts. |

Astro's Node adapter can serve normal HTTP API routes. Independent deployment is chosen so state ingestion, storage, and the Android API have their own lifecycle. [Astro Node adapter](https://docs.astro.build/en/guides/integrations-guide/node/)

## Ingress and access

Propose one LAN HTTPS origin. Route the web UI to Astro and a dedicated path such as `/api/home/v1/` directly to the new service. Browser requests use relative URLs, so the scheme, host, and port match the web UI. Native Android calls that API directly with its HTTP client. Browser CORS does not apply to that native client. [MDN CORS guide](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/CORS)

Verify hostname resolution and certificate trust from the target phone and browser. The dashboard mentions `silent.home.arpa` and `home.silent.home.arpa`, but neither resolved from the inspection shell. Select and verify the actual hostname during deployment planning. If the LAN uses a private CA, configure narrowly scoped Android trust. Determine which network segments can reach the API, and define the write access policy before enabling commands. Verify that SSE flushes through the proxy and remains usable with both clients connected. [Android network security configuration](https://developer.android.com/privacy-and-security/security-config)

### LAN access options

HTTPS encrypts requests and lets clients verify Silent. Caller authorization is a separate choice. The LAN slice operates without a login. Leave HOME_API_WRITE_TOKEN unset. The backend can optionally require an opaque bearer token on writes via that environment variable. Add client token entry or provisioning before enabling the gate for everyday web and Android use.

- Commission the read-only snapshot and event feed without an app login on the trusted home network. Keep the API on loopback behind LAN-only HTTPS ingress and keep control writes disabled during commissioning.
- For writes, choose between trusting every reachable device on the household LAN and requiring a revocable credential. If access needs to be limited, prefer a random opaque control token over a JWT or client certificates for this single service. Do not bundle the control token in the app or expose it in the web build.
- Apply the chosen policy to the migrated commands regardless of client. Verify that superseded Astro routes for the migrated light and heating zone cannot bypass the policy. Keep browser origin checks and setpoint validation in place.

## Persistence and recovery

- Start with a proposed SQLite database in the service's durable data directory. Store the latest consolidated values, source observation times, command request IDs, request contents, and command outcomes. Historical telemetry stays with the existing monitoring services.
- Record command acceptance before publication. Deduplicate retries by request ID and reject reuse with different command contents. On restart, reconcile ambiguous in-flight commands with fresh device feedback or mark them unresolved or expired. Require a new user request for another attempt.
- Retain last-known state across restart and mark its freshness explicitly. Preserve observation times and distinguish current observations from broker-retained or cached values whose freshness has yet to be verified.
- Commission the new service with read-only observation first and compare its output with the deployed UI. At cutover, route light and heating commands from both clients through the single shared API. Test state recovery independently of either client.

## Proposed first contract

See [proposed API paths and request flow](services.md#web-and-android-request-paths). The route names and fields are candidates for the owning implementation plan.

| Client operation | Proposed behavior |
| --- | --- |
| Open or reconnect | Request a complete snapshot of the light and zone, including reported values, last observation times, freshness, and the command status relevant to each control. Server startup can return persisted values as last-known, with freshness qualified until it can verify current observations. |
| Receive updates | Use one foreground HTTPS SSE stream for both controls. Start each stream with a current snapshot, then send full replacement records for changed entities and command status. Use server revisions within a stream to keep ordering clear. |
| Set a light | Submit explicit on or off with a request ID. Validate the device and use the owning automation command path. Show the prior reported state and the pending request until newer feedback confirms the target, or the server reports failure or timeout. |
| Set heat target | Submit a specific setpoint with a request ID. Validate type, unit, range and increment on Silent using the selected zone's rules. Report measured temperature and confirmed target independently. Show an interlock indication when authoritative data is available. |

Use the same request ID for transport retries so the server can deduplicate within a documented window. After ambiguous delivery, reload server state and the outcome before issuing a new request. An accepted write response reports receipt, with device confirmation sent separately. For overlapping commands on an entity, choose and document server-side sequencing or conflict rejection in the owning plan.

## Exit checks

- Choose the light and zone from the deployed mappings. Document the state and command routes, feedback, freshness rules, valid heating limits, and existing interlocks.
- Open web and Android together. Both receive the reported result of a command from either client and changes originating outside both clients. Disconnecting either stream leaves the other active.
- Close Android completely, change the light or setpoint from the web, then reopen Android. It shows the latest state from Silent before enabling writes and requires no background service or message replay.
- Verify browser reads, writes and SSE against the same HTTPS origin. Verify Android can resolve the hostname and authenticate over HTTPS with the expected certificate trust.
- Restart Astro while Android is open. The API continues serving snapshots, updates, and authorized commands. Restart the backend separately and verify last-known state and command outcomes survive and stale values retain their original observation times.
- Disconnect MQTT or suppress a device report in a test. Silent returns unknown or stale state as appropriate and exposes pending, failure, or timeout without claiming confirmation. Simulate restart during a command and verify an ambiguous request is never republished automatically.
- Verify duplicate command handling, reject an invalid setpoint before publication, and confirm the existing heating interlock still applies.
- Verify the actual unit inventory and readiness against the service design after deployment. Confirm browser traffic routes to Astro and both clients' API requests route directly to the shared service through HTTPS ingress.
- Link the owning service implementation plan before modifying the backend or web client. See [handoff](handoff.md).

## Implementation record

See the [deployment and version record](../../../../specification/deployment.md) for the backend and web commits, test results, runtime configuration, and remaining commissioning checks. The current backend sends complete snapshots over SSE, including on reconnect. Each snapshot contains last-known values, freshness flags, and caller-scoped command outcome data.

See the [cross-service architecture](../../../../specification/architecture.md) for the long-lived Hue, heating, and app boundaries.
