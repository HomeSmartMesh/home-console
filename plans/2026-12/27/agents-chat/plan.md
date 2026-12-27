# Chat with the agents on Silent

Opened 2026-12-27 at the owner's request. [Implementation and checks](implementation.md)

## Outcome

An Agents tab in the Home App to talk with Claude Code and Codex on Silent. The service behind it is [agent-runner](https://github.com/VectorMind/agent-runner), and its `api.md` is the contract.

## Decisions of the owner

- Auto picks an agent by what is left of each subscription, only when a conversation starts. The conversation then stays with that agent. The picker shows the models and the limits.
- Conversations do not influence each other, and the agents get no list of past ones.
- No keys in the app yet, because the owner is the only user.
- Design, chosen from [three drawings](https://claude.ai/artifact/2xbNJTueskiDL9q8uabLHG): a quiet chat over the full window, with a landing page of usage, working and finished chats before it. It is for casual checks and chat, not for many jobs at once, so the button says "New chat".
- No preset actions on the page. Other parts of the app may later get their own buttons that ask the agents behind the scenes.
- Keys come after this page. Each phone makes its own key in its secure hardware, the owner approves it on Silent, and the VPN is then no longer needed at home.
- Until then only VPN addresses reach the agents, since they have full access to Silent. On home Wi-Fi the VPN must be on as well.

## Next steps, in this order

1. The chat.
2. Device keys, so that the VPN is no longer needed at home. Each phone makes its own key in its secure hardware and shows a short code. The owner approves it on Silent with a role, and only admin may use the agents. An app update keeps the key, a new installation doesn't.
3. Notifications from Silent to the app, also when it is closed. Proposed: Firebase Cloud Messaging, sent by Silent itself, with no content beyond "an answer is ready". It needs a Firebase project of the owner. The alternative, a connection that the app keeps open to Silent, needs a permanent notification on the phone and works only while the VPN is on.
4. Updating the app from inside the app.
5. The VPN inside the app.

## Exit checks

- On the S24+ with the VPN on: ask, follow up, stop a job, go back to the landing page during a job, leave the app and find the answer under Ready to read.
- Without the VPN, the tab says to turn it on.
