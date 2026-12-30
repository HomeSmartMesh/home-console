Status: Open

# Device keys and roles, implementation and checks

2026-12-30: The [concept](plan.md) is written, and changed the same day after the owner's answer. No code and nothing on Silent was changed.

| Check on 2026-12-30 | Result |
| --- | --- |
| Key in the app, code at `49cb9c9` | Made in `AndroidKeyStore`, StrongBox first, otherwise without it. No attestation challenge is set, and the app doesn't check where the key ended up. Which of the two the owner's phone uses isn't recorded |
| Approval in the Home API, code | Accepts any P-256 public key. No proof of hardware |
| Live gateway without a key | State of the home 200, agents 401. No shared write token is set |
| Other ways in | From a PC on the home network or VPN, the broker, the web pages, Zigbee2MQTT, Home MCP and Grafana accept connections. The broker's configuration allows anonymous clients. Grafana answers without a sign-in. No command was sent to any of them |
| Not checked | Firewall rules, which need administrator rights, port forwarding in the router, and whether the guest Wi-Fi is separated |
