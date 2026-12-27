# Update the app from inside the app

Opened 2026-12-27, taken from the [open topics of the Home App](../app-next/plan.md). The topics there have no order. This one came next in the owner's earlier order of the same day, before device keys for the whole app. [Implementation and checks](implementation.md)

## Outcome

The app says that a newer version exists, downloads it from Silent on a tap and hands it to Android's installer. Google Drive isn't needed for it.

## How it works

1. A release build on Silent puts `HomeApp-<versionCode>.apk` and `version.json` into `~/.local/share/home-app`. `version.json` has the version, size and SHA-256, and changes last. An older version, or the same number with other content, is refused. The last three APKs stay.
2. The gateway serves that folder at `https://10.0.0.91:8443/api/app/v1/`, to the home network and the VPN. [Gateway configuration](https://github.com/HomeSmartMesh/home-automation/blob/main/home-api/user/silent.Caddyfile)
3. The app looks at `version.json` when it connects, at most every 6 hours, and on a tap. A newer version shows as a small dot beside the version in the bottom row. The Services page has the button.
4. The app writes the download into Android's installer and checks size and SHA-256 before handing it over. Android asks the owner once more and refuses an APK with another signing key.

## Decisions

These follow the plan's first idea. The owner can change each of them.

- Every device on the home network or the VPN may download. The APK holds no secrets, and a new phone can get the app the same way.
- Google Drive stays as the second way, for a phone without a connection to Silent.
- Android asks for confirmation at each update. Updates without a question are possible for an app that updates itself, but nothing here needs that.

- The owner wants updates to be stealthy (2026-12-27): no notification, at most a dot, and a section such as About that expands on a tap and holds the version and updates. 0.18.0 has the dot only.
- The owner's direction after seeing three mocks (2026-12-27), to be settled after the first update from inside the app: Batteries becomes a part of Health, which frees a place in the bottom row for a new section. A new version shows as a banner above the bottom row that can be hidden. Once hidden, a dot appears on the new section. Opening the section shows the software version and other details.

## Exit checks

- The phone goes from one version to the next without Drive. The first version with this feature still comes from Drive.
- The approval of the phone for the agents is still valid afterwards.
- A cancelled update can be started again.
