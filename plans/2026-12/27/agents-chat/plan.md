# Chat with the agents on Silent

Opened 2026-12-27 at the owner's request. [Implementation and checks](implementation.md)

## Outcome

An Agents tab in the Home App to talk with Claude Code and Codex on Silent. The service behind it is [agent-runner](https://github.com/VectorMind/agent-runner), and its `api.md` is the contract.

## Decisions of the owner

- Auto picks an agent by what is left of each subscription, only when a conversation starts. The conversation then stays with that agent. The picker shows the models and the limits.
- Conversations do not influence each other, and the agents get no list of past ones.
- No keys in the app yet, because the owner is the only user. Device keys with a role (admin or user, agents only for admin) come later, together with a VPN inside the app. No written plan for either existed on 2026-12-27.
- Until then only VPN addresses reach the agents, since they have full access to Silent. On home Wi-Fi the VPN must be on as well.

## Next steps, in this order

1. The chat.
2. Notifications from Silent to the app, also when it is closed. Proposed: Firebase Cloud Messaging, sent by Silent itself, with no content beyond "an answer is ready". It needs a Firebase project of the owner. The alternative, a connection that the app keeps open to Silent, needs a permanent notification on the phone and works only while the VPN is on.
3. Updating the app from inside the app.
4. Device keys and the VPN inside the app.

## Exit checks

- On the S24+ with the VPN on: ask, follow up, stop a job, leave the app during a job and find the answer on return.
- Without the VPN, the tab says to turn it on.
