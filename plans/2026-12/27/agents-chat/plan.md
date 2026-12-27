# Chat with the agents on Silent

Opened 2026-12-27 at the owner's request. [Implementation and checks](implementation.md)

## Outcome

An Agents tab in the Home App to talk with Claude Code and Codex on Silent. The service behind it is [agent-runner](https://github.com/VectorMind/agent-runner), and its `api.md` is the contract.

## Decisions of the owner

- Auto picks an agent by what is left of each subscription, only when a conversation starts. The conversation then stays with that agent. The picker shows the models and the limits.
- Conversations do not influence each other, and the agents get no list of past ones.
- Design, chosen from [three drawings](https://claude.ai/artifact/2xbNJTueskiDL9q8uabLHG): a quiet chat over the full window, with a landing page of usage, working and finished chats before it. It is for casual checks and chat, not for many jobs at once, so the button says "New chat".
- No preset actions on the page. Other parts of the app may later get their own buttons that ask the agents behind the scenes.
- Each phone has its own key from its secure hardware and a role, and only admin may use the agents. This covers the Agents tab only. The rest of the app and SSH stay as they are.
- Approved phones need no VPN at home. From outside the VPN stays, so nothing is open to the internet.

## Next steps, in this order

1. The chat.
2. Device keys, so that the VPN is no longer needed at home. Each phone makes its own key in its secure hardware and shows a short code. The owner approves it on Silent with a role, and only admin may use the agents. An app update keeps the key, a new installation doesn't.
3. Notifications from Silent to the app, also when it is closed. Proposed: Firebase Cloud Messaging, sent by Silent itself, with no content beyond "an answer is ready". It needs a Firebase project of the owner. The alternative, a connection that the app keeps open to Silent, needs a permanent notification on the phone and works only while the VPN is on.
4. Updating the app from inside the app.
5. The VPN inside the app.

## Exit checks

- On the S24+ with the VPN on: ask, follow up, stop a job, go back to the landing page during a job, leave the app and find the answer under Ready to read.
- At home without the VPN: approve the phone and chat.
- After the approval, remove the gateway key that lets app versions before 0.16.0 in over the VPN.
