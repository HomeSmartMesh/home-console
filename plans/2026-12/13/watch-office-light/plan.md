# Wear OS Office light proof of concept

Opened 2026-12-13. Verify that Home Console on the Galaxy Watch4 44 mm can use the user's paired Android phone to read and control one Office light on Silent, including with the phone locked.

Build a separate Wear OS APK in a `:wear` module in this repository. Add a background relay in the phone APK. Use Wear OS Data Layer request/response messages and allow the standard Bluetooth and Google-managed routes. The phone owns the Home API connection and the allowlisted light target. Office main (`hue:27`) is present in the Silent deployment template. Verify it in the current Lights panel before sending live commands. [Silent configuration](https://github.com/HomeSmartMesh/home-automation/blob/main/home-api/config.silent.json)

The user accepted the standard encrypted Google relay on 2026-12-13. The second phone and watch are out of scope for development, installation and testing until this proof of concept is complete. Home history has priority for its in-progress handset test. Reuse the shared lease and update the installed build record under that lease. [Phone deployment coordination](https://github.com/VectorMind/electro-context/blob/main/projects/home-automation/phone-test-deployment.md)

## Exit checks

- Install matching phone and watch debug builds on the user's phone and Watch4 and demonstrate a read-only response with the phone app backgrounded.
- Confirm explicit On and Off on Office main through the existing API. Show pending and unconfirmed results distinctly from verified device state. Confirm only the intended lamp changes.
- Record Bluetooth operation with watch Wi-Fi and any watch mobile data off, with the phone locked and after an idle period. Repeat from the phone's usual room.
- Assess managed fallback with Bluetooth unavailable and the devices online. Record reconnection and command timings, phone-unreachable and Silent-unreachable behavior, and recovery after first phone unlock following a reboot.
- Use the evidence to decide whether a custom local Wi-Fi path to the phone warrants separate work.

[Install, debug and test guide](../../../../specification/watch-app.md) · [Implementation record](implementation.md) · [Electro Context overview](https://github.com/VectorMind/electro-context/blob/main/projects/home-automation/watch-app.md)
