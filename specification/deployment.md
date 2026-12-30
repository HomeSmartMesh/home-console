# Ownership, versions, and configuration

## Current state

As of 2026-12-28. The sections below are the record of the first integration on 2026-12-09, and their steps are done or replaced.

| Part | Where |
| --- | --- |
| App | 0.22.0 (54), built on Silent and offered to the app on 2026-12-30. The owner's phone had 0.21.0 (53) before. [Build](../android/README.md#build-on-silent) · [Installed builds](https://github.com/VectorMind/electro-context/blob/main/projects/home-automation/phone-test-deployment.md) |
| Home API | `home-api.service` on Silent, from Home Automation. Light, heating and socket commands are enabled. The gateway needs no key yet. [Switching it](../plans/2026-12/30/device-keys-and-roles/implementation.md#what-is-left) |
| Agents | `agent-runner.service` on Silent, from [agent-runner](https://github.com/VectorMind/agent-runner). Only approved phones |
| Gateway | `home-api-gateway.service` on Silent, Caddy at `https://10.0.0.91:8443`, for the home network and the VPN |

### Where things are

Paths are on Silent, reached with `ssh silent` from home or over the VPN.

| What | Where |
| --- | --- |
| App checkout used for builds | `~/android/home-console` |
| Build and upload scripts, build log | [`android/silent/`](../android/silent), linked from `~/android`. The log is `~/android/build.log` |
| Versions offered to the app | `~/.local/share/home-app`, served by the gateway at `/api/app/v1/` |
| JDK, Android SDK, public CA resources | `~/android/jdk`, `~/android/sdk`, `~/android/home-console-res` |
| Uploaded APK | `HomeApp.apk` in the owner's Google Drive, `Projects/home-automation/home-app` |
| Home API | `home-api/` in [Home Automation](https://github.com/HomeSmartMesh/home-automation). The live checkout is `~/raspi`. It also keeps the [approved devices and sends the notifications](https://github.com/HomeSmartMesh/home-automation/blob/main/home-api/README.md#devices-and-notifications) |
| Agent service | `~/apps/agent-runner`, the only checkout. The repository is private, and its [api.md](https://github.com/VectorMind/agent-runner/blob/main/api.md) is the contract. The app uses chats, messages and status, and reaches them through the Home API |
| APK signing key | `~/.android/debug.keystore`, secret |
| Firebase key for sending | `~/.config/home-automation-api/firebase-key.json`, secret |
| Firebase file of the app | `~/android/home-console/android/app/google-services.json`, ignored by git |

## First integration

Integration baseline verified 2026-12-09.

| Repository | Owner | Revision and deployment state |
| --- | --- | --- |
| Home Console | Cross-repo specification and future Android client. No Android build is part of this slice. | This checkout's specification commit. |
| [Home Automation](https://github.com/HomeSmartMesh/home-automation) | MQTT mappings, SQLite, HTTP API, systemd unit, and HTTPS ingress example under `home-api/`. Thread service recovery under `matter/silent-otbr/`. | Backend commit `cf91bc4`, Thread recovery `51672fb`. The service is ready for read-only commissioning. The live automation checkout was observed at `45217ee`. |
| [Astro Home Control](https://github.com/MicroWebStacks/astro-home-control) | Web routes and two API-backed controls. | Web migration `591f315`. The live Astro checkout was observed at `145e17e`. |
| [Electro Context](https://github.com/VectorMind/electro-context) | Central overview linking device, firmware, app and server owners. | Links back to this specification. |

These are local Git commits. Obtain the revised checkouts or transfer the exact Git revisions before commissioning. Built artifacts and runtime credentials stay outside Git.

## Reproduce the build and smoke checks

- **Backend:** from Home Automation's `home-api/`, create a Python virtual environment, install `requirements.txt`, and run `python -m unittest -v`. On a host with Mosquitto, run `python smoke.py` using that environment to start a disposable loopback broker and database, verify both command paths, and observe two simultaneous SSE streams. The integration smoke ran on Silent with Python 3.10.12, Mosquitto 2.0.22, and Paho MQTT 2.1.0.
- **Astro:** use Node 20 as deployed on Silent and pnpm 8.15.9 with the tracked lockfile. Set `SERVER_PORT=4000` and `MQTT_HOST`, run `corepack pnpm@8.15.9 install --frozen-lockfile`, and build with `corepack pnpm@8.15.9 run build`. The local verification used Node 24.11.1. With `HOME_AUTOMATION_SHARED=1`, both pages render the shared controls and both legacy write routes respond with HTTP 410.

## Commissioning sequence

1. Prepare trusted LAN HTTPS, choose the final hostname, and verify it on the target phone. Serve the Astro UI and `/api/home/v1/` at the same HTTPS origin. The updated Nginx example uses the [LAN-open access policy](../plans/2026-12/09/light-and-heating/plan.md#ingress-and-access). Leave HOME_API_WRITE_TOKEN unset for the first installation. Provision the TLS private key and optional MQTT credentials outside Git. Set `HOME_API_ORIGIN` to the actual origin.
2. Commission `home-api.service` (called `home-automation-api.service` before 2026-12-18) in read-only mode. The service uses MQTT on loopback port 1883 and HTTP on loopback port 8077. Compare fresh observations for Poster Light and the living room against the existing UI. Capture the normal thermostat and window-interlock behavior.
3. Before enabling shared writes, run Astro with `HOME_AUTOMATION_SHARED=1`. Its two legacy write paths then return 410. Set `HOME_CONTROL_BIND_HOST=127.0.0.1` once ingress handles web traffic. Test a single light and heating command, concurrent streams, browser origin, and Android reopening while Astro is offline. Roll back by disabling backend writes before restoring the original Astro flag.
A brief read-only shadow run against the production broker connected successfully. The light and heating target appeared as last-known values, and no ambient temperature arrived during the sample. Both controls stayed non-writable. Commissioning still needs fresh feedback for both controls and the ambient sensor.

No persistent service on Silent was changed during the isolated smoke. Live HTTPS, actual device writes, and the window interlock remain commissioning checks.

## Persistent LAN ingress

Silent now serves the read-only dashboard API at `https://10.0.0.91:8443` through Caddy 2.11.9 and two enabled user units. The API binds to loopback port 8077. Caddy binds to the LAN IP and accepts API requests from the home subnet only. Existing HTTP apps keep their current ports. Linger was already enabled for the service user, so the services can start without an interactive login.

The public CA root is copied from Silent and scoped to the IP in the Android build. Keep the CA data on Silent across updates. See the Home Automation `home-api/user/` deployment files and `android/tools/prepare_lan_ca.py` for repeatable installation. The deployment has no app login and writes are disabled.

## Parked Thread radio recovery

The Thread RCP is a separate follow-up. Resume when USB device identity and addressing can be checked. On Silent, `/dev/ttyACM0` was absent and the sole serial adapter was the Zigbee coordinator. Changing the agent requires the intended RCP and administrator access. The Thread recovery instructions include a systemd condition to avoid repeated starts when the configured radio path is absent.
