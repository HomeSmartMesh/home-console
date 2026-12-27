# Open topics of the Home App

Opened 2026-12-27, when the owner moved the app to a project of its own. [Implementation and checks](implementation.md)

The app is at 0.17.0. These are the open topics, in no order. The owner decides what comes next. [Where the code, builds and keys are](../../../../specification/deployment.md#where-things-are)

## Update the app from inside the app

Today the owner downloads `HomeApp.apk` from Google Drive and opens it.

- Outcome: the app says that a newer version exists, downloads it on a tap and hands it to Android's installer.
- One idea: the build puts the APK and a small file with version, size and SHA-256 on Silent, and the gateway serves them at home and over the VPN. The app compares `versionCode` and checks the hash. Android itself refuses an APK with another signing key.
- To decide: whether only approved phones may download, and whether Drive stays as the second way.
- Android needs the permission to install unknown apps once for the Home App.
- Done when the phone goes from one version to the next without Drive, and the approval of the phone is still valid afterwards.

## Device keys and roles for the whole app

Today only the Agents tab needs an approved phone. The Home API on Silent takes light, heating and socket commands from everyone on the home network and the VPN.

- Outcome: every device has its own key with a role, and the owner manages them in one place on Silent. Only `admin` may use the agents. The owner wants this to stay usable, not maximal security.
- What exists: the key and the sign-in of the app (`DeviceKey.kt`, `AgentApi`), and the device list with roles in [agent-runner](https://github.com/VectorMind/agent-runner/blob/main/api.md). The Home API has one shared `HOME_API_WRITE_TOKEN`, which isn't set.
- To decide: where the device list lives when two services use it, what a `user` may do, and what happens with the web pages and the tablet, which have no key.
- The Home API belongs to [Home Automation](https://github.com/HomeSmartMesh/home-automation), so it needs a linked plan there.

## The VPN inside the app

Today the separate WireGuard app connects the phone.

- Outcome: away from home the app reaches Silent without another app.
- Not known yet: the official WireGuard library for Android, and whether the VPN can cover only the Home App. Android runs one VPN at a time, so it would replace another active one.
- The VPN profile is a secret of the phone. It never goes into the repository or the APK.
- `LanNetworks.kt` already prefers a VPN that routes to Silent.

## Buttons that use the agents elsewhere in the app

- Outcome: a place such as Health can ask the agents about what it shows, for example why a device is silent.
- The owner wants no preset actions on the Agents page itself.
- A button sends `POST /messages` like the chat does, and only works for a phone with the `admin` role.

## Small things left over

- The scripts `build-home-console.sh` and `upload-home-console.sh` exist only in `~/android` on Silent. They aren't in a repository yet.
- `AGENTS.md` says to leave planning edits uncommitted, but its newer rule says that knowledge is on GitHub. The owner hasn't decided which one holds.
- Three of the oldest plans describe steps that later releases replaced. The owner hasn't decided whether to close them: first rollout, shared light and heating control, and discovery.
- The popup for the missing local network permission has never been seen on a screen. It appears when "Nearby devices" is off for the Home App.
