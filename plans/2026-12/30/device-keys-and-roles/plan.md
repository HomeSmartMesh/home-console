# Device keys and roles

Opened 2026-12-30 at the owner's request. This is the concept only. Nothing here is built until the owner agrees. [Status](implementation.md)

## The idea

- **Every device with the Home App has its own key.** The app makes it by itself. It never leaves the phone.
- **Silent looks up the key and finds the role.** The phone doesn't choose its role and can't change it.
- **There are two roles, `admin` and `user`.** A role belongs to a device, not to a person.
- **One list on Silent says what each role gets.** Changing the list needs no new app.
- **Easy to use comes before maximal security**, as the owner wants.

![Each phone signs in with its own key. Silent finds the key in the device list, reads the role there, and looks up in one list what that role gets. The admin device gets the home, agents and notifications. The user device gets the home. A device without an approved key also gets the home, as today.](key-to-role.svg)

## Who gets what

| Part of the app | `admin` | `user` |
| --- | --- | --- |
| Home, Heating, Lights, Sockets | yes | yes |
| Health, Services, About, app updates | yes | yes |
| Agents | yes | no, the tab isn't shown |
| Notifications on the phone | yes | no |

This is the start. Agents and notifications stay with `admin` until the owner agrees to something else.

Silent refuses the agents to a `user`, and sends notifications only to `admin` devices. Hiding the tab only keeps the app tidy.

## The VPN and the key do different things

![The VPN profile or the home Wi-Fi decides whether a device reaches Silent. The key decides what the device may do there. A lost phone needs both removed: its profile in the router and its key on Silent.](vpn-and-key.svg)

- The **VPN profile** lets a phone reach Silent from outside. The router gives every profile the same access, so it says nothing about the role.
- The **key** gives the role, at home and away.
- Every device has its own profile, because two devices that use one profile at once interrupt each other.
- **For a lost phone**, delete its profile in the router and remove its key on Silent. Removing only the key takes away the agents and notifications, but the phone could still switch lights over the VPN.

## A new phone

![Five steps. Install the app from Google Drive, add the phone's VPN profile, read the code in About, approve the code on Silent with a role, and from then on update inside the app.](new-phone.svg)

- The key survives every update. Uninstalling the app deletes it, and the phone then needs a new approval.
- The code is no secret. It only names the key, so that the right phone is approved.
- The VPN profile is a secret. It goes directly to its phone and not into the shared Drive folder.

## What exists already

| Part | Today | Missing |
| --- | --- | --- |
| Key in the phone, sign-in, approval with a code | Works since 0.16.0 | |
| Device list with roles on Silent | Works, with `admin` and `user` | A role must be named when approving. Today it is `admin` when none is given |
| Agents and notifications only for `admin` | Silent enforces both | |
| List of what each role gets | Written into the code | One list in the configuration |
| The app knows its role | No. It shows Agents to everyone, with the code to approve | Silent tells the app its role and parts. The code moves to About, with the current command. The Agents page still shows the old one, which only passes it on |

Phones that are approved now keep their key and role. Details are in the [Home API](https://github.com/HomeSmartMesh/home-automation/blob/main/home-api/README.md#devices-and-notifications).

## Decisions for the owner

| | Question | Recommended | Other option |
| --- | --- | --- | --- |
| 1 | What does a phone get before it is approved? | The same as `user`. Lights, heating and sockets are open on the home network anyway, as decided on 2026-12-28 | Nothing but the code. The web pages and the tablet have no key, so Silent would still have to leave those functions open |
| 2 | Warnings under Health have one read mark for everybody. What does a `user` see? | The list, without the dot, and reading it doesn't mark anything as read for the `admin` | No warnings at all |
| 3 | When does the second phone get the app? | With the first version that knows roles, so that it never shows the Agents tab | 0.21.0 now. Its Agents tab stays visible, but doesn't work for a `user` |
| 4 | Where are devices approved and removed? | The existing command on Silent, which is enough for a few devices | A page in the app for `admin` |

With recommendation 1, `user` and "not approved" get the same for now. The role starts to matter when something is given to `user` that other devices shouldn't have. That part then needs a key, and the web pages lose it.

## Not part of this

- Names, accounts and passwords.
- SSH and the programs on Silent, which stay as they are.
- A key for the web pages, the tablet or the watch. The watch works through its phone.

## Exit checks

- The owner has agreed to the concept and the four decisions.
- An `admin` phone keeps the agents and notifications after the update, without a new approval.
- A `user` phone shows no Agents tab, gets no notification, and Silent refuses it the agents.
- A removed device loses the agents and notifications at once.
- The second phone goes from the Drive version to the next one inside the app and keeps its role.
