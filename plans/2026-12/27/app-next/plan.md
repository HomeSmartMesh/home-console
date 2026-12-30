# Open topics of the Home App

Opened 2026-12-27, when the owner moved the app to a project of its own. [Implementation and checks](implementation.md)

**This is the starting point for new work on the app.** [Where the code, builds and keys are](../../../../specification/deployment.md#where-things-are)

## State on 2026-12-28

0.21.0 (53) runs on the owner's Galaxy S24+. Code and plans are on GitHub, and nothing is left half done.

| Part | Reported by the owner on 2026-12-28 | Not confirmed yet |
| --- | --- | --- |
| [Way to Silent](../../28/built-in-vpn/plan.md), 0.21.0 | Built-in connection works with Android's VPN off. With it on, About shows Android's VPN | Back to the built-in connection after switching the VPN off, home Wi-Fi without a VPN, a foreign Wi-Fi, an app update over mobile data |
| [Updates inside the app](../in-app-updates/plan.md), since 0.18.0 | The first update worked | A cancelled update |
| [Warnings read once](../../28/warnings/plan.md), 0.20.0 | Nothing yet | The dot on Health, and the first real warning |
| [Chat with the agents](../agents-chat/plan.md), since 0.17.0 | A notification arrives, and a tap opens the Agents section | |

The owner plans to make one VPN profile per device and one for the app, in the router's pages. The app then needs its new profile: on About, **Remove profile**, then **Add profile**. Until then the app shares a profile with other devices, and two that use it at once interrupt each other.

**Next: device keys and roles.** The owner chose it on 2026-12-28. The [concept](../../30/device-keys-and-roles/plan.md) is decided, and its first step, closing the Home API, is built. [What is left](../../30/device-keys-and-roles/implementation.md#what-is-left). The other topics below have no order.

## Update the app from inside the app

Moved to [its own plan](../in-app-updates/plan.md) on 2026-12-27.

## Device keys and roles for the whole app

Moved to [its own plan](../../30/device-keys-and-roles/plan.md) on 2026-12-30.

## The VPN inside the app

Moved to [its own plan](../../28/built-in-vpn/plan.md) on 2026-12-28.

## Buttons that use the agents elsewhere in the app

- Outcome: a place such as Health can ask the agents about what it shows, for example why a device is silent.
- The owner wants no preset actions on the Agents page itself.
- A button sends `POST /messages` like the chat does, and only works for a phone with the `admin` role.

## Small things left over

- `AGENTS.md` says to leave planning edits uncommitted, but its newer rule says that knowledge is on GitHub. The owner hasn't decided which one holds.
- Three of the oldest plans describe steps that later releases replaced. The owner hasn't decided whether to close them: first rollout, shared light and heating control, and discovery.
- The popup for the missing local network permission has never been seen on a screen. It appears when "Nearby devices" is off for the Home App.
