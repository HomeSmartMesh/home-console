# Handoff to Home Automation and Astro Home Control

## Home Automation service

Target [HomeSmartMesh/home-automation](https://github.com/HomeSmartMesh/home-automation). Read the workspace instructions, open an owning plan, and cross-link [the Home Console packet](plan.md).

Select one supported light and one supported heating zone. Verify MQTT inputs, outgoing commands, authoritative feedback, heating limits, and existing interlocks. Record the deployment revision. Design an independently running service on Silent with durable last-known state and command outcomes, a versioned snapshot and command API, and a multi-client event feed. Define how it recovers stale state and ambiguous commands after restart.

Use the [service inventory and request paths](services.md) to align unit names and document dependencies. Record the API contract, data directory and storage approach, chosen ingress and authentication, and a verification record for restart recovery, disconnect, command timeout, duplicate handling, and setpoint rejection. Coordinate device writes with the verification task that authorizes them.

## Astro Home Control migration

Target [MicroWebStacks/astro-home-control](https://github.com/MicroWebStacks/astro-home-control). Open a linked plan for switching the existing light and heating UI to the shared API. Preserve the web UI's entry points during cutover. Configure browser requests to use same-origin routing and verify independent subscriptions with web and Android connected at the same time.
