# Device keys and roles

Opened 2026-12-30 at the owner's request. This is the concept only. Nothing here is built until the owner agrees. [Status and checks](implementation.md)

## The idea

- **Every device with the Home App has its own key.** The phone's security hardware makes it and never gives it out.
- **Without an approved key the app does nothing.** It only shows what is needed to get the key approved.
- **Silent looks up the key and finds the role**, `admin` or `user`. The phone can't choose or change it.
- **The services know only the role.** There are no user profiles and no user database. The agent chats, for example, are the same on every `admin` device.
- **One list on Silent says what each role gets.** Changing the list needs no new app.

Strong security comes before flexibility, as the owner decided on 2026-12-30. Whoever has SSH access to Silent is out of scope.

![Each phone signs in with its own key. Silent finds the key in the device list, reads the role there, and looks up in one list what that role gets. The admin device gets the home, agents and notifications. The user device gets the home. A phone without an approved key only gets the page to approve it.](key-to-role.svg)

## Who gets what

| Part of the app | `admin` | `user` | Not approved |
| --- | --- | --- | --- |
| Code to approve, connection to Silent | yes | yes | yes |
| Home, Heating, Lights, Sockets | yes | yes | no |
| Health, Services, About, app updates | yes | yes | no |
| Agents | yes | no | no |
| Notifications on the phone | yes | no | no |

Silent enforces every line. Hiding a tab only keeps the app tidy.

Warnings have one read mark for the whole home, because Silent knows no users. Only `admin` devices show the dot and set the mark. A `user` sees the list.

## One key, one phone

A copied key is useless, because there is nothing to copy. The security hardware signs for the app and never gives the key out, not even to the app itself.

| | Today | With this concept |
| --- | --- | --- |
| Where the key is made | In Android's Keystore. The app asks for the separate security chip first, then for the protected area of the processor | The same |
| Can the app export it? | No | No |
| Does Silent know that? | **No.** It gets a public key and believes the app | **Yes.** The phone sends a certificate that goes back to Google, and Silent refuses a key that isn't in secure hardware |

Android calls this [key attestation](https://developer.android.com/privacy-and-security/security-key-attestation). The certificate must answer a fresh number from Silent, so an old one can't be shown again. It can only be made together with a new key, so **phones that are approved now need one new approval**.

## The VPN and the key do different things

![The VPN profile or the home Wi-Fi decides whether a device reaches Silent. The key decides what the device may do there. A lost phone needs both removed: its profile in the router and its key on Silent.](vpn-and-key.svg)

- The **VPN profile** lets a phone reach Silent from outside. The router gives every profile the same access.
- The **key** gives the role, at home and away.
- Every device has its own profile, because two devices that use one at once interrupt each other.
- **For a lost phone**, remove its key on Silent and delete its profile in the router. A profile is a file and can be copied, unlike the key.

## A new phone

![Five steps. Install the app from Google Drive, add the phone's VPN profile, read the code in the app, approve the code on Silent with a role after Silent has checked the hardware, and from then on update inside the app.](new-phone.svg)

- The key survives every update. Uninstalling the app deletes it, and the phone then needs a new approval.
- The code is no secret. It only names the key, so that the right phone is approved.
- The VPN profile is a secret. It goes directly to its phone and not into the shared Drive folder.

## Is this very strong?

**For the app, yes, once this is built. For the home, not yet.** The app is one of several ways in, and the others ask for no key. Checked on 2026-12-30.

![Today only the agents and SSH ask for a key. This concept adds the rest of the app. The web pages, the message broker and the agents' home tool stay open to everything on the home network and the VPN until the second step.](ways-in.svg)

| Way in | Today | What closing it affects |
| --- | --- | --- |
| Agents in the app | Key with `admin` | |
| Rest of the app: rooms, lights, heating, sockets, health, updates | Open | App versions up to 0.21.0 stop working, so the new version comes first. The 3D view, the agents' home tool and the checks use a way inside Silent and keep working |
| Message broker, through which the Zigbee devices are switched | Open, without a password | Every service on Silent that uses it, and the devices around the home that connect to it. Three were connected during the check. Each needs a password |
| Web pages that control the home: Home Webapp, 3D view, Zigbee2MQTT | Open | Browsers and the tablet need a sign-in, or the pages are closed |
| Home MCP, the tool with which agents control the home | Open | Little. It can listen inside Silent only, unless an agent on another computer uses it |
| Grafana | Shows its dashboards without a sign-in | Browsers need a sign-in |

So a guest's phone or a hacked gadget on the home Wi-Fi could still switch things after the app is locked. From the internet none of this is reachable without a VPN profile, unless the router forwards something, which wasn't checked.

What stays even then:

- An unlocked phone in the wrong hands can use the app. The phone's screen lock protects against that, and removing the key ends it.
- An `admin` device is as powerful as SSH, because the agents can do anything on Silent.
- After signing in, the app holds a pass for up to an hour. It stays in the app's memory and is sent only over the encrypted connection.

## Steps

1. **Lock the app.** The new app version with attested keys and roles comes first. When it runs on the `admin` phone, Silent stops answering without a key.
2. **Close the other ways in.** A plan of its own in Home Automation, because it touches running services and devices.

## What exists already

| Part | Today | Missing |
| --- | --- | --- |
| Key, sign-in, approval with a code | Works since 0.16.0, only for the agents | Use it for every call. Check the hardware certificate |
| Device list with roles on Silent | Works, with `admin` and `user` | A role must be named when approving. Today it is `admin` when none is given |
| Services know only the role | The agent service knows only one caller, no devices | |
| List of what each role gets | Written into the code | One list in the configuration |
| The app before approval | Shows everything, and the code on the Agents tab | Only the code and the connection to Silent |

The device list holds a name for the device, its model, key, role and the address for notifications. The [Home API](https://github.com/HomeSmartMesh/home-automation/blob/main/home-api/README.md#devices-and-notifications) owns it.

## Decisions

Decided by the owner on 2026-12-30:

- A phone that isn't approved gets nothing except its approval. This replaces the decision of 2026-12-28 that home commands need no key, for the app.
- Services know roles, not users.
- A key belongs to one phone's hardware.
- SSH is out of scope.

Open:

| | Question | Recommended | Other option |
| --- | --- | --- | --- |
| 1 | Are the other ways into the home closed too? | Yes, as step 2, after the app | Leave them open and trust everything on the home network |
| 2 | When does the second phone get the app? | With the version of step 1 | 0.21.0 now. It would need a new version and an approval soon after |
| 3 | Where are devices approved and removed? | The existing command on Silent. Then no phone can approve another | A page in the app for `admin` |

## Not part of this

- Names, accounts and passwords of people.
- A key for the watch. It works through its phone, and only when that phone is approved.

## Exit checks

- The owner has agreed to the concept and the open decisions.
- An app without an approved key shows no data of the home, and Silent refuses it everything except the approval.
- Silent refuses a key that wasn't made in secure hardware.
- A `user` phone shows no Agents tab, gets no notification, and Silent refuses it the agents.
- A removed device loses everything at its next request.
- The second phone goes from the Drive version to the next one inside the app and keeps its key and role.
